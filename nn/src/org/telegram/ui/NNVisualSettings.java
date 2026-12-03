package org.telegram.ui;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Preferences for NN-only visual features.
 *
 * These preferences never change Telegram account data or server state.
 */
public final class NNVisualSettings {
    private static final String PREFS = "nn_visual_only";
    private static final String KEY_SMOOTH = "smooth_profile_animations";
    private static final String KEY_DURATION = "profile_animation_duration_ms";

    private NNVisualSettings() {
    }

    private static SharedPreferences preferences(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static boolean smoothAnimationsEnabled(Context context) {
        return preferences(context).getBoolean(KEY_SMOOTH, true);
    }

    public static int getSavedProfileAnimationDuration(Context context) {
        int duration = preferences(context).getInt(KEY_DURATION, 320);
        return Math.max(100, Math.min(600, duration));
    }

    public static int getProfileAnimationDuration(Context context) {
        return smoothAnimationsEnabled(context) ? getSavedProfileAnimationDuration(context) : 0;
    }

    public static void setSmoothAnimationsEnabled(Context context, boolean enabled) {
        preferences(context).edit().putBoolean(KEY_SMOOTH, enabled).apply();
    }

    public static void setProfileAnimationDuration(Context context, int durationMs) {
        int safeDuration = Math.max(100, Math.min(600, durationMs));
        preferences(context).edit().putInt(KEY_DURATION, safeDuration).apply();
    }
}
