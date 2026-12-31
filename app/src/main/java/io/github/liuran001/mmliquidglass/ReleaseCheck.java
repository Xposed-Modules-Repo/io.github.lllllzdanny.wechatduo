package io.github.liuran001.mmliquidglass;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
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

    /** Show MIUIX-styled update dialog with richly formatted Markdown changelog. */
    static void showDialog(Context context, boolean dark, String tag, String url, String notes, String error, boolean manual) {
        if (tag == null && !manual) return;
        String title = error != null ? "检查更新失败" : tag == null ? "已是最新版本" : "发现新版本 " + tag;
        GlassDialog dialog = new GlassDialog(context, dark, title);
        int source = getUpdateSource(context);
        String src = sourceLabel(source);

        if (error != null) {
            TextView body = dialog.label(error, 14, dialog.muted);
            body.setLineSpacing(dialog.dp(4), 1f);
            dialog.panel.addView(body);
        } else if (tag == null) {
            TextView body = dialog.label("当前版本（v" + BuildConfig.VERSION_NAME + "）已是最新正式版。", 14, dialog.muted);
            body.setLineSpacing(dialog.dp(4), 1f);
            dialog.panel.addView(body);
            TextView srcBadge = dialog.label("当前更新源：" + src, 12, dialog.muted);
            srcBadge.setBackground(dialog.round(dialog.inset, 10));
            srcBadge.setPadding(dialog.dp(10), dialog.dp(5), dialog.dp(10), dialog.dp(5));
            LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-2, -2);
            sp.topMargin = dialog.dp(12);
            dialog.panel.addView(srcBadge, sp);
        } else {
            // Version transition + source badge row.
            LinearLayout metaRow = new LinearLayout(context);
            metaRow.setOrientation(LinearLayout.HORIZONTAL);
            metaRow.setGravity(Gravity.CENTER_VERTICAL);

            int accentSoft = Color.argb(dialog.dark ? 44 : 28,
                    Color.red(dialog.accent), Color.green(dialog.accent), Color.blue(dialog.accent));
            TextView verBadge = dialog.label("v" + BuildConfig.VERSION_NAME + "  →  " + tag, 12, dialog.accent);
            verBadge.setTypeface(Typeface.DEFAULT_BOLD);
            verBadge.setBackground(dialog.round(accentSoft, 10));
            verBadge.setPadding(dialog.dp(10), dialog.dp(4), dialog.dp(10), dialog.dp(4));
            metaRow.addView(verBadge, new LinearLayout.LayoutParams(-2, -2));

            View spacer = new View(context);
            metaRow.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

            TextView srcBadge = dialog.label(src, 12, dialog.muted);
            srcBadge.setBackground(dialog.round(dialog.inset, 10));
            srcBadge.setPadding(dialog.dp(10), dialog.dp(4), dialog.dp(10), dialog.dp(4));
            metaRow.addView(srcBadge, new LinearLayout.LayoutParams(-2, -2));

            LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(-1, -2);
            mp.bottomMargin = dialog.dp(12);
            dialog.panel.addView(metaRow, mp);

            // Structured Markdown changelog card.
            LinearLayout card = new LinearLayout(context);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(dialog.round(dialog.inset, 18));
            card.setPadding(dialog.dp(14), dialog.dp(12), dialog.dp(14), dialog.dp(12));

            String trimmed = notes != null ? notes.trim() : "";
            if (trimmed.isEmpty()) {
                TextView empty = dialog.label(src + " 已检测到新正式版 " + tag + "，是否立即下载安装包？", 14, dialog.muted);
                empty.setLineSpacing(dialog.dp(4), 1f);
                card.addView(empty);
            } else {
                renderMarkdownNotes(context, dialog, card, trimmed);
            }
            dialog.panel.addView(card, new LinearLayout.LayoutParams(-1, -2));
        }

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

    private static void renderMarkdownNotes(Context context, GlassDialog dialog, LinearLayout container, String markdown) {
        String[] lines = markdown.replace("\r\n", "\n").replace('\r', '\n').split("\n");
        int accentSoft = Color.argb(dialog.dark ? 42 : 24,
                Color.red(dialog.accent), Color.green(dialog.accent), Color.blue(dialog.accent));
        int dividerColor = dialog.dark ? 0x1FFFFFFF : 0x14000000;
        boolean hasItems = false;

        for (String raw : lines) {
            String trimmed = raw.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            // Horizontal rule (--- / *** / ___)
            if (trimmed.equals("---") || trimmed.equals("***") || trimmed.equals("___")) {
                View hr = new View(context);
                hr.setBackgroundColor(dividerColor);
                LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(-1, Math.max(1, dialog.dp(1)));
                hp.topMargin = dialog.dp(6);
                hp.bottomMargin = dialog.dp(8);
                container.addView(hr, hp);
                continue;
            }

            // Headings (# / ## / ### / ####)
            if (trimmed.startsWith("#")) {
                int level = 0;
                while (level < trimmed.length() && trimmed.charAt(level) == '#') level++;
                String headingText = trimmed.substring(level).trim();
                if (!headingText.isEmpty()) {
                    TextView tv = dialog.label("", level <= 2 ? 15 : 14, level >= 3 ? dialog.accent : dialog.ink);
                    tv.setTypeface(Typeface.DEFAULT_BOLD);
                    tv.setText(parseInlineMarkdown(headingText, dialog, level >= 3 ? dialog.accent : dialog.ink));
                    tv.setLineSpacing(dialog.dp(2), 1f);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
                    if (hasItems) lp.topMargin = dialog.dp(10);
                    lp.bottomMargin = dialog.dp(5);
                    container.addView(tv, lp);
                    hasItems = true;
                }
                continue;
            }

            // Callout / blockquote (> ...)
            if (trimmed.startsWith(">")) {
                String quoteText = trimmed.substring(1).trim();
                if (quoteText.startsWith("[!") && quoteText.contains("]")) {
                    quoteText = quoteText.substring(quoteText.indexOf(']') + 1).trim();
                }
                if (!quoteText.isEmpty()) {
                    LinearLayout callout = new LinearLayout(context);
                    callout.setOrientation(LinearLayout.HORIZONTAL);
                    callout.setBackground(dialog.round(accentSoft, 12));
                    callout.setPadding(dialog.dp(10), dialog.dp(8), dialog.dp(12), dialog.dp(8));

                    View bar = new View(context);
                    bar.setBackground(dialog.round(dialog.accent, 2));
                    LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(dialog.dp(3), -1);
                    bp.setMarginEnd(dialog.dp(9));
                    callout.addView(bar, bp);

                    TextView tv = dialog.label("", 13, dialog.ink);
                    tv.setText(parseInlineMarkdown(quoteText, dialog, dialog.ink));
                    tv.setLineSpacing(dialog.dp(3), 1f);
                    callout.addView(tv, new LinearLayout.LayoutParams(0, -2, 1f));

                    LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, -2);
                    if (hasItems) cp.topMargin = dialog.dp(4);
                    cp.bottomMargin = dialog.dp(8);
                    container.addView(callout, cp);
                    hasItems = true;
                }
                continue;
            }

            // Unordered or ordered list item (- / * / • / 1.)
            int leadingSpaces = 0;
            while (leadingSpaces < raw.length() && raw.charAt(leadingSpaces) == ' ') leadingSpaces++;
            String marker = null;
            String itemText = null;
            if (trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("• ")) {
                marker = leadingSpaces >= 2 ? "◦" : "•";
                itemText = trimmed.substring(2).trim();
            } else {
                int dotIdx = trimmed.indexOf(". ");
                if (dotIdx > 0 && dotIdx <= 3) {
                    boolean allDigits = true;
                    for (int k = 0; k < dotIdx; k++) {
                        if (!Character.isDigit(trimmed.charAt(k))) {
                            allDigits = false;
                            break;
                        }
                    }
                    if (allDigits) {
                        marker = trimmed.substring(0, dotIdx + 1);
                        itemText = trimmed.substring(dotIdx + 2).trim();
                    }
                }
            }

            if (marker != null && itemText != null) {
                LinearLayout row = new LinearLayout(context);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.TOP);

                TextView bullet = dialog.label(marker, 13, dialog.accent);
                bullet.setTypeface(Typeface.DEFAULT_BOLD);
                LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-2, -2);
                bp.setMarginEnd(dialog.dp(7));
                row.addView(bullet, bp);

                TextView tv = dialog.label("", 13, dialog.muted);
                tv.setText(parseInlineMarkdown(itemText, dialog, dialog.muted));
                tv.setLineSpacing(dialog.dp(3), 1f);
                row.addView(tv, new LinearLayout.LayoutParams(0, -2, 1f));

                LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
                if (leadingSpaces >= 2) rp.setMarginStart(dialog.dp(14));
                rp.bottomMargin = dialog.dp(5);
                container.addView(row, rp);
                hasItems = true;
                continue;
            }

            // Regular paragraph line
            TextView tv = dialog.label("", 13, dialog.muted);
            tv.setText(parseInlineMarkdown(trimmed, dialog, dialog.muted));
            tv.setLineSpacing(dialog.dp(3), 1f);
            LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(-1, -2);
            pp.bottomMargin = dialog.dp(6);
            container.addView(tv, pp);
            hasItems = true;
        }
    }

    private static CharSequence parseInlineMarkdown(String text, GlassDialog dialog, int baseColor) {
        SpannableStringBuilder sb = new SpannableStringBuilder();
        int codeBg = dialog.dark ? 0x26FFFFFF : 0x12000000;
        int n = text.length();
        int i = 0;
        while (i < n) {
            // Bold: **...**
            if (i + 1 < n && text.charAt(i) == '*' && text.charAt(i + 1) == '*') {
                int end = text.indexOf("**", i + 2);
                if (end > i + 2) {
                    int start = sb.length();
                    sb.append(text, i + 2, end);
                    int stop = sb.length();
                    sb.setSpan(new StyleSpan(Typeface.BOLD), start, stop, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    sb.setSpan(new ForegroundColorSpan(dialog.ink), start, stop, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    i = end + 2;
                    continue;
                }
            }
            // Inline code: `...`
            if (text.charAt(i) == '`') {
                int end = text.indexOf('`', i + 1);
                if (end > i + 1) {
                    int start = sb.length();
                    sb.append(' ').append(text, i + 1, end).append(' ');
                    int stop = sb.length();
                    sb.setSpan(new TypefaceSpan("monospace"), start, stop, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    sb.setSpan(new RelativeSizeSpan(0.92f), start, stop, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    sb.setSpan(new BackgroundColorSpan(codeBg), start, stop, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    sb.setSpan(new ForegroundColorSpan(dialog.ink), start, stop, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    i = end + 1;
                    continue;
                }
            }
            // Link: [label](url)
            if (text.charAt(i) == '[') {
                int closeBracket = text.indexOf("](", i + 1);
                if (closeBracket > i + 1) {
                    int closeParen = text.indexOf(')', closeBracket + 2);
                    if (closeParen > closeBracket + 2) {
                        int start = sb.length();
                        sb.append(text, i + 1, closeBracket);
                        int stop = sb.length();
                        sb.setSpan(new ForegroundColorSpan(dialog.accent), start, stop, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                        i = closeParen + 1;
                        continue;
                    }
                }
            }
            sb.append(text.charAt(i));
            i++;
        }
        return sb;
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
