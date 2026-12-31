package io.github.liuran001.mmliquidglass;

import android.view.View;
import android.view.ViewGroup;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.WeakHashMap;

/** Extend RecyclerView's recycling bounds without shifting its content anchors. */
final class ChatViewport {
    private static final WeakHashMap<Object, int[]> EXTRAS = new WeakHashMap<>();
    private static boolean attempted, installed;
    private final ViewGroup list;
    private final View wrapper;
    private final ViewGroup.MarginLayoutParams margins;
    private final int topMargin, bottomMargin;
    private final Object manager;
    private final int[] insets = new int[3];
    private int marginAbove, marginBelow;

    static int extra(Object manager, int side) {
        if (android.os.Looper.myLooper() != android.os.Looper.getMainLooper()) return 0;
        int[] insets = EXTRAS.get(manager);
        return insets == null || side < 0 || side >= insets.length ? 0 : insets[side];
    }

    // When history is prepended, WeChat passes an attached row's absolute top
    // to setSelectionFromTop. LinearLayoutManager adds both the native tips
    // padding and our toolbar inset to that value on its next layout.
    static int anchorOffset(ViewGroup list, int offset) {
        int above = extra(list, 0);
        if (above == 0 || !list.isShown() || offset == Integer.MIN_VALUE) return offset;
        for (int i = 0; i < list.getChildCount(); i++) {
            View row = list.getChildAt(i);
            if (row.getVisibility() == View.VISIBLE && row.getTop() == offset) {
                return offset - list.getPaddingTop() - above;
            }
        }
        return offset;
    }

    static ChatViewport bind(ViewGroup list) {
        if (list == null || !(list.getParent() instanceof View)) return null;
        View wrapper = (View) list.getParent();
        int h = wrapper.getLayoutParams().height;
        if (!"com.tencent.mm.ui.chatting.view.MMChattingListView".equals(wrapper.getClass().getName())
                || !(wrapper.getParent() instanceof ViewGroup)
                || !(wrapper.getLayoutParams() instanceof ViewGroup.MarginLayoutParams)
                || (h != ViewGroup.LayoutParams.MATCH_PARENT && h != 0)) return null;
        try {
            Method getter = list.getClass().getMethod("getLayoutManager");
            Class<?> type = getter.getReturnType();
            if (!"androidx.recyclerview.widget.RecyclerView$LayoutManager".equals(type.getName())) return null;
            Object manager = getter.invoke(list);
            if (manager == null) return null;
            if (!attempted) {
                attempted = true;
                Method top = type.getMethod("getPaddingTop");
                Method bottom = type.getMethod("getPaddingBottom");
                Method space = wrapper.getClass().getDeclaredMethod("getBottomSpace");
                if (space.getReturnType() != int.class
                        || !Modifier.isPublic(space.getModifiers())
                        || Modifier.isStatic(space.getModifiers())) return null;
                Method selection = list.getClass().getMethod("setSelectionFromTop", int.class, int.class);
                if (selection.getReturnType() != void.class || !"com.tencent.mm.pluginsdk.ui.tools.ChattingRecyclerView"
                        .equals(selection.getDeclaringClass().getName())) return null;
                if (top.getReturnType() != int.class || bottom.getReturnType() != int.class) return null;
                LiquidGlassModule.hookChatAnchor(selection);
                LiquidGlassModule.hookChatPadding(top, 0);
                LiquidGlassModule.hookChatPadding(bottom, 1);
                LiquidGlassModule.hookChatBottomSpace(space);
                installed = true;
                LiquidGlassModule.log(android.util.Log.INFO, "Chat viewport hooks installed");
            }
            return installed ? new ChatViewport(manager, list, wrapper) : null;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LiquidGlassModule.logErr("chat viewport unavailable", e);
            return null;
        }
    }

    private ChatViewport(Object manager, ViewGroup list, View wrapper) {
        this.manager = manager;
        this.list = list;
        this.wrapper = wrapper;
        margins = (ViewGroup.MarginLayoutParams) wrapper.getLayoutParams();
        topMargin = margins.topMargin;
        bottomMargin = margins.bottomMargin;
    }

    void update(int above, int below) {
        update(above, below, below);
    }

    void update(int above, int extendBelow, int padBelow) {
        // ChatTipsBarGroup animates the RecyclerView padding itself. Only the
        // layout manager sees the additional space reserved for the glass.
        if (wrapper.getLayoutParams() != margins || (above == 0 && extendBelow == 0 && padBelow == 0)) {
            EXTRAS.remove(manager, insets);
            EXTRAS.remove(list, insets);
            EXTRAS.remove(wrapper, insets);
            above = extendBelow = padBelow = 0;
        } else if (EXTRAS.get(manager) != insets) {
            EXTRAS.put(manager, insets);
            EXTRAS.put(list, insets);
            EXTRAS.put(wrapper, insets);
        }
        if (insets[0] == above && insets[1] == padBelow && insets[2] == extendBelow
                && marginAbove == above && marginBelow == extendBelow) return;
        insets[0] = above;
        insets[1] = padBelow;
        insets[2] = extendBelow;
        marginAbove = above;
        marginBelow = extendBelow;
        margins.topMargin = topMargin - above;
        margins.bottomMargin = bottomMargin - extendBelow;
        wrapper.requestLayout();
        list.requestLayout();
    }
}
