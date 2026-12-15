package com.nothing.essentialkey;

import android.app.AlertDialog;
import android.content.ContentResolver;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.os.UserHandle;
import android.provider.Settings;
import android.service.voice.VoiceInteractionService;

import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.SwitchPreferenceCompat;

import com.android.settingslib.widget.MainSwitchPreference;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class EssentialKeySettingsFragment extends PreferenceFragmentCompat {

    private MainSwitchPreference mEnableSwitch;
    private PreferenceCategory mTriggersCat;
    private PreferenceCategory mOptionsCat;
    private ListPreference mSinglePref;
    private ListPreference mDoublePref;
    private ListPreference mLongPref;
    private SwitchPreferenceCompat mHapticPref;
    private SwitchPreferenceCompat mScreenOffPref;

    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
        setPreferencesFromResource(R.xml.essential_key_preferences, rootKey);

        ContentResolver cr = requireContext().getContentResolver();

        mEnableSwitch = findPreference("essential_key_enabled");
        mTriggersCat = findPreference("cat_triggers");
        mOptionsCat = findPreference("cat_options");
        mSinglePref = findPreference("essential_key_single");
        mDoublePref = findPreference("essential_key_double");
        mLongPref = findPreference("essential_key_long");
        mHapticPref = findPreference("essential_key_haptic");
        mScreenOffPref = findPreference("essential_key_screen_off");

        boolean enabled = Settings.Secure.getIntForUser(
                cr, Constants.KEY_ENABLED, 1, UserHandle.USER_CURRENT) == 1;
        mEnableSwitch.setChecked(enabled);
        updateCategoryEnabled(enabled);
        mEnableSwitch.setOnPreferenceChangeListener((pref, newVal) -> {
            boolean en = (Boolean) newVal;
            Settings.Secure.putIntForUser(
                    cr, Constants.KEY_ENABLED, en ? 1 : 0, UserHandle.USER_CURRENT);
            updateCategoryEnabled(en);
            return true;
        });

        boolean haptic = Settings.Secure.getIntForUser(
                cr, Constants.KEY_HAPTIC, 1, UserHandle.USER_CURRENT) == 1;
        mHapticPref.setChecked(haptic);
        mHapticPref.setOnPreferenceChangeListener((pref, newVal) -> {
            Settings.Secure.putIntForUser(
                    cr, Constants.KEY_HAPTIC, ((Boolean) newVal) ? 1 : 0, UserHandle.USER_CURRENT);
            return true;
        });

        boolean screenOff = Settings.Secure.getIntForUser(
                cr, Constants.KEY_SCREEN_OFF, 1, UserHandle.USER_CURRENT) == 1;
        mScreenOffPref.setChecked(screenOff);
        mScreenOffPref.setOnPreferenceChangeListener((pref, newVal) -> {
            Settings.Secure.putIntForUser(
                    cr, Constants.KEY_SCREEN_OFF, ((Boolean) newVal) ? 1 : 0, UserHandle.USER_CURRENT);
            return true;
        });

        bindTriggerPref(mSinglePref, Constants.KEY_SINGLE_ACTION, Constants.KEY_SINGLE_PKG, Constants.DEFAULT_SINGLE);
        bindTriggerPref(mDoublePref, Constants.KEY_DOUBLE_ACTION, Constants.KEY_DOUBLE_PKG, Constants.DEFAULT_DOUBLE);
        bindTriggerPref(mLongPref, Constants.KEY_LONG_ACTION, Constants.KEY_LONG_PKG, Constants.DEFAULT_LONG);
    }

    private void updateCategoryEnabled(boolean enabled) {
        if (mTriggersCat != null) mTriggersCat.setEnabled(enabled);
        if (mOptionsCat != null) mOptionsCat.setEnabled(enabled);
    }

    private void bindTriggerPref(ListPreference pref, String actionKey, String pkgKey, String defAction) {
        if (pref == null) return;
        ContentResolver cr = requireContext().getContentResolver();
        String curAction = Settings.Secure.getStringForUser(cr, actionKey, UserHandle.USER_CURRENT);
        if (curAction == null || curAction.isEmpty()) curAction = defAction;
        pref.setValue(curAction);
        updateTriggerSummary(pref, curAction,
                Settings.Secure.getStringForUser(cr, pkgKey, UserHandle.USER_CURRENT));

        pref.setOnPreferenceChangeListener((p, newVal) -> {
            String action = (String) newVal;
            if (Constants.ACTION_OPEN_APP.equals(action)) {
                showAppPicker(pref, actionKey, pkgKey, action);
                return false;
            } else if (Constants.ACTION_ASSISTANT.equals(action)) {
                showAssistantPicker(pref, actionKey, pkgKey);
                return false;
            } else {
                Settings.Secure.putStringForUser(cr, actionKey, action, UserHandle.USER_CURRENT);
                Settings.Secure.putStringForUser(cr, pkgKey, "", UserHandle.USER_CURRENT);
                pref.setValue(action);
                updateTriggerSummary(pref, action, "");
                return true;
            }
        });
    }

    private void updateTriggerSummary(ListPreference pref, String action, String pkg) {
        CharSequence[] entries = pref.getEntries();
        CharSequence[] values = pref.getEntryValues();
        String label = action;
        for (int i = 0; i < values.length; i++) {
            if (values[i].toString().equals(action)) {
                label = entries[i].toString();
                break;
            }
        }
        if ((Constants.ACTION_OPEN_APP.equals(action) || Constants.ACTION_ASSISTANT.equals(action))
                && pkg != null && !pkg.isEmpty()) {
            if (Constants.SYSTEM_DEFAULT_ASSISTANT.equals(pkg) || Constants.GEMINI_PKG.equals(pkg)) {
                label = label + " (" + getString(R.string.essential_key_system_assistant) + ")";
            } else {
                String appName = getAppLabel(pkg);
                label = label + " (" + appName + ")";
            }
        }
        pref.setSummary(label);
    }

    private String getAppLabel(String pkg) {
        PackageManager pm = requireContext().getPackageManager();
        try {
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            return pm.getApplicationLabel(ai).toString();
        } catch (Exception e) {
            return pkg;
        }
    }

    private void showAssistantPicker(ListPreference pref, String actionKey, String pkgKey) {
        PackageManager pm = requireContext().getPackageManager();
        Map<String, String> candidates = new LinkedHashMap<>();
        candidates.put(Constants.GEMINI_PKG, getString(R.string.essential_key_system_assistant));

        for (String knownPkg : Constants.KNOWN_AI_PACKAGES) {
            if (!candidates.containsKey(knownPkg) && pm.getLaunchIntentForPackage(knownPkg) != null) {
                candidates.put(knownPkg, getAppLabel(knownPkg));
            }
        }
        Intent assistIntent = new Intent(Intent.ACTION_ASSIST);
        for (ResolveInfo ri : pm.queryIntentActivities(assistIntent, 0)) {
            String p = ri.activityInfo.packageName;
            if ("com.google.android.googlequicksearchbox".equals(p)) continue;
            if (!candidates.containsKey(p) && pm.getLaunchIntentForPackage(p) != null) {
                candidates.put(p, getAppLabel(p));
            }
        }
        Intent voiceIntent = new Intent(VoiceInteractionService.SERVICE_INTERFACE);
        for (ResolveInfo ri : pm.queryIntentServices(voiceIntent, 0)) {
            String p = ri.serviceInfo.packageName;
            if ("com.google.android.googlequicksearchbox".equals(p)) continue;
            if (!candidates.containsKey(p) && pm.getLaunchIntentForPackage(p) != null) {
                candidates.put(p, getAppLabel(p));
            }
        }

        List<String> keys = new ArrayList<>(candidates.keySet());
        List<String> labels = new ArrayList<>(candidates.values());
        keys.add("__pick_any__");
        labels.add(getString(R.string.essential_key_other_app));

        new AlertDialog.Builder(requireContext())
                .setTitle(R.string.essential_key_pick_assistant)
                .setItems(labels.toArray(new String[0]), (d, which) -> {
                    String chosen = keys.get(which);
                    if ("__pick_any__".equals(chosen)) {
                        showAppPicker(pref, actionKey, pkgKey, Constants.ACTION_ASSISTANT);
                    } else {
                        ContentResolver cr = requireContext().getContentResolver();
                        Settings.Secure.putStringForUser(cr, actionKey, Constants.ACTION_ASSISTANT, UserHandle.USER_CURRENT);
                        Settings.Secure.putStringForUser(cr, pkgKey, chosen, UserHandle.USER_CURRENT);
                        pref.setValue(Constants.ACTION_ASSISTANT);
                        updateTriggerSummary(pref, Constants.ACTION_ASSISTANT, chosen);
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void showAppPicker(ListPreference pref, String actionKey, String pkgKey, String actionValue) {
        PackageManager pm = requireContext().getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN);
        main.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> resolved = pm.queryIntentActivities(main, 0);
        Map<String, String> apps = new LinkedHashMap<>();
        for (ResolveInfo ri : resolved) {
            String pkg = ri.activityInfo.packageName;
            if (!apps.containsKey(pkg)) {
                apps.put(pkg, ri.loadLabel(pm).toString());
            }
        }
        List<Map.Entry<String, String>> sorted = new ArrayList<>(apps.entrySet());
        Collections.sort(sorted, Comparator.comparing(e -> e.getValue().toLowerCase()));

        String[] labels = new String[sorted.size()];
        String[] pkgs = new String[sorted.size()];
        for (int i = 0; i < sorted.size(); i++) {
            pkgs[i] = sorted.get(i).getKey();
            labels[i] = sorted.get(i).getValue();
        }

        new AlertDialog.Builder(requireContext())
                .setTitle(R.string.essential_key_pick_app)
                .setItems(labels, (d, which) -> {
                    ContentResolver cr = requireContext().getContentResolver();
                    Settings.Secure.putStringForUser(cr, actionKey, actionValue, UserHandle.USER_CURRENT);
                    Settings.Secure.putStringForUser(cr, pkgKey, pkgs[which], UserHandle.USER_CURRENT);
                    pref.setValue(actionValue);
                    updateTriggerSummary(pref, actionValue, pkgs[which]);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }
}
