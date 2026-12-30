package io.github.liuran001.mmliquidglass;

import android.os.SystemClock;
import android.view.Choreographer;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import java.lang.ref.WeakReference;

/**
 * Finger-following glass slider for WeChat's four-tab bar.
 *
 * <p>Any touch inside the pill starts the gesture at that exact x coordinate.
 * While the finger moves the slider centre stays under it (clamped only at the
 * pill edges); the tab containing more than half of the slider turns green.
 * Releasing snaps to that tab and clicks it through WeChat's own listener.
 */
final class DropletDragController implements LiquidGlassHostLayout.DragHandler {
    private static final float BAR_GROWTH_DP = 10.0f;
    private static final float PRESSED_SCALE_X = 1.38f;
    private static final float PRESSED_SCALE_Y = 1.48f;
    private static final float SETTLE_FRACTION = 0.08f;
    private static final float STRETCH_LIMIT = 0.14f;
    private static final float PILL_FOLLOW_MAX_X_DP = 2.2f;
    private static final float PILL_FOLLOW_MAX_Y_DP = 1.2f;

    private final float mDensity;
    private final int mTouchSlop;
    private float mDownX;
    private float mDownY;
    private boolean mDragging;
    private final WeakReference<View> mDropletRef;
    private boolean mFrameScheduled;
    private float mGestureStartValue;
    private long mLastFrameNs;
    private long mLastSampleMs;
    private float mLastSampleValue;
    private float mLastX;
    private float mLastY;
    private float mDragPullX;
    private boolean mReleasePending;
    private int mSelectionAtDown;
    private WeakReference<ViewGroup> mTabRowRef;
    private WeakReference<View> mPillRef = new WeakReference<>(null);
    private WeakReference<LiquidGlassHostLayout> mHostRef = new WeakReference<>(null);
    private WeakReference<ViewGroup> mPagerRef = new WeakReference<>(null);
    private static java.lang.reflect.Method sSmoothScrollMethod;
    private static Class<?> sSmoothScrollClass;
    private int mPointerId = -1;
    private int mSelectedIndex = -1;
    private int mDestinationIndex = -1;
    // Critically damped press + scale springs in lockstep so the droplet contracts
    // seamlessly into the resting grey pill with zero bounce, jump, or frame hitch.
    private final Spring mValue = new Spring(0.88f, 230.0f, 0.001f, 0.0f);
    private final Spring mVelocity = new Spring(0.85f, 200.0f, 0.010000001f, 0.0f);
    private final Spring mPress = new Spring(1.0f, 460.0f, 0.004f, 0.0f);
    private final Spring mScaleX = new Spring(1.0f, 420.0f, 0.001f, 1.0f);
    private final Spring mScaleY = new Spring(1.0f, 420.0f, 0.001f, 1.0f);
    private final Spring mPillOffsetX = new Spring(0.85f, 320.0f, 0.05f, 0.0f);
    private final Spring mPillOffsetY = new Spring(0.85f, 320.0f, 0.05f, 0.0f);

    private static float clamp(float f, float f2, float f3) {
        return BarDragMath.clamp(f, f2, f3);
    }

    void setPill(View view) {
        mPillRef = new WeakReference<>(view);
    }

    void setHost(LiquidGlassHostLayout host) {
        mHostRef = new WeakReference<>(host);
    }

    void setPager(ViewGroup pager) {
        mPagerRef = new WeakReference<>(pager);
    }

