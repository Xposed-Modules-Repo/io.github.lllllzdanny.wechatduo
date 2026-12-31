package io.github.liuran001.mmliquidglass;

import android.app.Dialog;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

// Resource-free MIUIX-styled floating dialog for both WeChat and the module app.
final class GlassDialog extends Dialog {
    final int ink, accent, onAccent, muted, surface, inset, trackBg;
    final LinearLayout panel, actions;
    final boolean dark;

    static boolean night(Context context) {
        return (context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    GlassDialog(Context context, boolean dark, String title) {
        super(context, dark ? android.R.style.Theme_Material_Dialog_NoActionBar
                : android.R.style.Theme_Material_Light_Dialog_NoActionBar);
        this.dark = dark;
        ink = dark ? 0xffedf5ef : 0xff16211a;
        accent = dark ? 0xff4cd98a : 0xff07c160;
        onAccent = dark ? 0xff062212 : Color.WHITE;
        muted = dark ? 0xff9aa9a0 : 0xff6d7b72;
        surface = dark ? 0xff222824 : Color.WHITE;
        inset = dark ? 0xff2c3530 : 0xfff0f3f1;
        trackBg = dark ? 0xff313b35 : 0xffe6ece8;

        Window window = getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setDimAmount(dark ? 0.56f : 0.36f);
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            window.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            WindowManager.LayoutParams lp = window.getAttributes();
            lp.y = dp(14);
            window.setAttributes(lp);
        }

        LinearLayout root = new LinearLayout(getContext());
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(round(surface, 32));
        root.setClipToOutline(true);
        root.setPadding(dp(24), dp(24), dp(24), dp(20));

        TextView heading = label(title, 20, ink);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        heading.setGravity(Gravity.CENTER_HORIZONTAL);
        if (android.os.Build.VERSION.SDK_INT >= 28) heading.setAccessibilityHeading(true);
        heading.setPadding(0, 0, 0, dp(16));
        root.addView(heading, -1, -2);

        ScrollView scroll = new ScrollView(getContext());
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        panel = new LinearLayout(getContext());
        panel.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(panel);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, -2, 1));

        actions = new LinearLayout(getContext());
        actions.setPadding(0, dp(20), 0, 0);
        root.addView(actions, -1, -2);

        setContentView(root);
        setCanceledOnTouchOutside(true);
    }

    @Override public void show() {
        super.show();
        Window window = getWindow();
        if (window != null) {
            android.util.DisplayMetrics dm = getContext().getResources().getDisplayMetrics();
            int width = Math.min(dp(420), dm.widthPixels - dp(28));
            window.setLayout(width, -2);
            View decor = window.getDecorView();
            decor.post(() -> {
                int maxH = Math.round(dm.heightPixels * 0.80f);
                if (decor.getHeight() > maxH) {
                    window.setLayout(width, maxH);
                }
            });
        }
    }

    TextView button(String text, boolean primary, Runnable onClick) {
        TextView button = label(text, 15, primary ? onAccent : ink);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setGravity(Gravity.CENTER);
        button.setMinHeight(dp(50));
        button.setFocusable(true);
        button.setBackground(round(primary ? accent : inset, 16));
        button.setOnClickListener(v -> {
            if (onClick != null) onClick.run();
            dismiss();
        });
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, text.length() > 3 ? 1.35f : 1);
        if (actions.getChildCount() > 0) params.setMarginStart(dp(10));
        actions.addView(button, params);
        return button;
    }

    /** MIUIX-style thick capsule slider with active fill and no protruding thumb. */
    SeekBar miuixSlider(int max, int progress, int fillColor) {
        SeekBar seek = new SeekBar(getContext());
        seek.setMax(max);
        seek.setProgress(progress);
        seek.setPadding(0, 0, 0, 0);
        seek.setThumb(new ColorDrawable(Color.TRANSPARENT));
        seek.setThumbOffset(0);
        seek.setSplitTrack(false);

        int height = dp(28);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(trackBg);
        bg.setCornerRadius(height / 2f);

        GradientDrawable fg = new GradientDrawable();
        fg.setColor(fillColor);
        fg.setCornerRadius(height / 2f);
        ClipDrawable clip = new ClipDrawable(fg, Gravity.START, ClipDrawable.HORIZONTAL);

        LayerDrawable layers = new LayerDrawable(new android.graphics.drawable.Drawable[]{bg, clip});
        layers.setId(0, android.R.id.background);
        layers.setId(1, android.R.id.progress);
        seek.setProgressDrawable(layers);
        seek.setMinimumHeight(height);
        return seek;
    }

    TextView label(String text, int size, int color) {
        TextView view = new TextView(getContext());
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        return view;
    }

    GradientDrawable round(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        return drawable;
    }

    int dp(int n) { return Math.round(n * getContext().getResources().getDisplayMetrics().density); }
}
