package io.github.liuran001.mmliquidglass;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import javax.net.ssl.HttpsURLConnection;

final class ReleaseCheck {
    interface Callback {
        void onComplete(String tag, String downloadUrl, String notes, String error, boolean manual);
    }

    static final int SOURCE_GITHUB = 0;
    static final int SOURCE_CDN = 1;
    private static final String CDN_PREFIX = "https://gh-proxy.com/";
    private static final String REPOSITORY = "llllLzDanny/" + SettingsActivity.PROJECT;
    static final String PAGE = "https://github.com/" + REPOSITORY + "/releases/latest";
    private static final String API = "https://api.github.com/repos/" + REPOSITORY + "/releases/latest";
    private static final String KEY_AUTO_CHECK = "auto_check_update";
    private static final String KEY_UPDATE_SOURCE = "update_source";
    private static final Executor WORKER = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    static boolean checking;
    static boolean manualPending;

    private ReleaseCheck() {}

    private static SharedPreferences cache(Context app) {
        return app.getSharedPreferences("releases", Context.MODE_PRIVATE);
    }

    static boolean isAutoCheckEnabled(Context context) {
        return cache(context.getApplicationContext()).getBoolean(KEY_AUTO_CHECK, true);
    }

    static void setAutoCheckEnabled(Context context, boolean enabled) {
        cache(context.getApplicationContext()).edit().putBoolean(KEY_AUTO_CHECK, enabled).apply();
    }

    static int getUpdateSource(Context context) {
        return cache(context.getApplicationContext()).getInt(KEY_UPDATE_SOURCE, SOURCE_GITHUB);
    }

    static void setUpdateSource(Context context, int source) {
        cache(context.getApplicationContext()).edit().putInt(KEY_UPDATE_SOURCE, source).apply();
    }

    static String sourceLabel(int source) {
        return source == SOURCE_CDN ? "CDN 加速源" : "GitHub";
    }

    static String applySourceUrl(Context context, String rawUrl) {
        String base = (rawUrl == null || rawUrl.isEmpty()) ? PAGE : rawUrl;
        if (getUpdateSource(context) == SOURCE_CDN && !base.startsWith(CDN_PREFIX)) {
            return CDN_PREFIX + base;
        }
        return base;
    }