    private boolean smoothScrollPagerTo(int target) {
        ViewGroup pager = mPagerRef.get();
        if (pager == null) return false;
        try {
            Class<?> cls = pager.getClass();
            if (sSmoothScrollClass != cls) {
                sSmoothScrollClass = cls;
                sSmoothScrollMethod = cls.getMethod("setCurrentItem", int.class, boolean.class);
            }
            if (sSmoothScrollMethod != null) {
                sSmoothScrollMethod.invoke(pager, target, true);
                return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    void refreshLayout() {
        apply();
    }

    DropletDragController(View view, ViewGroup viewGroup) {
        mDropletRef = new WeakReference<>(view);
        mTabRowRef = new WeakReference<>(viewGroup);
        mDensity = view.getResources().getDisplayMetrics().density;
        mTouchSlop = android.view.ViewConfiguration.get(view.getContext()).getScaledTouchSlop();
    }

    void setTabRow(ViewGroup viewGroup) {
        mTabRowRef = new WeakReference<>(viewGroup);
        mSelectedIndex = -1;
        resetGesture();
    }

    @Override
    public void resetGesture() {
        mPointerId = -1;
        mDragging = false;
        mReleasePending = false;
        mLastSampleMs = 0L;
        mLastFrameNs = 0L;
        float last = tabCount(mTabRowRef.get()) - 1.0f;
        int i = mSelectedIndex;
        mDestinationIndex = i;
        mValue.snapTo(clamp(i >= 0 ? i : mValue.value(), 0.0f, last));
        mVelocity.snapTo(0.0f);
        mPress.snapTo(0.0f);
        mScaleX.snapTo(1.0f);
        mScaleY.snapTo(1.0f);
        mDragPullX = 0.0f;
        mPillOffsetX.snapTo(0.0f);
        mPillOffsetY.snapTo(0.0f);
        apply();
    }

    void animateToIndex(int index, boolean immediate) {
        mSelectedIndex = Math.round(clamp(index, 0.0f, tabCount(mTabRowRef.get()) - 1.0f));
        if (hasIndicatorGesture()) return;
        mDestinationIndex = mSelectedIndex;
        if (immediate || Math.abs(mValue.target() - mSelectedIndex) >= 0.01f) {
            if (immediate) {
                mReleasePending = false;
                mValue.snapTo(mSelectedIndex);
                mVelocity.snapTo(0.0f);
                mPress.snapTo(0.0f);
                mScaleX.snapTo(1.0f);
                mScaleY.snapTo(1.0f);
                mDragPullX = 0.0f;
                mPillOffsetX.snapTo(0.0f);
                mPillOffsetY.snapTo(0.0f);
                apply();
                return;
            }
            mValue.animateTo(mSelectedIndex);
            schedule();
        }
    }

    @Override
    public boolean hasIndicatorGesture() {
        return mPointerId != -1;
    }

    @Override
    public boolean onIntercept(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            mDragging = false;
            mPointerId = -1;
            mReleasePending = false;
            if (!overPill(event)) return false;
            mPointerId = event.getPointerId(0);
            mDownX = event.getX();
            mDownY = event.getY();
            mLastX = mDownX;
            mLastY = mDownY;
            mDragPullX = 0.0f;
            mGestureStartValue = mValue.target();
            mSelectionAtDown = mSelectedIndex >= 0 ? mSelectedIndex : TabBarBridge.selectedIndex(mTabRowRef.get());
            mDestinationIndex = mSelectionAtDown;
            mLastSampleMs = 0L;
            animateToTouch(mDownX, false);
            press(true);
            return true;
        }
        return hasIndicatorGesture();
    }

    @Override
    public boolean onTouch(MotionEvent event) {
        if (!hasIndicatorGesture()) return false;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                return true;
            case MotionEvent.ACTION_MOVE: {
                int index = event.findPointerIndex(mPointerId);
                if (index >= 0) {
                    float x = event.getX(index);
                    float y = event.getY(index);
                    float stepX = x - mLastX;
                    mLastX = x;
                    mLastY = y;
                    if (!mDragging && Math.abs(x - mDownX) > mTouchSlop) {
                        mDragging = true;
                    }
                    updatePillFollow(x, y, stepX);
                    animateToTouch(x, mDragging);
                }
                return true;
            }
            case MotionEvent.ACTION_POINTER_UP:
                switchPointer(event);
                return true;
            case MotionEvent.ACTION_UP:
                finishGesture(false);
                return true;
            case MotionEvent.ACTION_CANCEL:
                finishGesture(true);
                return true;
            default:
                return true;
        }
    }

    private void switchPointer(MotionEvent event) {
        int actionIndex = event.getActionIndex();
        if (event.getPointerId(actionIndex) != mPointerId) return;
        int next = actionIndex == 0 ? 1 : 0;
        if (next >= event.getPointerCount()) {
            finishGesture(true);
            return;
        }
        float x = event.getX(next);
        float y = event.getY(next);
        mLastX = x;
        mLastY = y;
        mPointerId = event.getPointerId(next);
        animateToTouch(x, mDragging);
    }

    private void updatePillFollow(float x, float y, float stepX) {
        LiquidGlassHostLayout host = mHostRef.get();
        if (host == null) return;
        float pillLeft = host.getPaddingLeft();
        float pillRight = host.getWidth() - host.getPaddingRight();
        float barSpan = Math.max(1.0f, pillRight - pillLeft);
        float maxX = PILL_FOLLOW_MAX_X_DP * mDensity;
        float maxY = PILL_FOLLOW_MAX_Y_DP * mDensity;
        // 1:1 linear full-bar horizontal follow so travel spans the entire bar width
        // without saturating halfway; gentle rubber-band only past the far edges.
        float dx = x - mDownX;
        float frac = dx / barSpan;
        float targetX;
        if (Math.abs(frac) <= 1.0f) {
            targetX = frac * maxX;
        } else {
            float extra = Math.abs(frac) - 1.0f;
            targetX = Math.signum(frac) * (maxX + maxX * 0.30f * (float) Math.tanh(extra * 1.5f));
        }
        float dy = y - mDownY;
        float targetY = maxY * (float) Math.tanh(dy / (80.0f * mDensity));
        // Track directly while finger is down for instant responsiveness; spring back on release.
        mPillOffsetX.snapTo(targetX);
        mPillOffsetY.snapTo(targetY);
    }

    /**
     * Moves the slider toward the finger. On initial touch (especially on a
     * non-current tab) it springs smoothly to the finger instead of teleporting;
     * once dragging and caught up it tracks 1:1.
     */
    private void animateToTouch(float x, boolean dragging) {
        View indicator = mDropletRef.get();
        ViewGroup row = mTabRowRef.get();
        LiquidGlassHostLayout host = mHostRef.get();
        if (indicator == null || row == null || host == null) return;
        int count = tabCount(row);
        float value = BarDragMath.valueForTouch(x, host.getWidth(), host.getPaddingLeft(),
                host.getPaddingRight(), host.indicatorInset(), indicatorWidth(indicator), count);
        if (dragging && Math.abs(mValue.value() - value) < 0.08f) {
            mValue.snapTo(value);
        } else {
            mValue.animateTo(value);
        }
        mVelocity.animateTo(0f);
        schedule();
        apply();
    }

    private void finishGesture(boolean cancel) {
        View indicator = mDropletRef.get();
        ViewGroup row = mTabRowRef.get();
        LiquidGlassHostLayout host = mHostRef.get();
        int count = tabCount(row);
        int current = mSelectedIndex >= 0 ? mSelectedIndex : mSelectionAtDown;
        if (current < 0) current = TabBarBridge.selectedIndex(row);
        if (current < 0) current = Math.round(clamp(mGestureStartValue, 0f, count - 1f));
        current = (int) clamp(current, 0, count - 1);
        boolean wasTap = !mDragging;
        int target = current;
        if (!cancel && indicator != null && row != null && host != null) {
            float refValue = wasTap
                    ? BarDragMath.valueForTouch(mDownX, host.getWidth(), host.getPaddingLeft(),
                            host.getPaddingRight(), host.indicatorInset(), indicatorWidth(indicator), count)
                    : mValue.value();
            target = BarDragMath.majorityIndex(
                    BarDragMath.centerForValue(refValue, host.getWidth(), host.getPaddingLeft(),
                            host.getPaddingRight(), host.indicatorInset(), indicatorWidth(indicator), count),
                    indicatorWidth(indicator), host.getWidth(), host.getPaddingLeft(),
                    host.getPaddingRight(), host.indicatorInset(), count, current);
        }
        mPointerId = -1;
        mDragging = false;
        mDragPullX = 0.0f;
        mPillOffsetX.animateTo(0.0f);
        mPillOffsetY.animateTo(0.0f);
        mDestinationIndex = target;
        mValue.animateTo(target);
        mVelocity.animateTo(0.0f);
        if (!cancel && wasTap) {
            // Single tap: smooth symmetric glass cushion into the tapped tab.
            mPress.animateTo(1.0f);
            mScaleX.animateTo(1.18f);
            mScaleY.animateTo(1.28f);
        }
        release();
        if (!cancel && target != current) {
            if (!smoothScrollPagerTo(target)) {
                View tab = row == null ? null : TabBarBridge.tabAt(row, target);
                if (tab == null || !tab.performClick()) {
                    mDestinationIndex = current;
                    mValue.animateTo(current);
                }
            }
        }
    }

    private void press(boolean startCompact) {
        mReleasePending = false;
        mLastSampleMs = 0L;
        mPress.animateTo(1.0f);
        mScaleX.animateTo(PRESSED_SCALE_X);
        mScaleY.animateTo(PRESSED_SCALE_Y);
        schedule();
    }

    private void release() {
        mReleasePending = true;
        schedule();
    }

    private void maybeFinishRelease() {
        if (!mReleasePending || mDragging || mPointerId != -1) return;
        if (Math.abs(mValue.value() - mValue.target()) > Math.max((tabCount(mTabRowRef.get()) - 1.0f) * SETTLE_FRACTION, 0.001f)) {
            return;
        }
        mReleasePending = false;
        mPress.animateTo(0.0f);
        mScaleX.animateTo(1.0f);
        mScaleY.animateTo(1.0f);
    }

    private void schedule() {
        if (mFrameScheduled) return;
        mFrameScheduled = true;
        mLastFrameNs = 0L;
        Choreographer.getInstance().postFrameCallback(new DropletDragController$$ExternalSyntheticLambda0(this));
    }

    /* synthetic */ void onFrame(long frameTimeNanos) {
        mFrameScheduled = false;
        long last = mLastFrameNs;
        float dt = last == 0L ? 0.016666668f : (frameTimeNanos - last) / 1.0E9f;
        mLastFrameNs = frameTimeNanos;
        boolean valueActive = mValue.update(dt);
        sampleVelocity();
        boolean active = valueActive | mVelocity.update(dt) | mPress.update(dt)
                | mScaleX.update(dt) | mScaleY.update(dt)
                | mPillOffsetX.update(dt) | mPillOffsetY.update(dt);
        apply();
        maybeFinishRelease();
        if (active || mPress.isRunning() || mScaleX.isRunning() || mScaleY.isRunning()
                || mValue.isRunning() || mVelocity.isRunning()
                || mPillOffsetX.isRunning() || mPillOffsetY.isRunning()
                || mReleasePending || mPointerId != -1) {
            mFrameScheduled = true;
            Choreographer.getInstance().postFrameCallback(new DropletDragController$$ExternalSyntheticLambda0(this));
        }
    }

    private void sampleVelocity() {
        long now = SystemClock.uptimeMillis();
        if (mLastSampleMs == 0L) {
            mLastSampleMs = now;
            mLastSampleValue = mValue.value();
            return;
        }
        float elapsed = now - mLastSampleMs;
        if (elapsed < 8.0f) return;
        mVelocity.animateTo(((mValue.value() - mLastSampleValue) * 1000.0f / elapsed)
                / Math.max(1.0f, tabCount(mTabRowRef.get()) - 1.0f));
        mLastSampleMs = now;
        mLastSampleValue = mValue.value();
    }

    private boolean overPill(MotionEvent event) {
        LiquidGlassHostLayout host = mHostRef.get();
        if (host == null) return false;
        float left = host.getPaddingLeft(), top = host.getPaddingTop();
        float right = host.getWidth() - host.getPaddingRight();
        float bottom = host.getHeight() - host.getPaddingBottom();
        return right > left && bottom > top
                && event.getX() >= left && event.getX() <= right
                && event.getY() >= top && event.getY() <= bottom;
    }

    private float indicatorWidth(View indicator) {
        ViewGroup.LayoutParams params = indicator.getLayoutParams();
        return params != null && params.width > 0 ? params.width : indicator.getWidth();
    }

    private void apply() {
        View indicator = mDropletRef.get();
        ViewGroup tabRow = mTabRowRef.get();
        LiquidGlassHostLayout host = mHostRef.get();
        View pill = mPillRef.get();
        float press = clamp(mPress.value(), 0f, 1f);
        float width = host != null ? host.getWidth() - host.getPaddingLeft() - host.getPaddingRight()
                : pill != null ? pill.getWidth() : 0f;
        float scale = width > 0f ? 1f + BAR_GROWTH_DP * mDensity * press / width : 1f;
        float offsetX = mPillOffsetX.value();
        float offsetY = mPillOffsetY.value();
        if (host != null) host.setPillTransform(scale, offsetX, offsetY);
        if (pill != null) {
            pill.setScaleX(scale);
            pill.setScaleY(scale);
            pill.setTranslationX(offsetX);
            pill.setTranslationY(offsetY);
        }
        if (indicator == null || tabRow == null || host == null || TabBarBridge.tabCount(tabRow) == 0) {
            if (host != null) host.setSlider(-1);
            return;
        }
        int count = TabBarBridge.tabCount(tabRow);
        float indicatorW = indicatorWidth(indicator);
        if (indicatorW <= 0f) return;
        float value = clamp(mValue.value(), 0f, Math.max(0, count - 1));
        float center = BarDragMath.centerForValue(value, host.getWidth(), host.getPaddingLeft(),
                host.getPaddingRight(), host.indicatorInset(), indicatorW, count);
        int fallback = mDestinationIndex >= 0 ? mDestinationIndex : mSelectedIndex;
        if (fallback < 0) fallback = TabBarBridge.selectedIndex(tabRow);
        fallback = (int) clamp(fallback, 0, count - 1);
        int highlight = BarDragMath.majorityIndex(center, indicatorW, host.getWidth(),
                host.getPaddingLeft(), host.getPaddingRight(), host.indicatorInset(), count, fallback);
        host.setSlider(highlight);
        indicator.setTranslationX(center - indicatorW * 0.5f - host.getPaddingLeft() + offsetX);
        indicator.setTranslationY(host.indicatorInset() + offsetY);
        // Symmetric speed-based stretch (only while glass droplet is active; never warps resting grey pill)
        float speed = Math.abs(mVelocity.value()) / 10f;
        float stretchX = clamp(0.45f * speed, 0f, STRETCH_LIMIT) * press;
        float stretchY = clamp(0.18f * speed, 0f, 0.08f) * press;
        indicator.setScaleX(mScaleX.value() * (1f + stretchX));
        indicator.setScaleY(mScaleY.value() * (1f - stretchY));
        host.invalidate();
        if (indicator instanceof DropletPanel) {
            DropletPanel panel = (DropletPanel) indicator;
            float prev = panel.progress();
            panel.setProgress(press);
            if (prev == press) {
                panel.refresh();
            }
        }
        if (pill instanceof LiquidGlassPanel) {
            float centerInPill = center - host.getPaddingLeft();
            float pillCenter = pill.getWidth() * 0.5f;
            ((LiquidGlassPanel) pill).setInteraction(press, pillCenter + (centerInPill - pillCenter) / scale);
        }
    }

    static int nearestTab(float value, int count) {
        if (count > 0) return Math.round(clamp(value, 0.0f, count - 1.0f));
        return -1;
    }

    static float tabProximity(float value, int index) {
        return Math.max(0.0f, 1.0f - Math.abs(value - index));
    }

    private static int tabCount(ViewGroup viewGroup) {
        return Math.max(1, TabBarBridge.tabCount(viewGroup));
    }
}
