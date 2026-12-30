package io.github.liuran001.mmliquidglass;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.DisplayCutout;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.*;
import io.github.libxposed.service.XposedService;
import io.github.libxposed.service.XposedServiceHelper;
import java.lang.ref.WeakReference;
import java.util.concurrent.Executors;
import java.util.concurrent.Executor;

public class SettingsActivity extends Activity {
    int ACCENT = 0xff07c160, INK = 0xff16211a, MUTED = 0xff6d7b72, BG = 0xfff6f8f6;
    private boolean dark;
    static final String PROJECT = "WeChatDuo";
    static final String URL = "https://github.com/llllLzDanny/" + PROJECT;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Executor IO = Executors.newSingleThreadExecutor();
    private static WeakReference<SettingsActivity> active = new WeakReference<>(null);
    private static XposedService service;
    private static boolean listening;
    private static String framework = "等待框架连接";
    private static String scope = "";
    LinearLayout body;
    TextView status, version, checkUpdate;
    Switch iconSwitch;
    private TextView release;
    private TextView failure, collect, viewReport;
    private final Runnable checkConnection = () -> {
        if (service == null) recordFrameworkFailure("打开模块 5 秒后仍未连接框架");
    };
    private final SharedPreferences.OnSharedPreferenceChangeListener reportsChanged =
            (prefs, key) -> updateReports();

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        dark = GlassDialog.night(this);
        if (dark) {
            ACCENT = 0xff4cd98a;
            INK = 0xffedf5ef;
            MUTED = 0xff9aa9a0;
            BG = 0xff151a17;
        }
        LauncherIconController.apply(this);
        if (Build.VERSION.SDK_INT >= 30) {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            getWindow().setAttributes(lp);
            getWindow().setDecorFitsSystemWindows(false);
        } else if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(lp);
        }
        getWindow().setStatusBarColor(android.graphics.Color.TRANSPARENT);
        getWindow().setNavigationBarColor(android.graphics.Color.TRANSPARENT);
        getWindow().getDecorView().setBackgroundColor(BG);
        getWindow().getDecorView().setSystemUiVisibility(dark ? 0 : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.setFillViewport(true);
        body = column();
        final int padH = dp(18), padTop = dp(12), padBottom = dp(28);
        body.setPadding(padH, padTop, padH, padBottom);
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            int left = 0, top = 0, right = 0, bottom = 0;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets sys = insets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                left = sys.left;
                top = sys.top;
                right = sys.right;
                bottom = sys.bottom;
            } else {
                left = insets.getSystemWindowInsetLeft();
                top = insets.getSystemWindowInsetTop();
                right = insets.getSystemWindowInsetRight();
                bottom = insets.getSystemWindowInsetBottom();
                if (Build.VERSION.SDK_INT >= 28) {
                    DisplayCutout cutout = insets.getDisplayCutout();
                    if (cutout != null) {
                        left = Math.max(left, cutout.getSafeInsetLeft());
                        top = Math.max(top, cutout.getSafeInsetTop());
                        right = Math.max(right, cutout.getSafeInsetRight());
                        bottom = Math.max(bottom, cutout.getSafeInsetBottom());
                    }
                }
            }
            body.setPadding(padH + left, padTop + top, padH + right, padBottom + bottom);
            return insets;
        });
        scroll.addView(body);
        buildPage();
        setContentView(scroll);
        scroll.requestApplyInsets();
        if (!listening) {
            listening = true;
            XposedServiceHelper.registerListener(new XposedServiceHelper.OnServiceListener() {
                @Override public void onServiceBind(XposedService bound) {
                    MAIN.post(() -> { service = bound; refresh(); });
                }
                @Override public void onServiceDied(XposedService lost) {
                    MAIN.post(() -> {
                        if (service != lost) return;
                        service = null;
                        framework = "框架未连接";
                        scope = "";
                        update();
                    });
                }
            });
        }
    }

    @Override protected void onResume() {
        super.onResume();
        active = new WeakReference<>(this);
        if (iconSwitch != null) iconSwitch.setChecked(LauncherIconController.isHidden(this));
        updateRelease(null, false);
        if (release != null) ReleaseCheck.check(this, false);
        if (failure != null) {
            Diagnostics.prefs(this).registerOnSharedPreferenceChangeListener(reportsChanged);
            MAIN.postDelayed(checkConnection, 5000);
            updateReports();
        }
        update();
        refresh();
    }

    @Override protected void onPause() {
        if (active.get() == this) active.clear();
        MAIN.removeCallbacks(checkConnection);
        if (failure != null) Diagnostics.prefs(this).unregisterOnSharedPreferenceChangeListener(reportsChanged);
        super.onPause();
    }

    private static void refresh() {
        if (service == null) {
            service = DuoFrameworkState.getBoundService();
        }
        XposedService bound = service;
        if (bound == null) return;
        IO.execute(() -> {
            try {
                String name = bound.getFrameworkName() + " " + bound.getFrameworkVersion();
                String targets = "";
                try {
                    java.util.List<String> apps = bound.getScope();
                    targets = apps.contains("com.tencent.mm") ? "已勾选微信" : "尚未勾选微信";
                } catch (RuntimeException ignored) {}
                String result = targets;
                MAIN.post(() -> {
                    if (service == bound) { framework = name; scope = result; update(); }
                });
            } catch (RuntimeException e) {
                MAIN.post(() -> {
                    if (service == bound) { framework = "暂时无法读取版本"; scope = ""; update(); }
                });
            }
        });
    }

    private static void update() {
        SettingsActivity page = active.get();
        if (page == null || page.isDestroyed()) return;
        if (page.status != null) page.status.setText(scope.isEmpty()
                ? framework : page.getString(R.string.framework_scope, framework, scope));
        if (page.version != null) page.version.setText(framework);
        if (page.failure != null && "尚未勾选应用".equals(scope))
            page.recordFrameworkFailure(framework + " · " + scope);
    }

    static void updateRelease(String error, boolean manual) {
        SettingsActivity page = active.get();
        if (page == null || page.isDestroyed() || page.isFinishing()) return;
        String tag = ReleaseCheck.available(page);
        if (page.release != null) {
            page.release.setVisibility(tag == null ? View.GONE : View.VISIBLE);
            if (tag != null) {
                String title = "发现新版本 " + tag + "   ·   查看发布页  ›";
                page.release.setText(title);
            }
        }
        if (page.checkUpdate == null) return;
        boolean waiting = ReleaseCheck.checking && ReleaseCheck.manualPending;
        page.checkUpdate.setText(waiting ? "正在检查…" : "检查更新");
        page.checkUpdate.setEnabled(!waiting);
        if (!manual || ReleaseCheck.checking) return;
        ReleaseCheck.showDialog(page, page.dark, tag, ReleaseCheck.downloadUrl(page),
                ReleaseCheck.releaseNotes(page), error, true);
    }

    private void openReleases() {
        ReleaseCheck.openUrl(this, ReleaseCheck.downloadUrl(this));
    }

    void buildPage() {
        LinearLayout nav = horizontal();
        TextView brand = text("WeChatDuo", 19, INK, true);
        nav.addView(brand, new LinearLayout.LayoutParams(0, -2, 1));
        TextView about = action("关于项目  ›");
        about.setOnClickListener(v -> startActivity(new Intent(this, AboutActivity.class)));
        nav.addView(about);
        add(body, nav, 0);
        FrameLayout banner = new FrameLayout(this);
        GradientDrawable sky = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xff059b4d, 0xff07c160, 0xff5be098});
        sky.setCornerRadius(dp(24));
        banner.setBackground(sky);
        banner.setClipToOutline(true);
        banner.addView(new View(this) {
            final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
                float x=w-dp(37), y=dp(28), r=dp(69);
                paint.setShader(new LinearGradient(x-r,y-r,x+r,y+r,
                        new int[]{0x99ffffff,0x10b8f5d2,0x665de29b,0xbee8fff0}, null, Shader.TileMode.CLAMP));
            }
            @Override protected void onDraw(Canvas c) {
                float x=getWidth()-dp(37), y=dp(28), r=dp(69);
                c.drawCircle(x,y,r,paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(dp(1));
                c.drawCircle(x,y,r-1,paint);
                paint.setStrokeWidth(dp(4));
                c.drawCircle(x,y,r-dp(11),paint);
                paint.setStyle(Paint.Style.FILL);
            }
            @Override protected void onMeasure(int widthSpec, int heightSpec) {
                setMeasuredDimension(MeasureSpec.getSize(widthSpec), MeasureSpec.getMode(heightSpec) == MeasureSpec.EXACTLY
                        ? MeasureSpec.getSize(heightSpec) : 0);
            }
        }, -1, -1);
        LinearLayout copy = column();
        copy.setPadding(dp(21),dp(24),dp(18),dp(23));
        add(copy, text("WeChatDuo", 25, Color.WHITE, true), 0);
        status = text("", 13, Color.WHITE, false);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        add(copy, status, 10);
        banner.addView(copy, -1, -2);
        add(body, banner, 10);
        release = action("");
        release.setGravity(Gravity.CENTER);
        release.setPadding(dp(14), dp(6), dp(14), dp(6));
        GradientDrawable notice = new GradientDrawable();
        notice.setColor(dark ? 0xff203a2b : 0xffdcf5e6);
        notice.setCornerRadius(dp(20));
        release.setBackground(notice);
        release.setOnClickListener(v -> openReleases());
        release.setVisibility(View.GONE);
        add(body, release, 12);
        LinearLayout diagnostics = card();
        add(diagnostics, text("适配诊断", 18, INK, true), 0);
        failure = text("", 14, MUTED, false);
        add(diagnostics, failure, 6);
        add(diagnostics, text("检测到异常时自动记录。仅保存在本机，不含聊天内容，复制后可自行反馈。", 13, MUTED, false), 4);
        LinearLayout actions = horizontal();
        collect = action("收集信息");
        viewReport = action("查看记录");
        collect.setGravity(Gravity.CENTER);
        collect.setTextColor(Color.WHITE);
        collect.setOnFocusChangeListener(null);
        GradientDrawable primary = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xff059b4d, 0xff07c160});
        primary.setCornerRadius(dp(24));
        collect.setBackground(primary);
        viewReport.setGravity(Gravity.CENTER);
        GradientDrawable secondary = new GradientDrawable();
        secondary.setColor(dark ? 0xff203a2b : 0xffe8f5ed);
        secondary.setCornerRadius(dp(24));
        viewReport.setBackground(secondary);
        actions.addView(collect, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams other = new LinearLayout.LayoutParams(0, -2, 1);
        other.setMarginStart(dp(10));
        actions.addView(viewReport, other);
        add(diagnostics, actions, 14);
        collect.setOnClickListener(v -> collectReport());
        viewReport.setOnClickListener(v -> showReport());
        LinearLayout general = card();
        add(general, text("通用", 18, ACCENT, true), 0);
        LinearLayout iconRow = horizontal();
        iconRow.setPadding(0, dp(10), 0, 0);
        LinearLayout iconCopy = column();
        add(iconCopy, text("隐藏桌面图标", 16, INK, true), 0);
        add(iconCopy, text("默认关闭。隐藏后仍可从 LSPosed 的模块页打开 WeChatDuo。", 13, MUTED, false), 4);
        iconRow.addView(iconCopy, new LinearLayout.LayoutParams(0, -2, 1));
        iconSwitch = new Switch(this);
        iconSwitch.setChecked(LauncherIconController.isHidden(this));
        iconSwitch.setMinHeight(dp(48));
        if (android.os.Build.VERSION.SDK_INT >= 23) {
            iconSwitch.setThumbTintList(android.content.res.ColorStateList.valueOf(ACCENT));
        }
        iconSwitch.setOnCheckedChangeListener((button, checked) -> {
            LauncherIconController.setHidden(this, checked);
            Toast.makeText(this, checked ? "桌面图标已隐藏，可从 LSPosed 打开" : "桌面图标已恢复",
                    Toast.LENGTH_SHORT).show();
        });
        iconRow.addView(iconSwitch);
        add(general, iconRow, 0);
    }

    private void recordFrameworkFailure(String reason) {
        Diagnostics.prefs(this).edit().putString("frameworkFailure", Diagnostics.now() + " · " + reason
                + "\n" + Diagnostics.environment(this)).apply();
    }

    private void updateReports() {
        String errors = Diagnostics.failures(this);
        boolean manual = Diagnostics.prefs(this).contains("manual");
        failure.setText(!errors.isEmpty() ? "已自动记录异常" : manual ? "已保存手动报告" : "暂无异常记录");
        viewReport.setVisibility(manual || !errors.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void collectReport() {
        collect.setEnabled(false);
        collect.setText("正在收集…");
        viewReport.setEnabled(false);
        String state = status.getText().toString();
        android.content.Context app = getApplicationContext();
        IO.execute(() -> {
            String report = Diagnostics.collect(app, state);
            Diagnostics.prefs(app).edit().putString("manual", report).apply();
            MAIN.post(() -> {
                if (isDestroyed() || isFinishing()) return;
                collect.setEnabled(true);
                collect.setText("收集信息");
                viewReport.setEnabled(true);
                if (hasWindowFocus()) showReport();
            });
        });
    }

    private void showReport() {
        String errors = Diagnostics.failures(this);
        String manual = Diagnostics.prefs(this).getString("manual", "");
        String report = (errors.isEmpty() ? "" : "自动记录\n" + errors + "\n\n") + manual;
        GlassDialog dialog = new GlassDialog(this, dark, "适配信息");
        TextView contents = text(report.trim(), 14, INK, false);
        contents.setLineSpacing(dp(3), 1);
        contents.setTextIsSelectable(true);
        contents.setPadding(dp(14), dp(12), dp(14), dp(12));
        contents.setBackground(dialog.round(dialog.inset, 18));
        dialog.panel.addView(contents, -1, -2);
        dialog.button("清空", false, () -> {
            Diagnostics.prefs(this).edit().clear().apply();
            updateReports();
        });
        dialog.button("关闭", false, null);
        dialog.button("复制", true, () -> {
            getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("WeChatDuo", report));
            Toast.makeText(this, "适配信息已复制", Toast.LENGTH_SHORT).show();
        });
        dialog.show();
    }

    int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }
    LinearLayout horizontal() {
        LinearLayout layout = new LinearLayout(this);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }
    LinearLayout card() {
        LinearLayout card = column();
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(dark ? 0xff1e2621 : Color.WHITE);
        bg.setCornerRadius(dp(19));
        card.setBackground(bg);
        card.setPadding(dp(18), dp(17), dp(18), dp(18));
        add(body, card, 14);
        return card;
    }
    void divider(LinearLayout parent) {
        View line = new View(this);
        line.setBackgroundColor(dark ? 0xff2c3a31 : 0xffe4ebe6);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, 1);
        params.topMargin = dp(15);
        parent.addView(line, params);
    }
    void add(LinearLayout parent, View child, int top) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(top);
        parent.addView(child, params);
    }
    TextView action(String title) {
        TextView button = text(title, 15, ACCENT, true);
        button.setBackground(null);
        button.setForeground(null);
        button.setOnFocusChangeListener((view, focused) ->
                button.setTextColor(focused ? INK : ACCENT));
        button.setMinHeight(dp(48));
        button.setGravity(Gravity.CENTER_VERTICAL);
        button.setFocusable(true);
        return button;
    }
    TextView text(String value, float size, int color, boolean bold) {
        TextView label = new TextView(this);
        label.setText(value);
        label.setTextSize(size);
        label.setTextColor(color);
        label.setLineSpacing(0, 1.1f);
        if (bold) label.setTypeface(Typeface.DEFAULT_BOLD);
        return label;
    }
}
