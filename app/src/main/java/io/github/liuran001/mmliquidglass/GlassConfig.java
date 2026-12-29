package io.github.liuran001.mmliquidglass;

import android.content.Context;
import android.content.SharedPreferences;

/* JADX INFO: loaded from: classes.dex */
final class GlassConfig {
    static final float BAR_VERTICAL_INSET_DP = 2.0f;
    static final float BAR_WIDTH_FRACTION = 0.90f;
    /**
     * WeChat breathing room above and below its native tab row. A 50dp native
     * row becomes a 58dp Apple Music-like pill with a 50dp selected window.
     */
    static final float WECHAT_BAR_VERTICAL_PADDING_DP = 4.0f;
    static final String BLACK_TABS = "black_tabs";
    static final String FLOATING_TABS = "floating_tabs";
    static final String FLOATING_CHAT = "floating_chat";
    static final String MODULE_PREFS = "appearance";
    private static final String PREFS = "wx_liquid_glass_cfg";
    static volatile int barOffsetDp = 18;
    static final String TAB_COLOR = "tab_color";
    static final String BAR_CLARITY = "bar_clarity";
    static final String REMOTE_REV = "remote_rev";
    private static final String LAST_REMOTE_REV = "last_remote_rev";
    static volatile int tabColor;
    static volatile int barClarity = 60;
    static volatile boolean floatingTabs = true;
    static volatile boolean floatingChat = true;
    private static boolean defaultBlack;
    private static SharedPreferences local;
    private static SharedPreferences pendingRemote;

    private GlassConfig() {
    }

    // Each host owns its own preference file. The LSPosed value is the legacy default.
    static synchronized void load(Context context) {
        if (local != null) return;
        try {
            local = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            barOffsetDp = local.getInt("barOffsetDp", barOffsetDp);
            floatingTabs = local.getBoolean(FLOATING_TABS, true);
            floatingChat = local.getBoolean(FLOATING_CHAT, true);
            barClarity = Math.max(0, Math.min(100, local.getInt(BAR_CLARITY, 60)));
            readColor();
            if (pendingRemote != null) {
                applyRemote(pendingRemote);
                pendingRemote = null;
            }
        } catch (Throwable th) {
            LiquidGlassModule.logErr("config load failed", th);
        }
    }

    static synchronized void setDefaultBlack(boolean value) {
        defaultBlack = value;
        readColor();
    }

    private static void readColor() {
        boolean black = local == null ? defaultBlack : local.getBoolean(BLACK_TABS, defaultBlack);
        tabColor = local != null && local.contains(TAB_COLOR)
                ? TabTint.resolve(local.getInt(TAB_COLOR, 0), black)
                : black ? TabTint.BLACK : TabTint.ORIGINAL;
    }

    static synchronized void saveColor(int color) {
        if (local == null) return;
        local.edit().putInt(TAB_COLOR, color).apply();
        tabColor = color;
    }

    static synchronized void saveBarClarity(int clarity) {
        int clamped = Math.max(0, Math.min(100, clarity));
        barClarity = clamped;
        if (local == null) return;
        local.edit().putInt(BAR_CLARITY, clamped).apply();
    }

    static synchronized boolean applyRemote(SharedPreferences remote) {
        if (remote == null) return false;
        defaultBlack = remote.getBoolean(BLACK_TABS, defaultBlack);
        long rev = remote.getLong(REMOTE_REV, 0L);
        if (local == null) {
            pendingRemote = remote;
            if (rev > 0L) {
                floatingTabs = remote.getBoolean(FLOATING_TABS, floatingTabs);
                floatingChat = remote.getBoolean(FLOATING_CHAT, floatingChat);
                barClarity = Math.max(0, Math.min(100, remote.getInt(BAR_CLARITY, barClarity)));
                if (remote.contains(TAB_COLOR)) {
                    tabColor = remote.getInt(TAB_COLOR, TabTint.ORIGINAL);
                } else {
                    readColor();
                }
            } else {
                readColor();
            }
            return true;
        }
        long lastRev = local.getLong(LAST_REMOTE_REV, 0L);
        if (rev <= lastRev) {
            return false;
        }
        SharedPreferences.Editor editor = local.edit();
        boolean changed = false;
        if (remote.contains(FLOATING_TABS)) {
            boolean v = remote.getBoolean(FLOATING_TABS, floatingTabs);
            if (v != floatingTabs) changed = true;
            floatingTabs = v;
            editor.putBoolean(FLOATING_TABS, v);
        }
        if (remote.contains(FLOATING_CHAT)) {
            boolean v = remote.getBoolean(FLOATING_CHAT, floatingChat);
            if (v != floatingChat) changed = true;
            floatingChat = v;
            editor.putBoolean(FLOATING_CHAT, v);
        }
        if (remote.contains(BAR_CLARITY)) {
            int v = Math.max(0, Math.min(100, remote.getInt(BAR_CLARITY, barClarity)));
            if (v != barClarity) changed = true;
            barClarity = v;
            editor.putInt(BAR_CLARITY, v);
        }
        if (remote.contains(TAB_COLOR)) {
            int v = remote.getInt(TAB_COLOR, TabTint.ORIGINAL);
            if (v != tabColor) changed = true;
            tabColor = v;
            editor.putInt(TAB_COLOR, v);
        }
        editor.putLong(LAST_REMOTE_REV, rev).apply();
        return changed;
    }

    static synchronized void save(String key, boolean value) {
        local.edit().putBoolean(key, value).apply();
        if (FLOATING_TABS.equals(key)) floatingTabs = value;
        if (FLOATING_CHAT.equals(key)) floatingChat = value;
    }
}
