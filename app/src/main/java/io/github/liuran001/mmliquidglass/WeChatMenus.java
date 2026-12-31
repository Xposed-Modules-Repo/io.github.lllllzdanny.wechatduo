package io.github.liuran001.mmliquidglass;

import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.PopupWindow;
import android.widget.TextView;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.IdentityHashMap;

final class WeChatMenus implements View.OnAttachStateChangeListener, ViewTreeObserver.OnPreDrawListener {
    private static final int TAG = 0x7f5a0009;
    private final PopupWindow popup;
    private final View content, host;
    private final WeakReference<View> anchorRef;
    private final WeakReference<View> chatScopeRef;
    private boolean isChatMenu;
    private boolean isPlusMenu;
    private int shadowExpandAttempts;
    private float savedCardAlpha = 1f;
    private boolean alphaHiddenForExpand;
    private boolean dismissed;
    private final ArrayList<Runnable> undo = new ArrayList<>();
    private final IdentityHashMap<TextView, ColorStateList> textStates = new IdentityHashMap<>();
    private final IdentityHashMap<ImageView, IconState> iconStates = new IdentityHashMap<>();

    static void install() {
        for (String name : new String[]{"showAtLocation", "showAsDropDown"}) {
            try {
                LiquidGlassModule.hookAfter(PopupWindow.class.getMethod(name, View.class,
                        int.class, int.class, int.class), chain -> {
                    if (!GlassConfig.floatingChat && !GlassConfig.floatingTabs) return;
                    View anchor = (View) chain.getArg(0);
                    PopupWindow popup = (PopupWindow) chain.getThisObject();
                    if (ConversationMenu.capture(popup)) return;
                    View view = popup.getContentView();
                    if (anchor != null && view != null && view.getTag(TAG) == null && view instanceof ViewGroup
                            && anchor.getRootView() != view.getRootView()) {
                        // Lock parent scroll containers while the long-press popup
                        // is open so keeping the finger down and sliding cannot
                        // scroll the message list away from the popup.
                        for (android.view.ViewParent p = anchor.getParent(); p != null; p = p.getParent()) {
                            p.requestDisallowInterceptTouchEvent(true);
                        }
                        new WeChatMenus(popup, view, anchor);
                    }
                });
            } catch (ReflectiveOperationException | RuntimeException e) {
                LiquidGlassModule.logErr("popup style unavailable", e);
            }
        }
    }

    private WeChatMenus(PopupWindow popup, View content, View anchor) {
        this.popup = popup;
        this.content = content;
        this.host = anchor.getRootView();
        this.anchorRef = new WeakReference<>(anchor);
        this.chatScopeRef = new WeakReference<>(findChatScope(anchor));
        content.setTag(TAG, this);
        content.addOnAttachStateChangeListener(this);
        content.getViewTreeObserver().addOnPreDrawListener(this);
    }

    private static View findChatScope(View anchor) {
        View found = null;
        for (View v = anchor; v != null; ) {
            String name = v.getClass().getName();
            if (name.contains("ChattingUILayout") || name.contains("MMChattingListView")
                    || name.contains("ChattingUI")) {
                found = v;
            }
            android.view.ViewParent p = v.getParent();
            v = p instanceof View ? (View) p : null;
        }
        return found;
    }

    private boolean isChatAnchorGone() {
        View a = anchorRef.get();
        if (a == null || !a.isAttachedToWindow() || !a.isShown()) return true;
        View scope = chatScopeRef.get();
        if (scope != null) {
            if (!scope.isAttachedToWindow() || !scope.isShown()) return true;
            if (scope.getAlpha() < 0.05f) return true;
            int w = scope.getWidth();
            if (w > 0 && Math.abs(scope.getTranslationX()) > w * 0.12f) return true;
        }
        return false;
    }

    private void dismissPopup() {
        if (dismissed) return;
        dismissed = true;
        restore();
        try {
            if (popup.isShowing()) popup.dismiss();
        } catch (RuntimeException ignored) {
        }
    }

