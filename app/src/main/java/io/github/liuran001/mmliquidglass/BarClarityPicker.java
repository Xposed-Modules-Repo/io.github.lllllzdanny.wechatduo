package io.github.liuran001.mmliquidglass;

import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

/** MIUIX-styled floating dialogs for liquid glass diffusion (0-100%) and bottom bar height (0-48dp). */
final class BarClarityPicker {
    private BarClarityPicker() {}

    private static Boolean rowIsDark(View row, String matchText) {
        if (row instanceof TextView && matchText.contentEquals(((TextView) row).getText())) {
            return Color.luminance(((TextView) row).getCurrentTextColor()) > .5;
        }
        if (row instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) row;
            for (int i = 0; i < group.getChildCount(); i++) {
                Boolean result = rowIsDark(group.getChildAt(i), matchText);
                if (result != null) return result;
            }
        }
        return null;
    }

    static void open(View anchor, Runnable onSaved) {
        openDiffusion(anchor, onSaved);
    }

    static void openDiffusion(View anchor, Runnable onSaved) {
        Boolean dark = rowIsDark(anchor, HostSettings.DIFFUSION);
        GlassDialog dialog = new GlassDialog(
                anchor.getContext(),
                dark != null ? dark : GlassDialog.night(anchor.getContext()),
                HostSettings.DIFFUSION);

        LinearLayout panel = dialog.panel;

        LinearLayout header = new LinearLayout(dialog.getContext());
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView subtitle = dialog.label("扩散强度", 15, dialog.muted);
        header.addView(subtitle, new LinearLayout.LayoutParams(0, -2, 1));

        TextView badge = dialog.label(GlassConfig.glassDiffusion + "%", 16, dialog.accent);
        badge.setTypeface(Typeface.DEFAULT_BOLD);
        badge.setBackground(dialog.round(dialog.inset, 12));
        badge.setPadding(dialog.dp(12), dialog.dp(4), dialog.dp(12), dialog.dp(4));
        header.addView(badge);
        panel.addView(header, -1, -2);

        SeekBar seek = dialog.miuixSlider(20, Math.round(GlassConfig.glassDiffusion / 5.0f), dialog.accent);
        LinearLayout.LayoutParams seekLp = new LinearLayout.LayoutParams(-1, dialog.dp(28));
        seekLp.topMargin = dialog.dp(16);
        panel.addView(seek, seekLp);

        TextView hint = dialog.label("数值越低越清透通亮，数值越高雾面扩散越强（默认 50%），作用于首页底栏、聊天页悬浮按钮与输入框。", 13, dialog.muted);
        hint.setLineSpacing(dialog.dp(3), 1f);
        LinearLayout.LayoutParams hintLp = new LinearLayout.LayoutParams(-1, -2);
        hintLp.topMargin = dialog.dp(14);
        panel.addView(hint, hintLp);

        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                badge.setText((progress * 5) + "%");
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });

        dialog.button("恢复默认", false, () -> {
            GlassConfig.saveGlassDiffusion(50);
            LiquidGlassInstaller.invalidateAppearance();
            if (onSaved != null) onSaved.run();
        });
        dialog.button("取消", false, null);
        dialog.button("确定", true, () -> {
            GlassConfig.saveGlassDiffusion(seek.getProgress() * 5);
            LiquidGlassInstaller.invalidateAppearance();
            if (onSaved != null) onSaved.run();
        });

        attachDismissCleanup(anchor, dialog);
    }

    static void openPopupDiffusion(View anchor, Runnable onSaved) {
        Boolean dark = rowIsDark(anchor, HostSettings.POPUP_DIFFUSION);
        GlassDialog dialog = new GlassDialog(
                anchor.getContext(),
                dark != null ? dark : GlassDialog.night(anchor.getContext()),
                HostSettings.POPUP_DIFFUSION);

        LinearLayout panel = dialog.panel;

        LinearLayout header = new LinearLayout(dialog.getContext());
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView subtitle = dialog.label("弹窗扩散强度", 15, dialog.muted);
        header.addView(subtitle, new LinearLayout.LayoutParams(0, -2, 1));

        TextView badge = dialog.label(GlassConfig.popupDiffusion + "%", 16, dialog.accent);
        badge.setTypeface(Typeface.DEFAULT_BOLD);
        badge.setBackground(dialog.round(dialog.inset, 12));
        badge.setPadding(dialog.dp(12), dialog.dp(4), dialog.dp(12), dialog.dp(4));
        header.addView(badge);
        panel.addView(header, -1, -2);

        SeekBar seek = dialog.miuixSlider(20, Math.round(GlassConfig.popupDiffusion / 5.0f), dialog.accent);
        LinearLayout.LayoutParams seekLp = new LinearLayout.LayoutParams(-1, dialog.dp(28));
        seekLp.topMargin = dialog.dp(16);
        panel.addView(seek, seekLp);

        TextView hint = dialog.label("单独调节右上角「+」菜单、聊天长按菜单等弹窗的液态玻璃扩散强度（默认 50%），数值越低越清透，数值越高雾面越浓。", 13, dialog.muted);
        hint.setLineSpacing(dialog.dp(3), 1f);
        LinearLayout.LayoutParams hintLp = new LinearLayout.LayoutParams(-1, -2);
        hintLp.topMargin = dialog.dp(14);
        panel.addView(hint, hintLp);

        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                badge.setText((progress * 5) + "%");
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });

        dialog.button("恢复默认", false, () -> {
            GlassConfig.savePopupDiffusion(50);
            if (onSaved != null) onSaved.run();
        });
        dialog.button("取消", false, null);
        dialog.button("确定", true, () -> {
            GlassConfig.savePopupDiffusion(seek.getProgress() * 5);
            if (onSaved != null) onSaved.run();
        });

        attachDismissCleanup(anchor, dialog);
    }

    static void openBarHeight(View anchor, Runnable onSaved) {
        Boolean dark = rowIsDark(anchor, HostSettings.BAR_HEIGHT);
        GlassDialog dialog = new GlassDialog(
                anchor.getContext(),
                dark != null ? dark : GlassDialog.night(anchor.getContext()),
                HostSettings.BAR_HEIGHT);

        LinearLayout panel = dialog.panel;

        LinearLayout header = new LinearLayout(dialog.getContext());
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView subtitle = dialog.label("悬浮距底高度", 15, dialog.muted);
        header.addView(subtitle, new LinearLayout.LayoutParams(0, -2, 1));

        TextView badge = dialog.label(GlassConfig.barOffsetDp + " dp", 16, dialog.accent);
        badge.setTypeface(Typeface.DEFAULT_BOLD);
        badge.setBackground(dialog.round(dialog.inset, 12));
        badge.setPadding(dialog.dp(12), dialog.dp(4), dialog.dp(12), dialog.dp(4));
        header.addView(badge);
        panel.addView(header, -1, -2);

        SeekBar seek = dialog.miuixSlider(48, Math.max(0, Math.min(48, GlassConfig.barOffsetDp)), dialog.accent);
        LinearLayout.LayoutParams seekLp = new LinearLayout.LayoutParams(-1, dialog.dp(28));
        seekLp.topMargin = dialog.dp(16);
        panel.addView(seek, seekLp);

        TextView hint = dialog.label("调节首页液态玻璃底栏距离屏幕底部的悬浮高度（0–48 dp，默认 16 dp）。", 13, dialog.muted);
        hint.setLineSpacing(dialog.dp(3), 1f);
        LinearLayout.LayoutParams hintLp = new LinearLayout.LayoutParams(-1, -2);
        hintLp.topMargin = dialog.dp(14);
        panel.addView(hint, hintLp);

        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                badge.setText(progress + " dp");
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });

        dialog.button("恢复默认", false, () -> {
            GlassConfig.saveBarOffsetDp(16);
            LiquidGlassInstaller.invalidateAppearance();
            if (onSaved != null) onSaved.run();
        });
        dialog.button("取消", false, null);
        dialog.button("确定", true, () -> {
            GlassConfig.saveBarOffsetDp(seek.getProgress());
            LiquidGlassInstaller.invalidateAppearance();
            if (onSaved != null) onSaved.run();
        });

        attachDismissCleanup(anchor, dialog);
    }

    private static void attachDismissCleanup(View anchor, GlassDialog dialog) {
        View.OnAttachStateChangeListener cleanup = new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) {}
            @Override public void onViewDetachedFromWindow(View v) { dialog.dismiss(); }
        };
        dialog.setOnDismissListener(d -> anchor.removeOnAttachStateChangeListener(cleanup));
        dialog.show();
        anchor.addOnAttachStateChangeListener(cleanup);
    }
}
