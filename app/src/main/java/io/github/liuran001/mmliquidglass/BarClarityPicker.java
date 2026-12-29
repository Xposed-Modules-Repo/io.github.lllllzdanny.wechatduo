package io.github.liuran001.mmliquidglass;

import android.app.AlertDialog;
import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

/** Native WeChat settings dialog for adjusting bottom-bar glass clarity (0-100%). */
final class BarClarityPicker {
    private BarClarityPicker() {}

    static void open(View anchor, Runnable onSaved) {
        Context context = anchor.getContext();
        float density = context.getResources().getDisplayMetrics().density;
        int pad = Math.round(20 * density);

        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, Math.round(12 * density), pad, Math.round(8 * density));

        TextView label = new TextView(context);
        label.setTextSize(15);
        label.setGravity(Gravity.CENTER_HORIZONTAL);
        root.addView(label);

        SeekBar seek = new SeekBar(context);
        seek.setMax(100);
        int initial = GlassConfig.barClarity;
        seek.setProgress(initial);
        LinearLayout.LayoutParams seekLp = new LinearLayout.LayoutParams(-1, -2);
        seekLp.topMargin = Math.round(14 * density);
        root.addView(seek, seekLp);

        TextView hint = new TextView(context);
        hint.setTextSize(12);
        hint.setAlpha(0.65f);
        hint.setGravity(Gravity.CENTER_HORIZONTAL);
        hint.setText("数值越高越通透，数值越低雾面与白遮罩越强");
        LinearLayout.LayoutParams hintLp = new LinearLayout.LayoutParams(-1, -2);
        hintLp.topMargin = Math.round(10 * density);
        root.addView(hint, hintLp);

        Runnable updateText = () -> label.setText("当前通透度：" + seek.getProgress() + "%");
        updateText.run();
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                updateText.run();
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });

        new AlertDialog.Builder(context)
                .setTitle(HostSettings.CLARITY)
                .setView(root)
                .setNeutralButton("恢复默认 (60%)", (d, w) -> {
                    GlassConfig.saveBarClarity(60);
                    if (onSaved != null) onSaved.run();
                })
                .setNegativeButton("取消", null)
                .setPositiveButton("确定", (d, w) -> {
                    GlassConfig.saveBarClarity(seek.getProgress());
                    if (onSaved != null) onSaved.run();
                })
                .show();
    }
}
