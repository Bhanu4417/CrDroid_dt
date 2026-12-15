package com.nothing.essentialkey;

import android.app.KeyguardManager;
import android.app.NotificationManager;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.os.UserHandle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.MediaStore;
import android.provider.Settings;
import android.util.Log;
import android.view.KeyEvent;
import android.view.WindowManager;

import com.android.internal.os.DeviceKeyHandler;
import android.hardware.input.InputManager;
import android.hardware.input.InputManagerGlobal;
import com.android.internal.util.ScreenshotHelper;

public class KeyHandler implements DeviceKeyHandler {
    private static final String TAG = "EssentialKeyHandler";
    private static final int ESSENTIAL_KEY_SCANCODE = 250;
    private static final long DOUBLE_PRESS_TIMEOUT_MS = 300L;
    private static final long LONG_PRESS_TIMEOUT_MS = 500L;
    private static final String NT_CAMERA_PKG = "com.nothing.camera";

    private final Context mContext;
    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final PowerManager mPowerManager;
    private final KeyguardManager mKeyguardManager;
    private final AudioManager mAudioManager;
    private final NotificationManager mNotificationManager;
    private final Vibrator mVibrator;
    private final CameraManager mCameraManager;
    private final ScreenshotHelper mScreenshotHelper;

    private String mRearCameraId;
    private volatile boolean mTorchEnabled = false;

    private boolean mPendingSinglePress = false;
    private boolean mLongPressHandled = false;
    private boolean mDoublePressHandled = false;

    private final Runnable mSinglePressRunnable = () -> {
        mPendingSinglePress = false;
        triggerAction(
            getSetting(Constants.KEY_SINGLE_ACTION, Constants.DEFAULT_SINGLE),
            getSetting(Constants.KEY_SINGLE_PKG, "")
        );
    };

    private final Runnable mLongPressRunnable = () -> {
        mLongPressHandled = true;
        mPendingSinglePress = false;
        mHandler.removeCallbacks(mSinglePressRunnable);
        triggerAction(
            getSetting(Constants.KEY_LONG_ACTION, Constants.DEFAULT_LONG),
            getSetting(Constants.KEY_LONG_PKG, "")
        );
    };

    public KeyHandler(Context context) {
        mContext = context;
        mPowerManager = context.getSystemService(PowerManager.class);
        mKeyguardManager = context.getSystemService(KeyguardManager.class);
        mAudioManager = context.getSystemService(AudioManager.class);
        mNotificationManager = context.getSystemService(NotificationManager.class);
        mVibrator = context.getSystemService(Vibrator.class);
        mCameraManager = context.getSystemService(CameraManager.class);
        mScreenshotHelper = new ScreenshotHelper(context);
        initTorchCallback();
    }

    private void initTorchCallback() {
        if (mCameraManager == null) return;
        try {
            for (String id : mCameraManager.getCameraIdList()) {
                CameraCharacteristics c = mCameraManager.getCameraCharacteristics(id);
                Integer facing = c.get(CameraCharacteristics.LENS_FACING);
                Boolean flash = c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                if (facing != null && facing == CameraCharacteristics.LENS_FACING_BACK
                        && Boolean.TRUE.equals(flash)) {
                    mRearCameraId = id;
                    break;
                }
            }
            mCameraManager.registerTorchCallback(new CameraManager.TorchCallback() {
                @Override
                public void onTorchModeChanged(String cameraId, boolean enabled) {
                    if (cameraId.equals(mRearCameraId)) {
                        mTorchEnabled = enabled;
                    }
                }
            }, mHandler);
        } catch (Exception e) {
            Log.w(TAG, "Failed to init torch callback", e);
        }
    }

    private boolean isEnabled() {
        return Settings.Secure.getIntForUser(
                mContext.getContentResolver(), Constants.KEY_ENABLED, 1, UserHandle.USER_CURRENT) == 1;
    }

    private boolean isHapticEnabled() {
        return Settings.Secure.getIntForUser(
                mContext.getContentResolver(), Constants.KEY_HAPTIC, 1, UserHandle.USER_CURRENT) == 1;
    }

    private boolean isScreenOffAllowed() {
        return Settings.Secure.getIntForUser(
                mContext.getContentResolver(), Constants.KEY_SCREEN_OFF, 1, UserHandle.USER_CURRENT) == 1;
    }

    private String getSetting(String key, String defVal) {
        String val = Settings.Secure.getStringForUser(
                mContext.getContentResolver(), key, UserHandle.USER_CURRENT);
        return (val != null && !val.isEmpty()) ? val : defVal;
    }

