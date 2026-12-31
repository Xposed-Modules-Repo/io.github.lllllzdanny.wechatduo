package io.github.liuran001.mmliquidglass;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.ImageView;
import android.widget.RelativeLayout;
import android.widget.TextView;
import java.util.ArrayList;

// Observe the native RelativeLayout's dispatch. It still owns focus, click and long press.
final class WeChatHeader extends Drawable implements View.OnAttachStateChangeListener,
        ViewTreeObserver.OnPreDrawListener, Runnable {
    private static final int TAG = 0x7f5a000a;
    private final ViewGroup bar;
    private final View actions;
    private final View up;
    private final View arrow, unread;
    private final Drawable original;
    private final int left, right, visibility;
    private final float dp;
    private final Button[] keys;
    private final ArrayList<ViewGroup> clipped = new ArrayList<>();
    private final int[] screenLoc = new int[2];
    private final Spring topSlide = new Spring(1.0f, 340.0f, 0.5f, 0.0f);
    private final float baseBarTy;
    private int lastBarScreenY = Integer.MIN_VALUE;
    private int lastBarWidth = -1;
    private View toolbarContainer;
    private float oldZ;
    private android.view.ViewOutlineProvider oldOutline;

    private final ScrollEdge edge;
    private final KyantGlassRenderer renderer;
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Button pressed;
    private long lastFrame;
    private long lastContactsStyleMs;
    private int lastContactsPage = -1;
    private boolean lastContactsDark;
    private final int[] contactsLoc = new int[2];
    private boolean scheduled, restored, hidden;

    static void home(View root) {
        if (root == null) return;
        View bar = root.findViewById(WeChatLayout.id(root, "hb"));
        View actions = null;
        View search = null;
        View add = null;
        if (bar instanceof ViewGroup) {
            actions = bar.findViewById(WeChatLayout.id(bar, "coy"));
            if (actions instanceof ViewGroup && ((ViewGroup) actions).getChildCount() == 2) {
                search = actions.findViewById(WeChatLayout.id(bar, "jha"));
                add = actions.findViewById(WeChatLayout.id(bar, "jga"));
            }
        }
        // Fallback: version-independent lookup by contentDescription in the top bar.
        if (search == null || add == null || !(bar instanceof ViewGroup)) {
            View[] found = new View[2];
            findHomeActions(root, found, root.getResources().getDisplayMetrics().density);
            search = found[0];
            add = found[1];
            if (search == null || add == null) return;
            actions = add.getParent() instanceof View ? (View) add.getParent() : null;
            bar = findHeaderBar(actions, root);
        }
        if (!(bar instanceof ViewGroup) || bar.getTag(TAG) != null) return;
        if (actions == null || !search.isClickable() || !add.isClickable()) return;
        new WeChatHeader((ViewGroup) bar, actions, null, null, search, add, null, null);
    }

    private static void findHomeActions(View v, View[] out, float dp) {
        if (v == null || v.getVisibility() != View.VISIBLE || (out[0] != null && out[1] != null)) return;
        CharSequence desc = v.getContentDescription();
        if (desc != null && v.isClickable() && v.getWidth() > 0 && v.getHeight() > 0) {
            String s = desc.toString();
            int[] loc = new int[2];
            v.getLocationInWindow(loc);
            if (loc[1] >= 0 && loc[1] < Math.round(180f * dp)) {
                if (out[0] == null && (s.contains("搜索") || s.equalsIgnoreCase("Search"))) {
                    out[0] = v;
                } else if (out[1] == null && (s.contains("更多功能") || s.contains("更多") || s.equalsIgnoreCase("More"))) {
                    out[1] = v;
                }
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                findHomeActions(vg.getChildAt(i), out, dp);
            }
        }
    }

    private static ViewGroup findHeaderBar(View actions, View root) {
        if (actions == null || root == null) return null;
        float dp = root.getResources().getDisplayMetrics().density;
        int minW = Math.round(root.getWidth() * 0.75f);
        int minH = Math.round(36f * dp);
        int maxH = Math.round(96f * dp);
        ViewGroup best = null;
        for (android.view.ViewParent p = actions.getParent(); p instanceof ViewGroup; p = p.getParent()) {
            ViewGroup vg = (ViewGroup) p;
            if (vg == root) break;
            if (vg.getWidth() >= minW && vg.getHeight() >= minH && vg.getHeight() <= maxH) {
                best = vg;
                break;
            }
        }
        return best;
    }

    static WeChatHeader chat(View root, View wallpaper, ViewGroup list) {
        if (root == null || !root.getClass().getName().equals("com.tencent.mm.pluginsdk.ui.chat.ChattingUILayout")) return null;
        View bar = root.findViewById(WeChatLayout.id(root, "cob"));
        // Search opens a standalone ChattingUI. Its toolbar is a sibling of the
        // content, so only consider the action bar of the nearest AppCompat host.
        if (bar == null) {
            for (View v = root; v.getParent() instanceof ViewGroup;) {
                ViewGroup host = (ViewGroup) v.getParent();
                if (host.getClass().getName().equals("androidx.appcompat.widget.ActionBarOverlayLayout")) {
                    View container = WeChatLayout.unique(host, "androidx.appcompat.widget.ActionBarContainer");
                    if (container != null && container.getParent() == host && container.isShown()) {
                        bar = container.findViewById(WeChatLayout.id(root, "cob"));
                    }
                    break;
                }
                v = host;
            }
        }
        if (!(bar instanceof RelativeLayout) || bar.getLayoutDirection() != View.LAYOUT_DIRECTION_LTR) return null;
        View up = bar.findViewById(WeChatLayout.id(bar, "actionbar_up_indicator"));
        View more = bar.findViewById(WeChatLayout.id(bar, "fq"));
        View actions = bar.findViewById(WeChatLayout.id(bar, "coz"));
        if (up == null || !up.isClickable() || !(up.getParent() instanceof View)
                || !(more instanceof ImageView) || !more.isClickable() || actions == null
                || !more.isShown() || !up.isShown()) return null;
        View back = up.findViewById(WeChatLayout.id(bar, "a4p"));
        if (!(back instanceof ImageView) || actions.findViewById(more.getId()) != more) return null;
        return new WeChatHeader((ViewGroup) bar, actions, up, back, (View) up.getParent(), actions, wallpaper, list);
    }

    private WeChatHeader(ViewGroup bar, View actions, View up, View arrow, View first, View second,
                         View wallpaper, ViewGroup list) {
        this.bar = bar;
        this.actions = actions;
        this.up = up;
        this.arrow = arrow;
        View badge = up == null ? null : up.findViewById(WeChatLayout.id(bar, "osp"));
        unread = badge instanceof TextView && badge.getParent() == up && arrow.getParent() == up ? badge : null;
        dp = bar.getResources().getDisplayMetrics().density;
        baseBarTy = bar.getTranslationY();
        original = bar.getBackground();
        visibility = actions.getVisibility();

        left = up == null ? 0 : up.getPaddingLeft();
        right = up == null ? 0 : up.getPaddingRight();
        if (up != null) {
            // Shift the chevron's ink left without changing the measured button width.
            int inset = Math.round(1.2f * dp);
            up.setPadding(left + inset, up.getPaddingTop(),
                    right + Math.round(14 * dp) - inset, up.getPaddingBottom());
        }
        keys = new Button[]{new Button(first, up == null ? 0 : 14), new Button(second, up == null ? 0 : -10)};
        edge = up != null && Build.VERSION.SDK_INT >= 31
                ? new ScrollEdge(bar, wallpaper, list, dp, ChatFrost.BAND_DP, null) : null;
        renderer = new KyantGlassRenderer(dp);
        for (Button key : keys) {
            for (View v = key.target; v.getParent() instanceof ViewGroup;) {
                ViewGroup parent = (ViewGroup) v.getParent();
                if (parent.getClipChildren()) {
                    clipped.add(parent);
                    parent.setClipChildren(false);
                }
                if (parent.getClass().getName().endsWith(".ActionBarContainer")) {
                    if (toolbarContainer == null) {
                        toolbarContainer = parent;
                        oldZ = parent.getTranslationZ();
                        oldOutline = parent.getOutlineProvider();
                        parent.setOutlineProvider(null);
                        parent.setTranslationZ(oldZ + .01f);
                        if (parent.getParent() instanceof ViewGroup) {
                            ViewGroup root = (ViewGroup) parent.getParent();
                            if (root.getClipChildren()) {
                                clipped.add(root);
                                root.setClipChildren(false);
                            }
                        }
                    }
                    break;
                }
                if (parent.getHeight() > bar.getHeight()*2) break;
                v = parent;
            }
        }
        bar.setTag(TAG, this);
        bar.setBackground(this);
        bar.addOnAttachStateChangeListener(this);
        bar.getViewTreeObserver().addOnPreDrawListener(this);
        onPreDraw();
        bar.invalidate();
    }

    private final class Button {
        final View target;
        final GlassButtonInteraction fx = new GlassButtonInteraction();
        final RectF base = new RectF(), glass = new RectF();
        final float[] transform = new float[4], lit = new float[2];
        final float x, y, dx;
        Button(View v, float shift) {
            target = v;
            x = v.getTranslationX();
            y = v.getTranslationY();
            dx = shift * dp;
            target.setTranslationX(x + dx);
        }

        void layout() {
            if (target == null || !(target.getParent() instanceof View)) return;
            float cx = target.getLeft() + x + dx + target.getWidth() * .5f;
            for (View v = (View) target.getParent(); v != null && v != bar && v.getParent() instanceof View;
                 v = (View) v.getParent()) cx += v.getX();
            // Native home icons have asymmetric padding toward the middle of the pair.
            if (up == null) cx += (target.getLeft() == 0 ? 4 : -4) * dp;
            float cy = bar.getHeight() * .5f;
            float h = Math.min(cy - dp, (up == null ? 18.5f : 21.5f) * dp);
            // Match the available height even on compact chat toolbars.
            float w = h;
            if (unread != null && target == keys[0].target && arrow.getWidth() > 0) {
                // Anchor the left cap to the arrow alone. The native badge also
                // carries a trailing margin which is not part of its visible ink.
                cx += up.getX() + (arrow.getRight() + up.getPaddingRight() - target.getWidth()) * .5f;
                if (unread.getVisibility() == View.VISIBLE && unread.getWidth() > 0) {
                    float extra = ChatHeaderGeometry.extension(h, arrow.getRight(), up.getPaddingRight(),
                            unread.getRight(), dp);
                    cx += extra * .5f;
                    w += extra * .5f;
                }
            }
            if (base.left != cx-w || base.top != cy-h || base.right != cx+w || base.bottom != cy+h) {
                invalidateSelf();
            }
            base.set(cx-w,cy-h,cx+w,cy+h);
            update();
        }

        void update() {
            fx.computeTransform(base, dp, glass, transform, lit);
            target.setTranslationX(x + dx + transform[0]);
            target.setTranslationY(y + transform[1]);
            target.setScaleX(transform[2]);
            target.setScaleY(transform[3]);
        }

        void reset() {
            fx.reset();
            target.setTranslationX(x);
            target.setTranslationY(y);
            target.setScaleX(1);
            target.setScaleY(1);
        }
    }

    static void touch(View view, MotionEvent event) {
        Object tag = view.getTag(TAG);
        if (!(tag instanceof WeChatHeader)) return;
        WeChatHeader header = (WeChatHeader) tag;
        if (header.hidden) return;
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            header.pressed = null;
            for (Button key : header.keys) {
                if (key.base.contains(event.getX(), event.getY())) header.pressed = key;
            }
        }
        Button key = header.pressed;
        if (key == null) return;
        key.fx.onMotionEvent(event, key.base, view);
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) header.pressed = null;
        header.schedule();
    }

    private void schedule() {
        if (scheduled || restored) return;
        scheduled = true;
        bar.postOnAnimation(this);
    }

    @Override public void run() {
        scheduled = false;
        if (restored) return;
        long now = System.nanoTime();
        float dt = lastFrame == 0 ? .016f : Math.min(.05f, (now-lastFrame)*1e-9f);
        lastFrame = now;
        boolean active = false;
        for (Button key : keys) {
            active |= key.fx.step(dt);
            key.update();
        }
        boolean sliding = false;
        if (up != null && topSlide.isRunning()) {
            sliding = topSlide.update(dt);
            bar.setTranslationY(baseBarTy + topSlide.value());
        }
        invalidateSelf();
        if (bar.isShown() && (sliding || (active && bar.hasWindowFocus()))) {
            schedule();
            return;
        }
        lastFrame = 0;
        if (sliding) {
            topSlide.snapTo(0.0f);
            bar.setTranslationY(baseBarTy);
        }
        if (active) {
            pressed = null;
            for (Button key : keys) {
                key.fx.reset();
                key.update();
            }
        }
    }

    @Override public boolean onPreDraw() {
        if (restored) return true;
        if (up == null) {
            int page = LiquidGlassInstaller.selectedWeChatPage();
            if (page >= 0) hidden = page > 1;
            if (hidden && actions.getVisibility() == View.VISIBLE) actions.setVisibility(View.INVISIBLE);
            if (!hidden && actions.getVisibility() == View.INVISIBLE) actions.setVisibility(visibility);
            if (page == 1 && !hidden) {
                boolean dark = WeChatLayout.night(bar);
                long now = android.os.SystemClock.uptimeMillis();
                if (lastContactsPage != 1 || lastContactsDark != dark || now - lastContactsStyleMs >= 160L) {
                    lastContactsPage = 1;
                    lastContactsDark = dark;
                    lastContactsStyleMs = now;
                    styleContactsHeaders(bar.getRootView(), dark, dp, contactsLoc);
                }
            } else {
                lastContactsPage = page;
            }
            if (hidden) return true;
        } else {
            syncStatusBarSlide();
        }
        for (Button key : keys) key.layout();

        if (edge != null && edge.changed()) invalidateSelf();
        return true;
    }

    private void syncStatusBarSlide() {
        int w = bar.getWidth();
        if (!bar.isShown() || w <= 0 || bar.getHeight() <= 0) return;
        bar.getLocationOnScreen(screenLoc);
        int untranslatedY = Math.round(screenLoc[1] - (bar.getTranslationY() - baseBarTy));
        if (lastBarScreenY == Integer.MIN_VALUE || lastBarWidth != w) {
            lastBarScreenY = untranslatedY;
            lastBarWidth = w;
            if (topSlide.isRunning() || Math.abs(topSlide.value()) > 0.5f) {
                topSlide.snapTo(0.0f);
                bar.setTranslationY(baseBarTy);
            }
            return;
        }
        int deltaY = untranslatedY - lastBarScreenY;
        if (deltaY != 0) {
            lastBarScreenY = untranslatedY;
            float minJump = 8.0f * dp;
            float maxJump = 84.0f * dp;
            if (deltaY >= minJump && deltaY <= maxJump) {
                float offset = topSlide.value() - deltaY;
                topSlide.snapTo(offset);
                topSlide.animateTo(0.0f);
                bar.setTranslationY(baseBarTy + offset);
                schedule();
            }
        }
    }

    private static void styleContactsHeaders(View root, boolean dark, float dp, int[] loc) {
        if (!(root instanceof ViewGroup)) return;
        int bg = dark ? 0xFF191919 : 0xFFFFFFFF;
        int screenW = root.getResources().getDisplayMetrics().widthPixels;
        int maxRowH = Math.round(56f * dp);
        int divider = bg == 0xFFFFFFFF ? 0x16000000 : 0x1FFFFFFF;
        walkContactsHeaders((ViewGroup) root, bg, dp, screenW / 3, maxRowH, divider, loc, 0);
    }

    private static final class SectionBgDrawable extends Drawable {
        private final Paint fill = new Paint();
        private final Paint line = new Paint();
        private final float insetPx;
        private final float linePx;

        SectionBgDrawable(int bg, int dividerColor, float dp) {
            fill.setColor(bg);
            line.setColor(dividerColor);
            insetPx = 16f * dp;
            linePx = Math.max(1f, 0.55f * dp);
        }

        @Override public void draw(Canvas canvas) {
            Rect b = getBounds();
            canvas.drawRect(b, fill);
            canvas.drawRect(b.left + insetPx, b.top, b.right, b.top + linePx, line);
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter colorFilter) {}
        @Override public int getOpacity() { return PixelFormat.OPAQUE; }
    }

    private static void walkContactsHeaders(ViewGroup group, int bg, float dp, int leftThreshold,
                                            int maxRowH, int divider, int[] loc, int depth) {
        if (depth > 22 || group.getVisibility() != View.VISIBLE) return;
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE) continue;
            if (child instanceof TextView) {
                TextView tv = (TextView) child;
                CharSequence t = tv.getText();
                if (t != null && t.length() > 0 && t.length() <= 12) {
                    String s = t.toString().trim();
                    boolean isSection = false;
                    if (s.length() == 1) {
                        char c = s.charAt(0);
                        isSection = (c >= 'A' && c <= 'Z') || c == '#' || c == '☆' || c == '↑';
                    } else if ("星标朋友".equals(s) || "我的企业".equals(s)
                            || "我的企业及企业联系人".equals(s) || "超級好友".equals(s)) {
                        isSection = true;
                    }
                    if (isSection && tv.getHeight() > 0 && tv.getHeight() <= maxRowH) {
                        tv.getLocationOnScreen(loc);
                        // Exclude the right-side quick index bar.
                        if (loc[0] < leftThreshold) {
                            Drawable tvBg = tv.getBackground();
                            if (!(tvBg instanceof android.graphics.drawable.ColorDrawable)
                                    || ((android.graphics.drawable.ColorDrawable) tvBg).getColor() != bg) {
                                tv.setBackgroundColor(bg);
                            }
                            View row = null;
                            for (android.view.ViewParent p = tv.getParent(); p instanceof View; p = p.getParent()) {
                                View pv = (View) p;
                                if (pv.getHeight() > maxRowH) break;
                                row = pv;
                            }
                            if (row != null && !(row.getBackground() instanceof SectionBgDrawable)) {
                                row.setBackground(new SectionBgDrawable(bg, divider, dp));
                            }
                        }
                    }
                }
            } else if (child instanceof ViewGroup) {
                walkContactsHeaders((ViewGroup) child, bg, dp, leftThreshold, maxRowH, divider, loc, depth + 1);
            }
        }
    }

    @Override public void draw(Canvas c) {
        if (up == null) {
            if (original != null) {
                original.setBounds(getBounds());
                original.draw(c);
            }
            if (hidden) return;
            for (Button key : keys) {
                float strength = key.fx.glowAmount();
                if (strength <= .001f) continue;
                glow.setColor(WeChatLayout.night(bar) ? 0x36ffffff : 0x19000000);
                glow.setAlpha(Math.round(glow.getAlpha() * strength));
                c.drawOval(key.glass, glow);
                glow.setShader(new RadialGradient(key.lit[0], key.lit[1], 32 * dp,
                        0xaaffffff, 0x00ffffff, Shader.TileMode.CLAMP));
                glow.setAlpha(Math.round(190 * strength));
                c.drawOval(key.glass, glow);
                glow.setShader(null);
            }
            return;
        }

        boolean dark = WeChatLayout.night(bar);
        RenderNode source = null;
        int pad = 0;
        if (edge != null && c.isHardwareAccelerated()) {
            source = edge.draw(c, dark);
            pad = edge.pad;
            edge.paintFrost(c);
        }
        for (int i = 0; i < keys.length; i++) {
            Button key = keys[i];
            if (key.target.isShown()) renderer.draw(c, i, KyantGlassRenderer.HEADER_BUTTON, source, pad,
                    key.glass, key.glass.height()/2, dark, 0f, key.lit, key.fx.glowAmount());
        }
    }

    boolean attached() {
        return !restored && bar.isAttachedToWindow() && keys[1].target.isAttachedToWindow()
                && keys[0].target.isAttachedToWindow();
    }

    void restore() {
        if (restored) return;
        restored = true;
        bar.removeCallbacks(this);
        bar.removeOnAttachStateChangeListener(this);
        if (bar.getViewTreeObserver().isAlive()) bar.getViewTreeObserver().removeOnPreDrawListener(this);
        bar.setTag(TAG, null);
        if (bar.getBackground() == this) bar.setBackground(original);
        for (Button key : keys) key.reset();
        topSlide.snapTo(0.0f);
        bar.setTranslationY(baseBarTy);
        if (edge != null) edge.detach();
        if (toolbarContainer != null) {
            toolbarContainer.setTranslationZ(oldZ);
            toolbarContainer.setOutlineProvider(oldOutline);
        }
        for (ViewGroup group : clipped) group.setClipChildren(true);
        if (up != null) up.setPadding(left, up.getPaddingTop(), right, up.getPaddingBottom());
        else if (hidden) actions.setVisibility(visibility);
    }

    @Override public void onViewAttachedToWindow(View v) {}
    @Override public void onViewDetachedFromWindow(View v) { restore(); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    @Override public void setAlpha(int alpha) {}
    @Override public void setColorFilter(ColorFilter filter) {}
}
