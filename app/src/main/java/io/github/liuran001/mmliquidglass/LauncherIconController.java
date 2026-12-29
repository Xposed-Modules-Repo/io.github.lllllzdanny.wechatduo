package io.github.liuran001.mmliquidglass;

import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;

/** Shows or hides WeChat-Duo's launcher alias without touching the LSPosed entry. */
final class LauncherIconController {
    private static final String PREFS = "app_settings";
    private static final String KEY_HIDE = "hide_desktop_icon";
    private static final String LAUNCHER_ALIAS = "io.github.liuran001.mmliquidglass.LauncherAlias";

    private LauncherIconController() {
    }

    static boolean isHidden(Context context) {
        return prefs(context).getBoolean(KEY_HIDE, false);
    }

    static void setHidden(Context context, boolean hidden) {
        prefs(context).edit().putBoolean(KEY_HIDE, hidden).apply();
        apply(context);
    }

    /** Keeps the launcher alias aligned with the saved preference. */
    static void apply(Context context) {
        try {
            ComponentName alias = new ComponentName(context.getPackageName(), LAUNCHER_ALIAS);
            context.getPackageManager().setComponentEnabledSetting(alias,
                    isHidden(context) ? PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                            : PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP);
        } catch (Throwable e) {
            android.util.Log.e("WeChat-Duo", "launcher icon update failed", e);
        }
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