    @Override
    public KeyEvent handleKeyEvent(KeyEvent event) {
        if (event.getKeyCode() != KeyEvent.KEYCODE_ASSIST
                && event.getScanCode() != ESSENTIAL_KEY_SCANCODE) {
            return event;
        }

        if (!isEnabled()) {
            return null;
        }

        boolean screenOn = mPowerManager != null && mPowerManager.isInteractive();
        if (!screenOn && !isScreenOffAllowed()) {
            return null;
        }

        int action = event.getAction();
        if (action == KeyEvent.ACTION_DOWN) {
            if (event.getRepeatCount() > 0) {
                return null;
            }
            String doubleAction = getSetting(Constants.KEY_DOUBLE_ACTION, Constants.DEFAULT_DOUBLE);
            String longAction = getSetting(Constants.KEY_LONG_ACTION, Constants.DEFAULT_LONG);

            if (mPendingSinglePress && !Constants.ACTION_NONE.equals(doubleAction)) {
                mPendingSinglePress = false;
                mDoublePressHandled = true;
                mLongPressHandled = false;
                mHandler.removeCallbacks(mSinglePressRunnable);
                mHandler.removeCallbacks(mLongPressRunnable);
                triggerAction(doubleAction, getSetting(Constants.KEY_DOUBLE_PKG, ""));
                return null;
            }

            mDoublePressHandled = false;
            mLongPressHandled = false;
            if (!Constants.ACTION_NONE.equals(longAction)) {
                mHandler.postDelayed(mLongPressRunnable, LONG_PRESS_TIMEOUT_MS);
            }
            return null;
        } else if (action == KeyEvent.ACTION_UP) {
            mHandler.removeCallbacks(mLongPressRunnable);
            if (mLongPressHandled || mDoublePressHandled) {
                mLongPressHandled = false;
                mDoublePressHandled = false;
                return null;
            }
            String singleAction = getSetting(Constants.KEY_SINGLE_ACTION, Constants.DEFAULT_SINGLE);
            String doubleAction = getSetting(Constants.KEY_DOUBLE_ACTION, Constants.DEFAULT_DOUBLE);

            if (Constants.ACTION_NONE.equals(singleAction)) {
                if (!Constants.ACTION_NONE.equals(doubleAction)) {
                    mPendingSinglePress = true;
                    mHandler.postDelayed(() -> mPendingSinglePress = false, DOUBLE_PRESS_TIMEOUT_MS);
                }
                return null;
            }

            if (Constants.ACTION_NONE.equals(doubleAction)) {
                // 0 ms latency when Double Press is disabled
                triggerAction(singleAction, getSetting(Constants.KEY_SINGLE_PKG, ""));
            } else {
                mPendingSinglePress = true;
                mHandler.postDelayed(mSinglePressRunnable, DOUBLE_PRESS_TIMEOUT_MS);
            }
            return null;
        }
        return null;
    }