    private void watchChatLifecycle() {
        View.OnAttachStateChangeListener detachGuard = new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) {}
            @Override public void onViewDetachedFromWindow(View v) {
                dismissPopup();
            }
        };
        View a = anchorRef.get();
        if (a != null) {
            a.addOnAttachStateChangeListener(detachGuard);
            undo.add(() -> a.removeOnAttachStateChangeListener(detachGuard));
        }
        View scope = chatScopeRef.get();
        if (scope != null && scope != a) {
            scope.addOnAttachStateChangeListener(detachGuard);
            undo.add(() -> scope.removeOnAttachStateChangeListener(detachGuard));
        }
        ViewTreeObserver hostVto = host.getViewTreeObserver();
        ViewTreeObserver.OnPreDrawListener hostGuard = () -> {
            if (isChatAnchorGone()) {
                dismissPopup();
            }
            return true;
        };
        hostVto.addOnPreDrawListener(hostGuard);
        undo.add(() -> {
            if (hostVto.isAlive()) hostVto.removeOnPreDrawListener(hostGuard);
        });
    }

    @Override public boolean onPreDraw() {
        content.getViewTreeObserver().removeOnPreDrawListener(this);
        try {
            int result = style();
            if (result == 0) {
                restore();
            } else if (result < 0) {
                // PopupDecorView was just expanded for 360-degree shadow margin; skip this
                // pre-relayout frame and finish Frost capture + enter animation on the next pass
                // so host.draw() runs only once and the enter animation never janks mid-flight.
                content.getViewTreeObserver().addOnPreDrawListener(this);
                return false;
            }
        } catch (RuntimeException e) {
            restore();
            LiquidGlassModule.logErr("menu layout skipped", e);
        }
        return true;
    }

    /** Returns 1 if styled, 0 if not a target menu, -1 if deferred one frame after window expansion. */
    private int style() {
        View grid = content.findViewById(WeChatLayout.id(content, "kz_"));
        boolean chat = grid instanceof ViewGroup && (grid.findViewById(WeChatLayout.id(content, "jh3")) != null
                || grid.findViewById(WeChatLayout.id(content, "jh2")) != null);
        View row = content.findViewById(WeChatLayout.id(content, chat ? "cg7" : "m7g"));
        if (row == null) {
            if (!chat && GlassConfig.floatingTabs) {
                int r = stylePlusMenuFallback();
                if (r != 0) return r;
                return styleConversation();
            }
            return 0;
        }
        if (!(row.getParent() instanceof ViewGroup)) return 0;
        if (chat ? !GlassConfig.floatingChat : !GlassConfig.floatingTabs) return 0;
        this.isChatMenu = chat;
        this.isPlusMenu = !chat;
        if (chat) {
            if (isChatAnchorGone()) {
                dismissPopup();
                return 0;
            }
            watchChatLifecycle();
        }
        ViewGroup card = chat ? (ViewGroup) grid : (ViewGroup) row.getParent();
        if (!chat && card.getChildCount() != 4) return 0;
        if (card.getWidth() <= 0 || card.getHeight() <= 0) return 0;
        ArrayList<View> items = new ArrayList<>();
        collect(card, row.getId(), items);
        if (items.size() < (chat ? 1 : 4) || items.size() > 20) return 0;
        int label = WeChatLayout.id(content, "obc");
        int icon = WeChatLayout.id(content, "h5n");
        int divider = WeChatLayout.id(content, "d21");
        for (View item : items) {
            // Obfuscated popup adapter names change. Verify the direct rows
            // against the home menu layout before styling an unknown adapter.
            if (!chat && !card.getClass().getSimpleName().equals("z3")
                    && (item.getParent() != card || !(item.findViewById(divider) instanceof ImageView))) return 0;
            if (!(item.findViewById(label) instanceof TextView)
                    || !(item.findViewById(icon) instanceof ImageView)) return 0;
        }

        boolean dark = WeChatLayout.night(content);
        float dp = card.getResources().getDisplayMetrics().density;
        if (deferForShadowExpansion(card, dp)) return -1;
        // Search suggestions arrive after the initial grid. Their icon and
        // two labels can live outside cg7 and have different resource ids.
        IdentityHashMap<View, Boolean> styled = new IdentityHashMap<>();
        ViewTreeObserver.OnPreDrawListener refresh = () -> {
            if (chat && isChatAnchorGone()) {
                dismissPopup();
                return true;
            }
            if (chat) tintGrid(card, row.getId(), label, dark, false);
            items.clear();
            collect(card, row.getId(), items);
            for (int i = 0; i < items.size(); i++) {
                View item = items.get(i);
                View title = item.findViewById(label);
                if (!(title instanceof TextView)) continue;
                TextView text = (TextView) title;
                if (!styled.containsKey(item)) {
                    styled.put(item, true);
                    styleItem(item, text, chat, dark, dp);
                    if (!chat) hide(item.findViewById(divider));
                }
                if (!chat) {
                    int color = ink(text, false, dark);
                    applyText(text, color);
                    View image = item.findViewById(icon);
                    if (image instanceof ImageView) applyIcon((ImageView) image, color);
                }
            }
            return true;
        };
        observe(card, refresh);
        if (chat) {
            hide(content.findViewById(WeChatLayout.id(content, "co5")));
            hide(content.findViewById(WeChatLayout.id(content, "co6")));
            hide(card.findViewById(WeChatLayout.id(content, "jgn")));
            // The second divider changes id in every build from 3080 to 3240.
            if (card.getChildCount() == 5 && card.getChildAt(1).getId() == WeChatLayout.id(card, "jgn")
                    && card.getChildAt(2).getId() == WeChatLayout.id(card, "jh5")
                    && card.getChildAt(3).getClass() == View.class
                    && card.getChildAt(4) instanceof android.widget.LinearLayout) {
                hide(card.getChildAt(3));
            }
        } else if (card.getParent() instanceof View) {
            background((View) card.getParent(), null);
        }

        return surface(card, dark, dp) ? 1 : 0;
    }

    private void observe(View card, ViewTreeObserver.OnPreDrawListener refresh) {
        ViewTreeObserver observer = card.getViewTreeObserver();
        observer.addOnPreDrawListener(refresh);
        undo.add(() -> {
            if (observer.isAlive()) observer.removeOnPreDrawListener(refresh);
        });
        refresh.onPreDraw();
    }

    /** Version-independent fallback for the home '+' popup menu. */
    private int stylePlusMenuFallback() {
        ViewGroup card = findPlusMenuCard(content);
        if (card == null || card.getWidth() <= 0 || card.getHeight() <= 0) return 0;
        this.isPlusMenu = true;
        boolean dark = WeChatLayout.night(card);
        float dp = card.getResources().getDisplayMetrics().density;
        if (deferForShadowExpansion(card, dp)) return -1;
        if (card.getParent() instanceof View && card.getParent() != content) {
            background((View) card.getParent(), null);
        }
        background(content, null);
        int textColor = dark ? 0xfff5f5f7 : 0xff16171b;
        tintAllTextAndIcons(card, textColor);
        return surface(card, dark, dp) ? 1 : 0;
    }

    private static ViewGroup findPlusMenuCard(View root) {
        if (!(root instanceof ViewGroup)) return null;
        if (containsPlusMenuText(root)) {
            // Prefer the inner ListView or card container if present.
            ViewGroup list = findFirstList((ViewGroup) root);
            return list != null ? list : (ViewGroup) root;
        }
        return null;
    }

    private static boolean containsPlusMenuText(View v) {
        if (v instanceof TextView) {
            CharSequence t = ((TextView) v).getText();
            if (t != null) {
                String s = t.toString();
                if ("发起群聊".equals(s) || "添加朋友".equals(s) || "扫一扫".equals(s) || "收付款".equals(s)) {
                    return true;
                }
            }
        } else if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                if (containsPlusMenuText(vg.getChildAt(i))) return true;
            }
        }
        return false;
    }

    private static ViewGroup findFirstList(ViewGroup vg) {
        if (vg instanceof ListView) return vg;
        for (int i = 0; i < vg.getChildCount(); i++) {
            View c = vg.getChildAt(i);
            if (c instanceof ViewGroup) {
                ViewGroup found = findFirstList((ViewGroup) c);
                if (found != null) return found;
            }
        }
        return null;
    }

    private void tintAllTextAndIcons(View v, int color) {
        if (v instanceof TextView) {
            applyText((TextView) v, color);
        } else if (v instanceof ImageView && v.getWidth() > 0 && v.getHeight() > 0) {
            applyIcon((ImageView) v, color);
        } else if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                tintAllTextAndIcons(vg.getChildAt(i), color);
            }
        }
    }

    private int styleConversation() {
        ViewGroup wrapper = (ViewGroup) content;
        if (wrapper.getChildCount() != 1 || !(wrapper.getChildAt(0) instanceof ListView)) return 0;
        ListView list = (ListView) wrapper.getChildAt(0);
        if (list.getChildCount() < 2 || list.getChildCount() != list.getCount()) return 0;
        boolean known = false;
        for (int i = 0; i < list.getChildCount(); i++) {
            if (!(list.getChildAt(i) instanceof TextView)) return 0;
            CharSequence label = ((TextView) list.getChildAt(i)).getText();
            known |= "置顶该聊天".contentEquals(label) || "取消置顶".contentEquals(label)
                    || "不显示该聊天".contentEquals(label) || "删除该聊天".contentEquals(label);
        }
        if (!known || list.getWidth() <= 0 || list.getHeight() <= 0) return 0;
        boolean dark = WeChatLayout.night(list);
        float dp = list.getResources().getDisplayMetrics().density;
        if (deferForShadowExpansion(list, dp)) return -1;
        background(wrapper, null);
        for (int i = 0; i < list.getChildCount(); i++) {
            TextView item = (TextView) list.getChildAt(i);
            applyText(item, ink(item, true, dark));
        }
        return surface(list, dark, dp) ? 1 : 0;
    }

    private boolean deferForShadowExpansion(View card, float dp) {
        int padPx = Math.round(14f * dp);
        if (shadowExpandAttempts == 0) {
            clearPopupChrome(card);
            int res = expandPopupForShadow(card, padPx);
            if (res == 1) {
                shadowExpandAttempts = 1;
                // Keep PopupDecorView invisible until WindowManagerService actually finishes
                // resizing the window surface so the user never sees a pre-relayout frame.
                View decor = card.getRootView();
                savedCardAlpha = decor.getAlpha();
                alphaHiddenForExpand = true;
                decor.setAlpha(0f);
                undo.add(() -> decor.setAlpha(savedCardAlpha));
                return true;
            }
            shadowExpandAttempts = 99;
            return false;
        }
        if (shadowExpandAttempts < 5 && !hasShadowSpace(card, padPx)) {
            shadowExpandAttempts++;
            return true;
        }
        shadowExpandAttempts = 99;
        return false;
    }

    private static void trueUnscaledScreenPos(View view, int[] out) {
        float left = 0f, top = 0f;
        View v = view;
        while (v.getParent() instanceof View) {
            View p = (View) v.getParent();
            left += (v.getLeft() + v.getTranslationX()) - p.getScrollX();
            top += (v.getTop() + v.getTranslationY()) - p.getScrollY();
            v = p;
        }
        v.getLocationOnScreen(out);
        // Cancel the root view's own scale around its pivot so enter-animation scaling
        // on PopupDecorView never shifts the sampled screen coordinates.
        float sx = v.getScaleX();
        float sy = v.getScaleY();
        if (Math.abs(sx - 1f) > 1e-4f) {
            out[0] = Math.round(out[0] - v.getPivotX() * (1f - sx));
        }
        if (Math.abs(sy - 1f) > 1e-4f) {
            out[1] = Math.round(out[1] - v.getPivotY() * (1f - sy));
        }
        out[0] += Math.round(left);
        out[1] += Math.round(top);
    }

    private static boolean hasShadowSpace(View card, int padPx) {
        View decor = card.getRootView();
        if (decor == null || decor == card) return false;
        int[] dPos = new int[2], cPos = new int[2];
        trueUnscaledScreenPos(decor, dPos);
        trueUnscaledScreenPos(card, cPos);
        int need = Math.max(4, padPx - 4);
        return (cPos[0] - dPos[0]) >= need
                && (cPos[1] - dPos[1]) >= need
                && ((dPos[0] + decor.getWidth()) - (cPos[0] + card.getWidth())) >= need
                && ((dPos[1] + decor.getHeight()) - (cPos[1] + card.getHeight())) >= need;
    }

    private void clearPopupChrome(View card) {
        // Clear stock WeChat 9-patch/shadow backgrounds on all popup ancestors up to PopupDecorView
        // (preserving padding so shadow breathing room remains) and disable child clipping so our
        // soft outer glass shadow never gets clipped into dark corners.
        for (android.view.ViewParent p = card.getParent(); p instanceof View; p = p.getParent()) {
            View pv = (View) p;
            if (pv.getBackground() != null) {
                background(pv, null);
            }
            if (pv instanceof ViewGroup) {
                ViewGroup vg = (ViewGroup) pv;
                boolean oldClipChildren = vg.getClipChildren();
                boolean oldClipPadding = vg.getClipToPadding();
                if (oldClipChildren || oldClipPadding) {
                    undo.add(() -> {
                        vg.setClipChildren(oldClipChildren);
                        vg.setClipToPadding(oldClipPadding);
                    });
                    vg.setClipChildren(false);
                    vg.setClipToPadding(false);
                }
            }
        }
    }

    /**
     * Ensure the PopupWindow's DecorView has at least {@code padPx} of transparent margin around
     * {@code card} on all four sides so soft outer glass shadows fade out smoothly instead of
     * being hard-clipped into 4 dark corner triangles by the tight PopupWindow surface bounds.
     * Returns: 1 if window was expanded (caller should defer 1 frame), 0 if already roomy, -1 if unavailable.
     */
    private int expandPopupForShadow(View card, int padPx) {
        View decor = card.getRootView();
        if (decor == null || decor == card || !(decor.getLayoutParams() instanceof WindowManager.LayoutParams)) {
            return -1;
        }
        int[] dPos = new int[2], cPos = new int[2];
        decor.getLocationOnScreen(dPos);
        card.getLocationOnScreen(cPos);
        int spL = cPos[0] - dPos[0];
        int spT = cPos[1] - dPos[1];
        int spR = (dPos[0] + decor.getWidth()) - (cPos[0] + card.getWidth());
        int spB = (dPos[1] + decor.getHeight()) - (cPos[1] + card.getHeight());
        int addL = Math.max(0, padPx - spL);
        int addT = Math.max(0, padPx - spT);
        int addR = Math.max(0, padPx - spR);
        int addB = Math.max(0, padPx - spB);
        if (addL == 0 && addT == 0 && addR == 0 && addB == 0) {
            return 0;
        }
        WindowManager wm = (WindowManager) decor.getContext().getSystemService(android.content.Context.WINDOW_SERVICE);
        if (wm == null) return -1;
        WindowManager.LayoutParams lp = (WindowManager.LayoutParams) decor.getLayoutParams();
        int oldPL = decor.getPaddingLeft(), oldPT = decor.getPaddingTop();
        int oldPR = decor.getPaddingRight(), oldPB = decor.getPaddingBottom();
        int oldX = lp.x, oldY = lp.y, oldW = lp.width, oldH = lp.height, oldFlags = lp.flags;
        int oldAnim = lp.windowAnimations;

        decor.setPadding(oldPL + addL, oldPT + addT, oldPR + addR, oldPB + addB);
        if (lp.width > 0) lp.width += addL + addR;
        if (lp.height > 0) lp.height += addT + addB;
        int absGrav = Gravity.getAbsoluteGravity(lp.gravity, decor.getLayoutDirection());
        int hGrav = absGrav & Gravity.HORIZONTAL_GRAVITY_MASK;
        int vGrav = lp.gravity & Gravity.VERTICAL_GRAVITY_MASK;
        if (hGrav == Gravity.RIGHT) {
            lp.x -= addR;
        } else if (hGrav != Gravity.CENTER_HORIZONTAL) {
            lp.x -= addL;
        }
        if (vGrav == Gravity.BOTTOM) {
            lp.y -= addB;
        } else if (vGrav != Gravity.CENTER_VERTICAL) {
            lp.y -= addT;
        }
        if (lp.x < 0 || lp.y < 0) {
            lp.flags |= WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS;
        }
        // Disable WeChat's XML window animation so updateViewLayout does not conflict with it;
        // we play a silky GPU-accelerated spring-pop animation on the card instead.
        lp.windowAnimations = 0;
        try {
            wm.updateViewLayout(decor, lp);
        } catch (RuntimeException e) {
            decor.setPadding(oldPL, oldPT, oldPR, oldPB);
            lp.x = oldX;
            lp.y = oldY;
            lp.width = oldW;
            lp.height = oldH;
            lp.flags = oldFlags;
            lp.windowAnimations = oldAnim;
            return -1;
        }
        undo.add(() -> {
            decor.setPadding(oldPL, oldPT, oldPR, oldPB);
            lp.x = oldX;
            lp.y = oldY;
            lp.width = oldW;
            lp.height = oldH;
            lp.flags = oldFlags;
            lp.windowAnimations = oldAnim;
            if (decor.isAttachedToWindow()) {
                try {
                    wm.updateViewLayout(decor, lp);
                } catch (RuntimeException ignored) {
                }
            }
        });
        return 1;
    }

    private void playEnterAnimation(View card) {
        // Animate PopupDecorView (which includes the 14dp shadow margin on all 4 sides) instead
        // of card! Animating card.alpha < 1 triggers an offscreen saveLayer clipped tightly to
        // card's [0,0,w,h] bounds, which chops the outer shadow into 4 dark corner triangles
        // for the entire duration of the fade-in animation.
        View target = card.getRootView();
        if (target == null) target = card;
        int w = target.getWidth(), h = target.getHeight();
        if (w <= 0 || h <= 0) {
            if (alphaHiddenForExpand) target.setAlpha(savedCardAlpha);
            return;
        }
        final View animView = target;
        float oldPivotX = animView.getPivotX(), oldPivotY = animView.getPivotY();
        float oldScaleX = animView.getScaleX(), oldScaleY = animView.getScaleY();
        float targetAlpha = alphaHiddenForExpand ? savedCardAlpha : animView.getAlpha();
        // Top-right pivot for '+' menu, center pivot for chat long-press & conversation menus.
        animView.setPivotX(isPlusMenu ? w * 0.88f : w * 0.5f);
        animView.setPivotY(isPlusMenu ? h * 0.08f : h * 0.5f);
        animView.setScaleX(0.90f);
        animView.setScaleY(0.90f);
        animView.setAlpha(0f);
        android.view.animation.PathInterpolator interp =
                new android.view.animation.PathInterpolator(0.22f, 1.0f, 0.36f, 1.0f);
        animView.animate()
                .scaleX(1f)
                .scaleY(1f)
                .alpha(targetAlpha)
                .setDuration(190L)
                .setInterpolator(interp)
                .start();
        undo.add(() -> {
            animView.animate().cancel();
            animView.setPivotX(oldPivotX);
            animView.setPivotY(oldPivotY);
            animView.setScaleX(oldScaleX);
            animView.setScaleY(oldScaleY);
            animView.setAlpha(targetAlpha);
        });
    }

    private boolean surface(View card, boolean dark, float dp) {
        float radius = Math.min(24 * dp, Math.min(card.getWidth(), card.getHeight()) * .38f);
        clearPopupChrome(card);
        int padPx = Math.round(14f * dp);
        boolean hasShadowRoom = hasShadowSpace(card, padPx);
        Drawable surface = null;
        if (Build.VERSION.SDK_INT >= 31 && host.isAttachedToWindow() && host.isHardwareAccelerated()
                && card.isHardwareAccelerated()) {
            try {
                surface = Frost.capture(host, card, radius, dark, dp, hasShadowRoom, undo);
            } catch (RuntimeException e) {
                LiquidGlassModule.logErr("popup blur unavailable", e);
            }
        }
        boolean usesFrost = surface instanceof Frost;
        if (surface == null) surface = new MenuSurface(radius, dark, dp, false);
        boolean clip = card.getClipToOutline();
        float elevation = card.getElevation();
        float popupElevation = popup.getElevation();
        undo.add(() -> {
            card.setClipToOutline(clip);
            card.setElevation(elevation);
            popup.setElevation(popupElevation);
        });
        background(card, surface);
        // Frost renders its own RenderNode hardware-clipped rounded rect + soft BlurMaskFilter
        // outer shadow (matching the floating bottom bar), so disable native elevation & View
        // outline clipping to eliminate dark corner artifacts.
        card.setClipToOutline(!usesFrost);
        card.setElevation(usesFrost ? 0f : 8f * dp);
        popup.setElevation(0f);
        playEnterAnimation(card);
        return true;
    }

    private void background(View view, Drawable drawable) {
        Drawable old = view.getBackground();
        int l = view.getPaddingLeft(), r = view.getPaddingRight();
        int t = view.getPaddingTop(), b = view.getPaddingBottom();
        undo.add(() -> {
            view.setBackground(old);
            view.setPadding(l, t, r, b);
        });
        view.setBackground(drawable);
        view.setPadding(l, t, r, b);
    }

    private static boolean delete(CharSequence text) {
        return "删除".contentEquals(text) || "刪除".contentEquals(text)
                || "Delete".contentEquals(text) || "删除该聊天".contentEquals(text);
    }

    private static int ink(TextView title, boolean chat, boolean dark) {
        return chat && delete(title.getText()) ? (dark ? 0xffff9fa5 : 0xffbd1e32)
                : (dark ? 0xfff5f5f7 : 0xff16171b);
    }

    private void tintGrid(View view, int rowId, int labelId, boolean dark, boolean destructive) {
        if (view.getVisibility() != View.VISIBLE) return;
        if (view.getId() == rowId) {
            View title = view.findViewById(labelId);
            destructive = title instanceof TextView && delete(((TextView) title).getText());
        }
        int color = destructive ? (dark ? 0xffff9fa5 : 0xffbd1e32) : (dark ? 0xfff5f5f7 : 0xff16171b);
        if (view instanceof TextView) {
            if (view.getId() != labelId && !destructive) color = dark ? 0xffccd0db : 0xff444956;
            applyText((TextView) view, color);
        } else if (view instanceof ImageView) {
            if (view.getWidth() > 0 && view.getHeight() > 0) applyIcon((ImageView) view, color);
        } else if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                tintGrid(group.getChildAt(i), rowId, labelId, dark, destructive);
            }
        }
    }

    private void styleItem(View item, TextView title, boolean chat, boolean dark, float dp) {

        // Chat cells receive pressed state on the wrapper around cg7.
        View target = item;
        if (chat && item.getParent() instanceof ViewGroup) {
            ViewGroup parent = (ViewGroup) item.getParent();
            if (parent.getChildCount() == 1) {
                if (item.isClickable()) background(parent, null);
                else target = parent;
            }
        }
        StateListDrawable states = new StateListDrawable();
        int color = chat && delete(title.getText()) ? 0x20ff4545 : dark ? 0x26ffffff : 0x180e1828;
        int x = Math.round((chat ? 2 : 5) * dp), y = Math.round((chat ? 4 : 2) * dp);
        for (int state : new int[]{android.R.attr.state_pressed, android.R.attr.state_focused,
                android.R.attr.state_hovered}) {
            GradientDrawable highlight = new GradientDrawable();
            highlight.setColor(color);
            highlight.setCornerRadius(16 * dp);
            states.addState(new int[]{state}, new InsetDrawable(highlight, x, y, x, y));
        }
        states.setExitFadeDuration(120);
        background(target, states);
    }

    private void applyText(TextView title, int color) {
        if (!textStates.containsKey(title)) {
            ColorStateList old = title.getTextColors();
            textStates.put(title, old);
            undo.add(() -> title.setTextColor(old));
        }
        if (title.getCurrentTextColor() != color) title.setTextColor(color);
    }

    private void applyIcon(ImageView icon, int color) {
        IconState state = iconStates.get(icon);
        if (state == null) {
            state = new IconState(icon);
            iconStates.put(icon, state);
            undo.add(state::restore);
        }
        state.apply(color);
    }

    // Tint the composited glyph. WeImageView can draw its own path and can
    // replace its drawable after binding. Avoid invalidating it on every frame.
    private static final class IconState {
        private final ImageView view;
        private final int layerType;
        private final ColorFilter oldFilter;
        private final ColorStateList oldTint;
        private final PorterDuff.Mode oldMode;
        private final Paint paint = new Paint();
        private boolean settling;
        private ColorStateList tint;
        private Drawable drawable;
        private int applied;

        IconState(ImageView image) {
            view = image;
            layerType = image.getLayerType();
            oldFilter = image.getColorFilter();
            oldTint = image.getImageTintList();
            oldMode = image.getImageTintMode();
        }

        void apply(int color) {
            boolean changed = applied != color;
            if (changed) {
                applied = color;
                tint = ColorStateList.valueOf(color);
                paint.setColorFilter(new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN));
            }
            boolean rebound = changed || drawable != view.getDrawable();
            // WeImageView installs its own white tint during its first draw.
            // Let that pass finish, then correct once without a redraw loop.
            if (rebound || settling) {
                settling = rebound;
                view.setColorFilter(color, PorterDuff.Mode.SRC_IN);
                view.setImageTintList(tint);
                view.setImageTintMode(PorterDuff.Mode.SRC_IN);
                drawable = view.getDrawable();
                // Use GPU hardware layer (zero CPU bitmap allocation / software rasterization).
                view.setLayerType(View.LAYER_TYPE_HARDWARE, paint);
            }
        }

        void restore() {
            view.setColorFilter(oldFilter);
            view.setImageTintList(oldTint);
            view.setImageTintMode(oldMode);
            view.setLayerType(layerType, null);
        }
    }

    private static void collect(View v, int id, ArrayList<View> items) {
        if (v.getId() == id) items.add(v);
        else if (v instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) v;
            for (int i = 0; i < group.getChildCount(); i++) collect(group.getChildAt(i), id, items);
        }
    }

    private void hide(View v) {
        if (v == null) return;
        float alpha = v.getAlpha();
        undo.add(() -> v.setAlpha(alpha));
        v.setAlpha(0);
    }

    private void restore() {
        content.removeOnAttachStateChangeListener(this);
        if (content.getViewTreeObserver().isAlive()) content.getViewTreeObserver().removeOnPreDrawListener(this);
        content.setTag(TAG, null);
        for (int i = undo.size() - 1; i >= 0; i--) undo.get(i).run();
        undo.clear();
    }

    @Override public void onViewAttachedToWindow(View v) {}
    @Override public void onViewDetachedFromWindow(View v) { restore(); }

    private static class MenuSurface extends GradientDrawable {
        MenuSurface(float radius, boolean dark, float dp, boolean frosted) {
            setCornerRadius(radius);
            setOrientation(Orientation.TL_BR);
            if (dark) {
                setColors(frosted ? GlassMaterial.menuColors(true)
                        : new int[]{0xff38393e, 0xff242529});
            } else {
                setColors(frosted ? GlassMaterial.menuColors(false)
                        : new int[]{0xfff7f8fa, 0xffeceff4});
            }
            setStroke(Math.max(1, Math.round(.85f * dp)), dark ? 0x4affffff : 0x2a000000);
        }

        @Override public void getOutline(Outline outline) {
            super.getOutline(outline);
            outline.setAlpha(0.32f);
        }
    }

    // Hardware-accelerated 3D Liquid Glass menu surface matching the floating bottom bar:
    // soft outer ambient + contact shadow behind a RenderNode running LiquidGlass3DShader.
    @android.annotation.TargetApi(31)
    private static final class Frost extends MenuSurface {
        // Cache a single pre-compiled AGSL RuntimeShader on the UI thread to avoid 15-30ms
        // shader compilation stalls every time a popup opens.
        private static RuntimeShader sSharedShader3D;
        private static boolean sShaderInitAttempted;
        private final RenderNode node = new RenderNode("LiquidGlass menu");
        private final Outline nodeOutline = new Outline();
        private final RuntimeShader shader3D;
        private final boolean uses3D;
        private final Paint ambientShadow = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint contactShadow = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float radius;
        private final float dp;
        private final boolean dark;
        private final boolean drawOuterShadow;
        private int lastW = -1, lastH = -1, lastLeft = -1, lastTop = -1, lastDiffusion = -1;

        private static RuntimeShader sharedShader3D() {
            if (Build.VERSION.SDK_INT < 33) return null;
            if (!sShaderInitAttempted) {
                sShaderInitAttempted = true;
                sSharedShader3D = LiquidGlass3DShader.create();
            }
            return sSharedShader3D;
        }

        private Frost(float radius, boolean dark, float dp, boolean drawOuterShadow) {
            super(radius, dark, dp, true);
            this.radius = radius;
            this.dp = dp;
            this.dark = dark;
            this.drawOuterShadow = drawOuterShadow;
            this.shader3D = sharedShader3D();
            this.uses3D = this.shader3D != null;
            ambientShadow.setStyle(Paint.Style.FILL);
            ambientShadow.setColor(dark ? 0x42000000 : 0x20000000);
            ambientShadow.setMaskFilter(new BlurMaskFilter((dark ? 9f : 11f) * dp, BlurMaskFilter.Blur.OUTER));
            contactShadow.setStyle(Paint.Style.FILL);
            contactShadow.setColor(dark ? 0x2c000000 : 0x1c000000);
            contactShadow.setMaskFilter(new BlurMaskFilter(2.2f * dp, BlurMaskFilter.Blur.OUTER));
        }

        private void configureNode(int w, int h, int left, int top) {
            int diffusion = GlassConfig.popupDiffusion;
            if (w == lastW && h == lastH && left == lastLeft && top == lastTop && diffusion == lastDiffusion) {
                return;
            }
            lastW = w;
            lastH = h;
            lastLeft = left;
            lastTop = top;
            lastDiffusion = diffusion;
            float r = Math.min(radius, Math.min(w, h) * 0.45f);
            RenderEffect pre = GlassMaterial.frost(dp, GlassMaterial.menuBlurDp());
            if (uses3D && Build.VERSION.SDK_INT >= 33) {
                float bevel = Math.min(9.5f * dp, Math.min(w, h) * 0.42f);
                float refract = 9.5f * dp;
                node.setRenderEffect(LiquidGlass3DShader.buildEffect(
                        shader3D, pre, left, top, w, h, r, bevel, refract,
                        0.10f, dp, GlassConfig.popupDiffusionNorm(), dark, w * 0.5f, h * 0.5f, 0f));
            } else {
                node.setRenderEffect(pre);
            }
            nodeOutline.setRoundRect(left, top, left + w, top + h, r);
            node.setOutline(nodeOutline);
            node.setClipToOutline(true);
        }

        static Frost capture(View host, View card, float radius, boolean dark, float dp,
                             boolean drawOuterShadow, ArrayList<Runnable> undo) {
            Frost frost = new Frost(radius, dark, dp, drawOuterShadow);
            undo.add(frost.node::discardDisplayList);
            int[] origin = new int[2], pos = new int[2];
            trueUnscaledScreenPos(host, origin);
            trueUnscaledScreenPos(card, pos);
            int pad = Math.round(20 * dp);
            int cardW = card.getWidth(), cardH = card.getHeight();
            int left = Math.min(pad, Math.max(0, pos[0] - origin[0]));
            int top = Math.min(pad, Math.max(0, pos[1] - origin[1]));
            int right = Math.min(cardW + pad, host.getWidth() + origin[0] - pos[0]);
            int bottom = Math.min(cardH + pad, host.getHeight() + origin[1] - pos[1]);
            if (pos[0] < origin[0] || pos[1] < origin[1]
                    || right < cardW || bottom < cardH) return null;
            frost.node.setPosition(-left, -top, right, bottom);
            RecordingCanvas canvas = frost.node.beginRecording();
            try {
                canvas.translate(origin[0] - pos[0] + left, origin[1] - pos[1] + top);
                host.draw(canvas);
            } finally {
                frost.node.endRecording();
            }
            frost.configureNode(cardW, cardH, left, top);
            // Keep the frosted backdrop synced with live host changes at full frame rate
            // (e.g. when dragging/scrolling chat content underneath), while skipping redundant
            // re-captures during the 200ms enter animation unless the card truly moved/resized.
            final long createdAt = android.os.SystemClock.uptimeMillis();
            final int[] lastPos = {pos[0], pos[1], cardW, cardH};
            ViewTreeObserver vto = host.getViewTreeObserver();
            ViewTreeObserver.OnPreDrawListener sync = () -> {
                if (!card.isAttachedToWindow() || !host.isAttachedToWindow()) return true;
                int cw = card.getWidth(), ch = card.getHeight();
                if (cw <= 0 || ch <= 0) return true;
                trueUnscaledScreenPos(host, origin);
                trueUnscaledScreenPos(card, pos);
                boolean movedOrResized = Math.abs(pos[0] - lastPos[0]) > 1
                        || Math.abs(pos[1] - lastPos[1]) > 1
                        || cw != lastPos[2] || ch != lastPos[3];
                if (!movedOrResized && android.os.SystemClock.uptimeMillis() - createdAt < 200L) {
                    return true;
                }
                lastPos[0] = pos[0];
                lastPos[1] = pos[1];
                lastPos[2] = cw;
                lastPos[3] = ch;
                int l2 = Math.min(pad, Math.max(0, pos[0] - origin[0]));
                int t2 = Math.min(pad, Math.max(0, pos[1] - origin[1]));
                int r2 = Math.min(cw + pad, host.getWidth() + origin[0] - pos[0]);
                int b2 = Math.min(ch + pad, host.getHeight() + origin[1] - pos[1]);
                if (r2 >= cw && b2 >= ch) {
                    frost.node.setPosition(-l2, -t2, r2, b2);
                    RecordingCanvas rc = frost.node.beginRecording();
                    try {
                        rc.translate(origin[0] - pos[0] + l2, origin[1] - pos[1] + t2);
                        host.draw(rc);
                    } finally {
                        frost.node.endRecording();
                    }
                    frost.configureNode(cw, ch, l2, t2);
                    card.invalidate();
                }
                return true;
            };
            vto.addOnPreDrawListener(sync);
            undo.add(() -> {
                if (vto.isAlive()) vto.removeOnPreDrawListener(sync);
            });
            return frost;
        }

        @Override public void draw(Canvas canvas) {
            Rect b = getBounds();
            int w = b.width(), h = b.height();
            if (w <= 0 || h <= 0) return;
            float r = Math.min(radius, Math.min(w, h) * 0.45f);
            if (drawOuterShadow) {
                canvas.drawRoundRect(b.left, b.top, b.right, b.bottom, r, r, ambientShadow);
                canvas.drawRoundRect(b.left, b.top, b.right, b.bottom, r, r, contactShadow);
            }
            if (canvas.isHardwareAccelerated()) {
                canvas.drawRenderNode(node);
                if (!uses3D) super.draw(canvas);
            } else {
                super.draw(canvas);
            }
        }
    }
}