    static String available(Context context) {
        String tag = cache(context).getString("tag", "");
        try {
            String installed = context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionName;
            return ReleaseVersion.newer(tag, installed) ? tag : null;
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    static String downloadUrl(Context context) {
        String url = cache(context).getString("download_url", "");
        return applySourceUrl(context, url);
    }

    static String releaseNotes(Context context) {
        return cache(context).getString("notes", "");
    }

    static void check(Context context, boolean manual) {
        check(context, manual, false, null);
    }

    static void check(Context context, boolean manual, boolean bypassThrottle, Callback callback) {
        Context app = context.getApplicationContext();
        if (checking) {
            manualPending |= manual;
            SettingsActivity.updateRelease(null, false);
            return;
        }
        long now = System.currentTimeMillis();
        long age = now - cache(app).getLong("attempt", 0);
        if (!manual && !bypassThrottle && age >= 0 && age < 6 * 60 * 60 * 1000L) return;
        final int source = getUpdateSource(app);
        final String src = sourceLabel(source);
        checking = true;
        manualPending = manual;
        cache(app).edit().putLong("attempt", now).apply();
        SettingsActivity.updateRelease(null, false);
        WORKER.execute(() -> {
            String error;
            try {
                error = fetch(app, source);
            } catch (Exception e) {
                error = "未能连接 " + src + "，请检查网络后重试。";
            }
            String result = error;
            MAIN.post(() -> {
                checking = false;
                boolean wasManual = manualPending;
                manualPending = false;
                SettingsActivity.updateRelease(result, wasManual);
                if (callback != null) {
                    callback.onComplete(available(app), downloadUrl(app), releaseNotes(app), result, wasManual);
                }
            });
        });
    }

    /** Show MIUIX-styled update dialog with direct GitHub Release APK download. */
    static void showDialog(Context context, boolean dark, String tag, String url, String notes, String error, boolean manual) {
        if (tag == null && !manual) return;
        String title = error != null ? "检查更新失败" : tag == null ? "已是最新版本" : "发现新版本 " + tag;
        GlassDialog dialog = new GlassDialog(context, dark, title);
        String detail;
        int source = getUpdateSource(context);
        String src = sourceLabel(source);
        if (error != null) {
            detail = error;
        } else if (tag == null) {
            detail = "当前版本（v" + BuildConfig.VERSION_NAME + "）已是最新正式版。\n\n当前更新源：" + src;
        } else {
            String bodyText = (notes != null && !notes.trim().isEmpty())
                    ? notes.trim()
                    : src + " 已检测到新正式版 " + tag + "，是否立即下载安装包？";
            detail = bodyText + "\n\n当前下载源：" + src;
        }
        android.widget.TextView body = dialog.label(detail, 14, dialog.muted);
        body.setLineSpacing(dialog.dp(4), 1f);
        dialog.panel.addView(body);

        if (tag != null && error == null) {
            dialog.button("暂不下载", false, null);
            dialog.button("立即下载", true, () -> openUrl(context, url != null && !url.isEmpty() ? url : downloadUrl(context)));
        } else {
            dialog.button("关闭", false, null);
            String pageBtn = source == SOURCE_CDN ? "前往 CDN 发布页" : "前往 GitHub";
            dialog.button(pageBtn, true, () -> openUrl(context, applySourceUrl(context, PAGE)));
        }
        dialog.show();
    }

    static void openUrl(Context context, String url) {
        try {
            context.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (android.content.ActivityNotFoundException e) {
            Toast.makeText(context, "未找到可用的浏览器或下载器", Toast.LENGTH_SHORT).show();
        }
    }

    private static String fetch(Context app, int source) throws Exception {
        String src = sourceLabel(source);
        String endpoint = source == SOURCE_CDN ? (CDN_PREFIX + API) : API;
        HttpsURLConnection connection = (HttpsURLConnection) new URL(endpoint).openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(6000);
        connection.setReadTimeout(8000);
        connection.setUseCaches(false);
        connection.setRequestProperty("Accept", "application/vnd.github+json");
        connection.setRequestProperty("User-Agent", "WeChatDuo-Android");
        try {
            int status = connection.getResponseCode();
            if (status == 404) return src + " 未找到公开正式版，请稍后重试。";
            if (status == 403 || status == 429) return src + " 暂时限制了请求，请稍后重试。";
            if (status != 200) return src + " 暂时不可用（HTTP " + status + "）。";
            try (InputStream stream = connection.getInputStream()) {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int count;
                while ((count = stream.read(buf)) != -1) {
                    if (bytes.size() + count > 512 * 1024) throw new IOException("Release metadata too large");
                    bytes.write(buf, 0, count);
                }
                JSONObject json = new JSONObject(bytes.toString("UTF-8"));
                String tag = json.optString("tag_name");
                if (json.optBoolean("draft") || json.optBoolean("prerelease") || !ReleaseVersion.valid(tag))
                    return "无法识别 " + src + " 返回的正式版标签。";
                String apkUrl = "";
                String fallbackApkUrl = "";
                JSONArray assets = json.optJSONArray("assets");
                if (assets != null) {
                    for (int i = 0; i < assets.length(); i++) {
                        JSONObject asset = assets.optJSONObject(i);
                        if (asset == null) continue;
                        String name = asset.optString("name", "");
                        String dl = asset.optString("browser_download_url", "");
                        if (name.endsWith(".apk") && !dl.isEmpty()) {
                            if (name.equals("WeChatDuo-latest.apk")) {
                                fallbackApkUrl = dl;
                            } else {
                                apkUrl = dl;
                                break;
                            }
                        }
                    }
                }
                if (apkUrl.isEmpty()) apkUrl = fallbackApkUrl;
                if (apkUrl.isEmpty()) apkUrl = json.optString("html_url", PAGE);
                String notes = json.optString("body", "");
                cache(app).edit()
                        .putString("tag", tag)
                        .putString("download_url", apkUrl)
                        .putString("notes", notes)
                        .apply();
                return null;
            }
        } finally {
            connection.disconnect();
        }
    }
}
