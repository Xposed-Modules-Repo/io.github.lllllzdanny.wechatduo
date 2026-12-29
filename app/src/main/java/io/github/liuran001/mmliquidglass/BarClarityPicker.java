package io.github.liuran001.mmliquidglass;

import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

/** MIUIX-styled floating dialog for adjusting global liquid glass clarity (0-100%). */
final class BarClarityPicker {
    private BarClarityPicker() {}

    private static Boolean rowIsDark(View row) {
        if (row instanceof TextView && HostSettings.CLARITY.contentEquals(((TextView) row).getText())) {
            return Color.luminance(((TextView) row).getCurrentTextColor()) > .5;
        }
        if (row instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) row;
            for (int i = 0; i < group.getChildCount(); i++) {
                Boolean result = rowIsDark(group.getChildAt(i));
                if (result != null) return result;
            }
        }
        return null;
    }

    static void open(View anchor, Runnable onSaved) {
        Boolean dark = rowIsDark(anchor);
        GlassDialog dialog = new GlassDialog(
                anchor.getContext(),
                dark != null ? dark : GlassDialog.night(anchor.getContext()),
                HostSettings.CLARITY);

        LinearLayout panel = dialog.panel;

        LinearLayout header = new LinearLayout(dialog.getContext());
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView subtitle = dialog.label("通透度", 15, dialog.muted);
        header.addView(subtitle, new LinearLayout.LayoutParams(0, -2, 1));

        TextView badge = dialog.label(GlassConfig.barClarity + "%", 16, dialog.accent);
        badge.setTypeface(Typeface.DEFAULT_BOLD);
        badge.setBackground(dialog.round(dialog.inset, 12));
        badge.setPadding(dialog.dp(12), dialog.dp(4), dialog.dp(12), dialog.dp(4));
        header.addView(badge);
        panel.addView(header, -1, -2);

        SeekBar seek = dialog.miuixSlider(100, GlassConfig.barClarity, dialog.accent);
        LinearLayout.LayoutParams seekLp = new LinearLayout.LayoutParams(-1, dialog.dp(28));
        seekLp.topMargin = dialog.dp(16);
        panel.addView(seek, seekLp);

        TextView hint = dialog.label("数值越高越通透，数值越低雾面与白遮罩越强，作用于底栏、聊天页悬浮按钮、输入框与弹窗。", 13, dialog.muted);
        hint.setLineSpacing(dialog.dp(3), 1f);
        LinearLayout.LayoutParams hintLp = new LinearLayout.LayoutParams(-1, -2);
        hintLp.topMargin = dialog.dp(14);
        panel.addView(hint, hintLp);

        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                badge.setText(progress + "%");
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });

        dialog.button("恢复默认", false, () -> {
            GlassConfig.saveBarClarity(60);
            LiquidGlassInstaller.invalidateAppearance();
            if (onSaved != null) onSaved.run();
        });
        dialog.button("取消", false, null);
        dialog.button("确定", true, () -> {
            GlassConfig.saveBarClarity(seek.getProgress());
            LiquidGlassInstaller.invalidateAppearance();
            if (onSaved != null) onSaved.run();
        });

        View.OnAttachStateChangeListener cleanup = new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) {}
            @Override public void onViewDetachedFromWindow(View v) { dialog.dismiss(); }
        };
        dialog.setOnDismissListener(d -> anchor.removeOnAttachStateChangeListener(cleanup));
        dialog.show();
        anchor.addOnAttachStateChangeListener(cleanup);
    }
}
