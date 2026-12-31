package io.github.liuran001.mmliquidglass;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

/** Adds the module switches to WeChat's own settings rows. */
final class HostSettings {
    private static final String WX_PAGE = "com.tencent.mm.plugin.setting.ui.setting_new.CommonSettingsUI";
    static final String TABS = "首页悬浮底栏";
    static final String DIFFUSION = "液态玻璃扩散强度";
    static final String POPUP_DIFFUSION = "弹窗液态玻璃扩散强度";
    static final String BAR_HEIGHT = "底栏高度";
    static final String COLOR = "底栏图标和文字颜色";
    static final String CHAT = "聊天悬浮输入栏";

    static String colorLabel() {
        return COLOR;
    }

    static boolean colorEnabled() {
        return GlassConfig.floatingTabs;
    }

    private HostSettings() {}

    static void onResume(Activity activity) {
        if (!WX_PAGE.equals(activity.getClass().getName())) return;
        View root = activity.getWindow().getDecorView();
        root.post(() -> attach(activity, root, 0));
    }

    private static void attach(Activity activity, View root, int attempt) {
        if (activity.isFinishing() || activity.isDestroyed() || !root.isAttachedToWindow()) return;
        try {
            View list = find(root, "com.tencent.mm.view.recyclerview.WxRecyclerView");
            if (list instanceof ViewGroup && ((ViewGroup) list).getChildCount() > 0) {
                View toolbar = find(root, "androidx.appcompat.widget.Toolbar");
                TextView title = toolbar == null ? null : toolbar.findViewById(android.R.id.text1);
                if (title != null && title.length() > 0) {
                    WeChatSettings.bind((ViewGroup) list, title.getText().toString());
                    return;
                }
            }
            if (attempt < 5) root.postDelayed(() -> attach(activity, root, attempt + 1), 140);
        } catch (RuntimeException | LinkageError e) {
            LiquidGlassModule.logErr("native settings unavailable", e);
            HostDiagnostics.record(root, DiagnosticEvent.SETTINGS_ERROR);
        }
    }

    static View find(View root, String name) {
        if (name.equals(root.getClass().getName())) return root;
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                View match = find(group.getChildAt(i), name);
                if (match != null) return match;
            }
        }
        return null;
    }

    static void change(String key, boolean value) {
        GlassConfig.save(key, value);
        if (GlassConfig.FLOATING_CHAT.equals(key) && !value) {
            WeChatComposer.stopWatching();
        }
        LiquidGlassModule.log(4, "native settings " + key + "=" + value);
    }
}
