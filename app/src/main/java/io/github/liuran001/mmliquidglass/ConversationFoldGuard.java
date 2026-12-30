package io.github.liuran001.mmliquidglass;

import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.TextView;
import java.lang.ref.WeakReference;

/**
 * Suppresses WeChat's redundant sticky "折叠置顶聊天" bar inside MainUIView when
 * the real inline fold row is already visible inside ConversationRecyclerView.
 *
 * MainUIView keeps a sibling LinearLayout with bottomMargin == native tab-bar
 * height (e.g. 208px). In landscape mode, when the inline fold row sits in the
 * bottom 208px behind our floating glass tab bar, WeChat assumes it is obscured
 * by the opaque stock tab bar and shows the floating duplicate right above it.
 */
final class ConversationFoldGuard implements View.OnLayoutChangeListener,
        View.OnAttachStateChangeListener, ViewTreeObserver.OnScrollChangedListener {
    private static final int TAG = 0x7f5a000c;
    private static final String CONVERSATION_RV = "com.tencent.mm.ui.conversation.recycler.ConversationRecyclerView";
    private static WeakReference<ConversationFoldGuard> sActive = new WeakReference<>(null);

    private final ViewGroup list;
    private WeakReference<View> stickyFoldRef = new WeakReference<>(null);
    private String stickyFoldText;
    private boolean stickySuppressed;

    private ConversationFoldGuard(ViewGroup list) {
        this.list = list;
        list.setTag(TAG, this);
        list.addOnLayoutChangeListener(this);
        list.addOnAttachStateChangeListener(this);
        list.getViewTreeObserver().addOnScrollChangedListener(this);
    }

    static void attach(ViewGroup list) {
        if (list == null || !CONVERSATION_RV.equals(list.getClass().getName()) || !list.isAttachedToWindow()) {
            return;
        }
        ConversationFoldGuard guard = (ConversationFoldGuard) list.getTag(TAG);
        if (guard == null) {
            guard = new ConversationFoldGuard(list);
        }
        sActive = new WeakReference<>(guard);
        guard.sync();
    }

    static void maintain() {
        ConversationFoldGuard guard = sActive.get();
        if (guard != null && guard.list.isAttachedToWindow()) {
            guard.sync();
        }
    }

    static void clear() {
        sActive = new WeakReference<>(null);
    }

    private View findStickyFoldBar() {
        View cached = stickyFoldRef.get();
        if (cached != null && cached.getParent() == list.getParent() && stickyFoldText != null) {
            return cached;
        }
        if (!(list.getParent() instanceof ViewGroup)) {
            return null;
        }
        ViewGroup parent = (ViewGroup) list.getParent();
        for (int i = 0; i < parent.getChildCount(); i++) {
            View child = parent.getChildAt(i);
            if (child == list || !(child instanceof ViewGroup)) continue;
            ViewGroup.LayoutParams lp = child.getLayoutParams();
            if (!(lp instanceof ViewGroup.MarginLayoutParams)) continue;
            if (((ViewGroup.MarginLayoutParams) lp).bottomMargin <= 0) continue;
            String text = findFirstText(child, 4);
            if (text != null && !text.isEmpty()) {
                stickyFoldRef = new WeakReference<>(child);
                stickyFoldText = text;
                return child;
            }
        }
        return null;
    }

    private boolean isInlineFoldRowVisible(String foldText) {
        int listH = list.getHeight();
        if (listH <= 0 || foldText == null) return false;
        int childCount = list.getChildCount();
        for (int i = 0; i < childCount; i++) {
            View child = list.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE) continue;
            if (child.getBottom() <= 0 || child.getTop() >= listH) continue;
            if (containsText(child, foldText, 4)) {
                return true;
            }
        }
        return false;
    }

    private void sync() {
        if (!GlassConfig.floatingTabs || !list.isAttachedToWindow()) {
            return;
        }
        View sticky = findStickyFoldBar();
        if (sticky == null || stickyFoldText == null) {
            return;
        }
        if (isInlineFoldRowVisible(stickyFoldText)) {
            stickySuppressed = true;
            if (sticky.getAlpha() != 0.0f) {
                sticky.setAlpha(0.0f);
            }
            if (sticky.getVisibility() == View.VISIBLE) {
                sticky.setVisibility(View.GONE);
            }
        } else if (stickySuppressed) {
            stickySuppressed = false;
            if (sticky.getAlpha() != 1.0f) {
                sticky.setAlpha(1.0f);
            }
        }
    }

    private static String findFirstText(View v, int depth) {
        if (v instanceof TextView) {
            CharSequence t = ((TextView) v).getText();
            if (t != null && t.length() > 0) return t.toString();
        }
        if (depth > 0 && v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                String r = findFirstText(vg.getChildAt(i), depth - 1);
                if (r != null) return r;
            }
        }
        return null;
    }

    private static boolean containsText(View v, String target, int depth) {
        if (v instanceof TextView) {
            CharSequence t = ((TextView) v).getText();
            if (t != null && target.contentEquals(t)) return true;
        }
        if (depth > 0 && v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                if (containsText(vg.getChildAt(i), target, depth - 1)) return true;
            }
        }
        return false;
    }

    @Override
    public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
        sync();
    }

    @Override
    public void onScrollChanged() {
        sync();
    }

    @Override
    public void onViewAttachedToWindow(View v) {
    }

    @Override
    public void onViewDetachedFromWindow(View v) {
        if (list.getViewTreeObserver().isAlive()) {
            list.getViewTreeObserver().removeOnScrollChangedListener(this);
        }
        list.removeOnLayoutChangeListener(this);
        list.removeOnAttachStateChangeListener(this);
        list.setTag(TAG, null);
        if (sActive.get() == this) {
            sActive = new WeakReference<>(null);
        }
    }
}
