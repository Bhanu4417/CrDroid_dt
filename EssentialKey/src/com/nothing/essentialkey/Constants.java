package com.nothing.essentialkey;

public final class Constants {
    public static final String KEY_ENABLED = "essential_key_enabled";
    public static final String KEY_HAPTIC = "essential_key_haptic";
    public static final String KEY_SCREEN_OFF = "essential_key_screen_off";

    public static final String KEY_SINGLE_ACTION = "essential_key_single_action";
    public static final String KEY_SINGLE_PKG = "essential_key_single_pkg";
    public static final String KEY_DOUBLE_ACTION = "essential_key_double_action";
    public static final String KEY_DOUBLE_PKG = "essential_key_double_pkg";
    public static final String KEY_LONG_ACTION = "essential_key_long_action";
    public static final String KEY_LONG_PKG = "essential_key_long_pkg";

    public static final String ACTION_NONE = "none";
    public static final String ACTION_OPEN_APP = "open_app";
    public static final String ACTION_ASSISTANT = "assistant";
    public static final String ACTION_CAMERA = "camera";
    public static final String ACTION_FLASHLIGHT = "flashlight";
    public static final String ACTION_SCREENSHOT = "screenshot";
    public static final String ACTION_MEDIA_PLAY_PAUSE = "media_play_pause";
    public static final String ACTION_RINGER_MODE = "ringer_mode";
    public static final String ACTION_DND = "dnd";
    public static final String ACTION_AUTO_ROTATE = "auto_rotate";
    public static final String ACTION_RECENTS = "recents";

    public static final String DEFAULT_SINGLE = ACTION_ASSISTANT;
    public static final String DEFAULT_DOUBLE = ACTION_CAMERA;
    public static final String DEFAULT_LONG = ACTION_FLASHLIGHT;

    public static final String SYSTEM_DEFAULT_ASSISTANT = "system_default";
    public static final String GEMINI_PKG = "com.google.android.apps.bard";

    public static final String[] KNOWN_AI_PACKAGES = new String[] {
        "com.google.android.apps.bard",
        "com.anthropic.claude",
        "com.openai.chatgpt",
        "ai.perplexity.app.android",
        "com.microsoft.copilot",
        "ai.x.grok",
        "com.deepseek.chat",
        "com.amazon.dee.app",
    };

    private Constants() {}
}