    private void vibrateIfEnabled() {
        if (isHapticEnabled() && mVibrator != null) {
            mVibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK));
        }
    }

    private void wakeUpIfNeeded() {
        if (mPowerManager != null && !mPowerManager.isInteractive()) {
            mPowerManager.wakeUp(SystemClock.uptimeMillis(), PowerManager.WAKE_REASON_APPLICATION, TAG);
        }
    }

    private void triggerAction(String action, String pkg) {
        if (action == null || Constants.ACTION_NONE.equals(action)) {
            return;
        }
        vibrateIfEnabled();
        switch (action) {
            case Constants.ACTION_OPEN_APP:
                launchPackage(pkg);
                break;
            case Constants.ACTION_ASSISTANT:
                launchAssistant(pkg);
                break;
            case Constants.ACTION_CAMERA:
                launchCamera();
                break;
            case Constants.ACTION_FLASHLIGHT:
                toggleFlashlight();
                break;
            case Constants.ACTION_SCREENSHOT:
                if (mPowerManager != null && mPowerManager.isInteractive()) {
                    mScreenshotHelper.takeScreenshot(
                            WindowManager.ScreenshotSource.SCREENSHOT_KEY_OTHER, mHandler, null);
                }
                break;
            case Constants.ACTION_MEDIA_PLAY_PAUSE:
                dispatchMediaPlayPause();
                break;
            case Constants.ACTION_RINGER_MODE:
                cycleRingerMode();
                break;
            case Constants.ACTION_DND:
                toggleDnd();
                break;
            case Constants.ACTION_AUTO_ROTATE:
                toggleAutoRotate();
                break;
            case Constants.ACTION_RECENTS:
                openRecents();
                break;
            default:
                Log.w(TAG, "Unknown action: " + action);
        }
    }

    private void launchPackage(String pkg) {
        if (pkg == null || pkg.isEmpty()) return;
        wakeUpIfNeeded();
        PackageManager pm = mContext.getPackageManager();
        Intent intent = pm.getLaunchIntentForPackage(pkg);
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            mContext.startActivityAsUser(intent, UserHandle.CURRENT);
        }
    }

    private void launchAssistant(String pkg) {
        wakeUpIfNeeded();
        if (pkg != null && !pkg.isEmpty()
                && !Constants.SYSTEM_DEFAULT_ASSISTANT.equals(pkg)
                && !Constants.GEMINI_PKG.equals(pkg)) {
            launchPackage(pkg);
            return;
        }
        // Prefer Gemini directly
        PackageManager pm = mContext.getPackageManager();
        Intent gemini = pm.getLaunchIntentForPackage(Constants.GEMINI_PKG);
        if (gemini != null) {
            gemini.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            try {
                mContext.startActivityAsUser(gemini, UserHandle.CURRENT);
                return;
            } catch (Exception e) {
                Log.w(TAG, "Failed to launch Gemini app", e);
            }
        }
        // Try Gemini voice overlay inside Google app
        try {
            Intent robin = new Intent();
            robin.setClassName(
                    "com.google.android.googlequicksearchbox",
                    "com.google.android.apps.search.assistant.surfaces.voice.robin.main.MainActivity");
            robin.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            mContext.startActivityAsUser(robin, UserHandle.CURRENT);
            return;
        } catch (Exception ignored) {
        }
        Intent intent = new Intent(Intent.ACTION_ASSIST);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            mContext.startActivityAsUser(intent, UserHandle.CURRENT);
        } catch (Exception e) {
            Intent voice = new Intent(Intent.ACTION_VOICE_COMMAND);
            voice.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                mContext.startActivityAsUser(voice, UserHandle.CURRENT);
            } catch (Exception ex) {
                Log.w(TAG, "No assistant activity found", ex);
            }
        }
    }

    private void launchCamera() {
        wakeUpIfNeeded();
        boolean locked = mKeyguardManager != null && mKeyguardManager.isKeyguardLocked();
        Intent intent = new Intent(locked
                ? MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA_SECURE
                : MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA);
        intent.setPackage(NT_CAMERA_PKG);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        try {
            mContext.startActivityAsUser(intent, UserHandle.CURRENT);
        } catch (Exception e) {
            intent.setPackage(null);
            try {
                mContext.startActivityAsUser(intent, UserHandle.CURRENT);
            } catch (Exception ex) {
                Log.w(TAG, "Failed to launch camera", ex);
            }
        }
    }

    private void toggleFlashlight() {
        if (mCameraManager == null || mRearCameraId == null) return;
        try {
            mCameraManager.setTorchMode(mRearCameraId, !mTorchEnabled);
        } catch (Exception e) {
            Log.w(TAG, "Failed to toggle flashlight", e);
        }
    }

    private void dispatchMediaPlayPause() {
        if (mAudioManager == null) return;
        long now = SystemClock.uptimeMillis();
        mAudioManager.dispatchMediaKeyEvent(
                new KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, 0));
        mAudioManager.dispatchMediaKeyEvent(
                new KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, 0));
    }

    private void cycleRingerMode() {
        if (mAudioManager == null) return;
        int mode = mAudioManager.getRingerModeInternal();
        int next;
        if (mode == AudioManager.RINGER_MODE_NORMAL) {
            next = AudioManager.RINGER_MODE_VIBRATE;
        } else if (mode == AudioManager.RINGER_MODE_VIBRATE) {
            next = AudioManager.RINGER_MODE_SILENT;
        } else {
            next = AudioManager.RINGER_MODE_NORMAL;
        }
        mAudioManager.setRingerModeInternal(next);
    }

    private void toggleDnd() {
        if (mNotificationManager == null) return;
        int cur = mNotificationManager.getCurrentInterruptionFilter();
        int next = (cur == NotificationManager.INTERRUPTION_FILTER_ALL)
                ? NotificationManager.INTERRUPTION_FILTER_PRIORITY
                : NotificationManager.INTERRUPTION_FILTER_ALL;
        mNotificationManager.setInterruptionFilter(next);
    }

    private void toggleAutoRotate() {
        ContentResolver cr = mContext.getContentResolver();
        int cur = Settings.System.getIntForUser(
                cr, Settings.System.ACCELEROMETER_ROTATION, 0, UserHandle.USER_CURRENT);
        Settings.System.putIntForUser(
                cr, Settings.System.ACCELEROMETER_ROTATION, cur == 0 ? 1 : 0, UserHandle.USER_CURRENT);
    }

    private void openRecents() {
        wakeUpIfNeeded();
        try {
            long now = SystemClock.uptimeMillis();
            InputManagerGlobal im = InputManagerGlobal.getInstance();
            im.injectInputEvent(
                    new KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_APP_SWITCH, 0),
                    InputManager.INJECT_INPUT_EVENT_MODE_ASYNC);
            im.injectInputEvent(
                    new KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_APP_SWITCH, 0),
                    InputManager.INJECT_INPUT_EVENT_MODE_ASYNC);
        } catch (Exception e) {
            Log.w(TAG, "Failed to toggle recents", e);
        }
    }
}
