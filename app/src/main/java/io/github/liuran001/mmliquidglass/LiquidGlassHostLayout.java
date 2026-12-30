package io.github.liuran001.mmliquidglass;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LightingColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.RenderNode;
import android.graphics.Shader;
import android.os.Build;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.TextView;
import java.util.HashMap;
import java.util.Map;

/* JADX INFO: loaded from: classes.dex */
final class LiquidGlassHostLayout extends FrameLayout {
    private static final int BLUR_RADIUS_LEGACY = 3;
    static final Object GLASS_TAG = new Object();
    private static final float SAMPLE_SCALE_LEGACY = 0.4f;
    private static final float SATURATION_BOOST = 1.08f;
    private final Paint mAccentPaint;
    private boolean mAncestorsBlocked;
    private final Paint mBackdropPaint;
    private final Path mBadgeExclusions;
    private ViewGroup mBar;
    private final Paint mBorderPaint;
    private final RectF mBounds;
    private int mCapturedDx;
    private int mCapturedDy;
    private int mCapturedH;
    private boolean mCapturedLastFrame;
    private int mCapturedW;
    private boolean mCapturing;
    private float mCornerRadius;
    private boolean mDarkMode;
    private final float mDensity;
    private DragHandler mDragHandler;
    private float mGestureDownX;
    private float mGestureDownY;
    private final Paint mGlossPaint;
    private DropletPanel mIndicator;
    private float mPillOffsetX;
    private float mPillOffsetY;
    private float mPillShadowScale;
    private ViewTreeObserver.OnPreDrawListener mPreDrawListener;
    private Bitmap mRegionBuf;
    private final int[] mRootLoc;
    private final float[] mRowOrigin;
    private final ViewGroup mSampleRoot;
    private final Paint mSelectionPaint;
    private final int[] mSelfLoc;
    private int mShadowAlpha;
    private final Path mShadowClip;
    private int mShadowClipH;
    private int mShadowClipW;
    private boolean mShadowHidden;
    private float mShadowOffsetY;
    private int mShadowPad;
    private final Paint mShadowPaint;
    private final Paint mContactShadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF mTabBounds;
    private final Path mSliderClip = new Path();
    private final RectF mSliderBounds = new RectF();
    private android.graphics.RenderNode mSliderLensNode;
    private android.graphics.RuntimeShader mSliderLensShader;
    private final Paint mLabelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mIconPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF mIconDst = new RectF();
    private final java.util.WeakHashMap<View, Bitmap[]> mIconBitmaps = new java.util.WeakHashMap<>();
    private RenderNode mTabLayer;
    private int mSliderActive = -1;
    private final ClockThrottle mThemeProbe;
    private boolean mThemeProbed;
    private final Paint mTintPaint;
    private final int mTouchSlop;
    private GlassTuner mTuner;

    interface DragHandler {
        boolean hasIndicatorGesture();

        boolean onIntercept(MotionEvent motionEvent);

        boolean onTouch(MotionEvent motionEvent);

        void resetGesture();
    }

    interface GlassTuner {
        void onSize(int i, int i2, float f);

        void onTheme(boolean z);
    }

    int indicatorInset() {
        return Math.round(this.mDensity * 4.0f);
    }

    float pillScale() {
        return this.mPillShadowScale;
    }

    float pillOffsetX() {
        return this.mPillOffsetX;
    }

    float pillOffsetY() {
        return this.mPillOffsetY;
    }

    void setPillTransform(float f, float f2) {
        setPillTransform(f, f2, 0.0f);
    }

    void setPillTransform(float f, float f2, float f3) {
        if (this.mPillOffsetX == f2 && this.mPillOffsetY == f3 && this.mPillShadowScale == f) {
            return;
        }
        ViewGroup viewGroup = this.mBar;
        viewGroup.setTranslationX(viewGroup.getTranslationX() + (f2 - this.mPillOffsetX));
        viewGroup.setTranslationY(viewGroup.getTranslationY() + (f3 - this.mPillOffsetY));
        this.mPillOffsetX = f2;
        this.mPillOffsetY = f3;
        this.mPillShadowScale = f;
        invalidate();
    }

    /** Marks the tab currently covered by the glass slider for the green state. */
    void setSlider(int activeIndex) {
        if (mSliderActive == activeIndex) return;
        mSliderActive = activeIndex;
        invalidate();
    }

    void setIndicator(DropletPanel dropletPanel) {
        this.mIndicator = dropletPanel;
        setChildrenDrawingOrderEnabled(true);
    }

    @Override // android.view.ViewGroup
    protected int getChildDrawingOrder(int i, int i2) {
        if (this.mIndicator != null) {
            int iIndexOfChild = indexOfChild(this.mBar);
            int iIndexOfChild2 = indexOfChild(this.mIndicator);
            if (iIndexOfChild >= 0 && iIndexOfChild2 > iIndexOfChild) {
                if (i2 == iIndexOfChild) {
                    return iIndexOfChild2;
                }
                if (i2 == iIndexOfChild2) {
                    return iIndexOfChild;
                }
            }
        }
        return i2;
    }

    void setShadowOffsetY(float f, float f2) {
        boolean z = f == Float.MAX_VALUE;
        int iRound = Math.round(Math.max(0.0f, Math.min(1.0f, f2)) * 255.0f);
        if (this.mShadowHidden == z && this.mShadowOffsetY == f && this.mShadowAlpha == iRound) {
            return;
        }
        this.mShadowHidden = z;
        if (z) {
            f = 0.0f;
        }
        this.mShadowOffsetY = f;
        this.mShadowAlpha = iRound;
        invalidate();
    }

    void setupShadow(float f) {
        int iRound = Math.round(14.0f * f);
        this.mShadowPad = iRound;
        setPadding(iRound, iRound, iRound, iRound);
        this.mShadowPaint.setColor(-16777216);
        this.mShadowPaint.setShadowLayer(10.0f * f, 0.0f, f * 2.0f, mDarkMode ? 0x33000000 : 0x1a000000);
        // Silky-smooth contact shadow hidden right behind the glass bar (eliminates shader-edge aliasing)
        this.mContactShadowPaint.setStyle(Paint.Style.FILL);
        this.mContactShadowPaint.setColor(mDarkMode ? 0x30000000 : 0x22000000);
        this.mContactShadowPaint.setMaskFilter(new android.graphics.BlurMaskFilter(2.2f * f, android.graphics.BlurMaskFilter.Blur.OUTER));
        invalidate();
    }

    int shadowPad() {
        return this.mShadowPad;
    }

    private void drawPillShadow(Canvas canvas) {
        int i = this.mShadowPad;
        if (i <= 0 || this.mShadowHidden || this.mShadowAlpha == 0) {
            return;
        }
        float f = i;
        float f2 = i;
        float width = getWidth() - this.mShadowPad;
        float height = getHeight() - this.mShadowPad;
        if (width <= f || height <= f2) {
            return;
        }
        float f3 = (height - f2) * 0.5f;
        int iSave = canvas.save();
        canvas.translate(this.mPillOffsetX, this.mShadowOffsetY + this.mPillOffsetY);
        float f4 = this.mPillShadowScale;
        canvas.scale(f4, f4, (f + width) * 0.5f, (f2 + height) * 0.5f);
        if (this.mShadowClipW != getWidth() || this.mShadowClipH != getHeight()) {
            this.mShadowClip.reset();
            this.mShadowClip.addRoundRect(f, f2, width, height, f3, f3, Path.Direction.CW);
            this.mShadowClipW = getWidth();
            this.mShadowClipH = getHeight();
        }
        canvas.clipOutPath(this.mShadowClip);
        int alpha = this.mShadowPaint.getAlpha();
        this.mShadowPaint.setAlpha(this.mShadowAlpha);
        canvas.drawRoundRect(f, f2, width, height, f3, f3, this.mShadowPaint);
        this.mShadowPaint.setAlpha(alpha);
        int contactAlpha = this.mContactShadowPaint.getAlpha();
        this.mContactShadowPaint.setAlpha(Math.round(contactAlpha * (this.mShadowAlpha / 255.0f)));
        canvas.drawRoundRect(f, f2, width, height, f3, f3, this.mContactShadowPaint);
        this.mContactShadowPaint.setAlpha(contactAlpha);
        canvas.restoreToCount(iSave);
    }

    void setDragHandler(DragHandler dragHandler) {
        this.mDragHandler = dragHandler;
    }

    @Override // android.view.ViewGroup, android.view.ViewParent
    public void requestDisallowInterceptTouchEvent(boolean z) {
        DragHandler dragHandler;
        if (z && (dragHandler = this.mDragHandler) != null && dragHandler.hasIndicatorGesture()) {
            return;
        }
        super.requestDisallowInterceptTouchEvent(z);
    }

    private void protectGestureFromAncestors(MotionEvent motionEvent) {
        int actionMasked = motionEvent.getActionMasked();
        ViewParent parent = getParent();
        if (parent == null) {
            return;
        }
        if (actionMasked == 0) {
            this.mGestureDownX = motionEvent.getX();
            this.mGestureDownY = motionEvent.getY();
            this.mAncestorsBlocked = true;
            parent.requestDisallowInterceptTouchEvent(true);
            return;
        }
        if (actionMasked == 2 && this.mAncestorsBlocked) {
            float x = motionEvent.getX() - this.mGestureDownX;
            float y = motionEvent.getY() - this.mGestureDownY;
            if (Math.abs(y) <= Math.max(this.mTouchSlop, 50.0f) || Math.abs(y) <= Math.abs(x)) {
                return;
            }
            this.mAncestorsBlocked = false;
            parent.requestDisallowInterceptTouchEvent(false);
            return;
        }
        if ((actionMasked == 1 || actionMasked == 3) && this.mAncestorsBlocked) {
            this.mAncestorsBlocked = false;
            parent.requestDisallowInterceptTouchEvent(false);
        }
    }

    @Override // android.view.ViewGroup
    public boolean onInterceptTouchEvent(MotionEvent motionEvent) {
        protectGestureFromAncestors(motionEvent);
        try {
            DragHandler dragHandler = this.mDragHandler;
            if (dragHandler != null && dragHandler.onIntercept(motionEvent)) {
                return true;
            }
        } catch (Throwable th) {
            LiquidGlassModule.logErr("drag intercept failed", th);
        }
        return super.onInterceptTouchEvent(motionEvent);
    }

    @Override // android.view.View
    public boolean onTouchEvent(MotionEvent motionEvent) {
        protectGestureFromAncestors(motionEvent);
        try {
            DragHandler dragHandler = this.mDragHandler;
            if (dragHandler != null && dragHandler.onTouch(motionEvent)) {
                return true;
            }
        } catch (Throwable th) {
            LiquidGlassModule.logErr("drag touch failed", th);
        }
        return super.onTouchEvent(motionEvent);
    }

    LiquidGlassHostLayout(Context context, ViewGroup viewGroup, ViewGroup viewGroup2) {
        super(context);
        this.mThemeProbe = new ClockThrottle(300L, new LiquidGlassHostLayout$$ExternalSyntheticLambda0(this));
        this.mShadowPaint = new Paint(1);
        this.mShadowClip = new Path();
        this.mShadowAlpha = 255;
        this.mPillShadowScale = 1.0f;
        this.mSliderActive = -1;
        this.mTabBounds = new RectF();
        this.mAccentPaint = new Paint();
        this.mRowOrigin = new float[2];
        this.mSelectionPaint = new Paint();
        this.mBadgeExclusions = new Path();
        this.mBackdropPaint = new Paint(1);
        this.mTintPaint = new Paint(1);
        this.mGlossPaint = new Paint(1);
        this.mBorderPaint = new Paint(1);
        this.mBounds = new RectF();
        this.mRootLoc = new int[2];
        this.mSelfLoc = new int[2];
        this.mShadowClipW = -1;
        this.mShadowClipH = -1;
        this.mSampleRoot = viewGroup;
        this.mBar = viewGroup2;
        this.mTouchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        this.mDensity = context.getResources().getDisplayMetrics().density;
        this.mDarkMode = isSystemNight(context);
        setTag(GLASS_TAG);
        setWillNotDraw(false);
        setupPaints();
        LiquidGlassModule.log(4, "host created: sdk=" + Build.VERSION.SDK_INT + " dark=" + this.mDarkMode + " source=uiMode");
    }

    void setGlassTuner(GlassTuner glassTuner) {
        this.mTuner = glassTuner;
        if (glassTuner != null) {
            glassTuner.onTheme(this.mDarkMode);
        }
    }

    private static boolean isSystemNight(Context context) {
        return (context.getResources().getConfiguration().uiMode & 48) == 32;
    }

    private void setupPaints() {
        if (this.mDarkMode) {
            this.mTintPaint.setColor(855638016);
            this.mBorderPaint.setColor(536870911);
            this.mBackdropPaint.setColor(1073741824);
        } else {
            this.mTintPaint.setColor(1308622847);
            this.mBorderPaint.setColor(788529151);
            this.mBackdropPaint.setColor(-1929379841);
        }
        this.mBorderPaint.setStyle(Paint.Style.STROKE);
        this.mBorderPaint.setStrokeWidth(Math.max(this.mDensity * 0.8f, 0.75f));
        if (getWidth() <= 0 || getHeight() <= 0) {
            return;
        }
        this.mGlossPaint.setShader(new LinearGradient(0.0f, 0.0f, 0.0f, getHeight() * 0.45f, this.mDarkMode ? 352321535 : 822083583, 16777215, Shader.TileMode.CLAMP));
    }

    void attach() {
        detach();
        this.mPreDrawListener = new LiquidGlassHostLayout$$ExternalSyntheticLambda1(this);
        this.mSampleRoot.getViewTreeObserver().addOnPreDrawListener(this.mPreDrawListener);
        invalidate();
        playRevealAnimation();
    }

    /* JADX INFO: renamed from: lambda$attach$0$io-github-liuran001-mmliquidglass-LiquidGlassHostLayout, reason: not valid java name */
    /* synthetic */ boolean m14xf8b285a9() {
        if (this.mCapturing || !isAttachedToWindow() || getVisibility() != View.VISIBLE || getWidth() <= 0 || getHeight() <= 0) {
            return true;
        }
        capture();
        return true;
    }

    void detach() {
        if (this.mPreDrawListener != null) {
            this.mSampleRoot.getViewTreeObserver().removeOnPreDrawListener(this.mPreDrawListener);
            this.mPreDrawListener = null;
        }
        this.mThemeProbe.cancel();
    }

    @Override // android.view.ViewGroup, android.view.View
    protected void onDetachedFromWindow() {
        DragHandler dragHandler = this.mDragHandler;
        if (dragHandler != null) {
            dragHandler.resetGesture();
        }
        detach();
        super.onDetachedFromWindow();
    }

    @Override // android.view.View
    protected void onSizeChanged(int i, int i2, int i3, int i4) {
        super.onSizeChanged(i, i2, i3, i4);
        float f = i2;
        this.mBounds.set(0.0f, 0.0f, i, f);
        float fMin = Math.min(0.46f * f, this.mDensity * 30.0f);
        this.mCornerRadius = fMin;
        GlassTuner glassTuner = this.mTuner;
        if (glassTuner != null) {
            int i5 = this.mShadowPad;
            glassTuner.onSize(i - (i5 * 2), i2 - (i5 * 2), fMin);
        } else {
            this.mGlossPaint.setShader(new LinearGradient(0.0f, 0.0f, 0.0f, f * 0.45f, this.mDarkMode ? 536870911 : 1090519039, 16777215, Shader.TileMode.CLAMP));
        }
    }

    private void capture() {
        boolean z = true;
        try {
            this.mCapturing = true;
            this.mThemeProbe.request();
            if (this.mTuner != null) {
                this.mCapturing = false;
                return;
            }
            int width = getWidth();
            int height = getHeight();
            if (width > 0 && height > 0 && this.mSampleRoot.getWidth() > 0) {
                if (!this.mSampleRoot.isShown()) {
                    this.mCapturedLastFrame = false;
                    this.mCapturing = false;
                    return;
                }
                this.mSampleRoot.getLocationOnScreen(this.mRootLoc);
                getLocationOnScreen(this.mSelfLoc);
                int[] iArr = this.mSelfLoc;
                int i = iArr[0];
                int[] iArr2 = this.mRootLoc;
                int i2 = i - iArr2[0];
                int i3 = iArr[1] - iArr2[1];
                if (this.mRegionBuf != null && this.mCapturedLastFrame && !this.mSampleRoot.isDirty() && i2 == this.mCapturedDx && i3 == this.mCapturedDy && width == this.mCapturedW && height == this.mCapturedH) {
                    z = false;
                }
                this.mCapturedLastFrame = z;
                if (!z) {
                    this.mCapturing = false;
                    return;
                }
                this.mCapturedDx = i2;
                this.mCapturedDy = i3;
                this.mCapturedW = width;
                this.mCapturedH = height;
                ensureRegionBuffer(width, height);
                Canvas canvas = new Canvas(this.mRegionBuf);
                canvas.save();
                canvas.clipRect(0.0f, 0.0f, width, height);
                canvas.scale(SAMPLE_SCALE_LEGACY, SAMPLE_SCALE_LEGACY);
                canvas.translate(-i2, -i3);
                int visibility = getVisibility();
                setVisibility(View.INVISIBLE);
                try {
                    this.mSampleRoot.draw(canvas);
                    setVisibility(visibility);
                    canvas.restore();
                    applySaturationBoost(this.mRegionBuf);
                    StackBlur.blur(this.mRegionBuf, 3);
                    invalidate();
                } catch (Throwable th) {
                    setVisibility(visibility);
                    canvas.restore();
                    throw th;
                }
            }
            this.mCapturing = false;
        } catch (Throwable th2) {
            try {
                LiquidGlassModule.logErr("capture failed", th2);
            } finally {
                this.mCapturing = false;
            }
        }
    }

    private void ensureRegionBuffer(int i, int i2) {
        int iMax = Math.max(Math.round(i * SAMPLE_SCALE_LEGACY), 1);
        int iMax2 = Math.max(Math.round(i2 * SAMPLE_SCALE_LEGACY), 1);
        Bitmap bitmap = this.mRegionBuf;
        if (bitmap == null || bitmap.isRecycled() || this.mRegionBuf.getWidth() != iMax || this.mRegionBuf.getHeight() != iMax2) {
            Bitmap bitmap2 = this.mRegionBuf;
            this.mRegionBuf = Bitmap.createBitmap(iMax, iMax2, Bitmap.Config.ARGB_8888);
            if (bitmap2 == null || bitmap2.isRecycled()) {
                return;
            }
            bitmap2.recycle();
            return;
        }
        this.mRegionBuf.eraseColor(0);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void probeTheme() {
        boolean zResolveDark = isSystemNight(getContext());
        if (!this.mThemeProbed) {
            this.mThemeProbed = true;
            LiquidGlassModule.log(4, "theme probe first sample: dark=" + zResolveDark + " current=" + this.mDarkMode);
        }
        if (zResolveDark != this.mDarkMode) {
            this.mDarkMode = zResolveDark;
            GlassTuner glassTuner = this.mTuner;
            if (glassTuner != null) {
                glassTuner.onTheme(zResolveDark);
            }
            setupPaints();
            setupShadow(mDensity);
            invalidate();
            LiquidGlassModule.log(4, "theme switched: dark=" + this.mDarkMode);
        }
    }

    private void applySaturationBoost(Bitmap bitmap) {
        ColorMatrix colorMatrix = new ColorMatrix();
        colorMatrix.setSaturation(SATURATION_BOOST);
        Paint paint = new Paint();
        paint.setColorFilter(new ColorMatrixColorFilter(colorMatrix));
        new Canvas(bitmap).drawBitmap(bitmap, 0.0f, 0.0f, paint);
    }

    @Override // android.view.ViewGroup
    protected boolean drawChild(Canvas canvas, View view, long j) {
        boolean zDrawChild;
        if (view != this.mBar || mSliderActive < 0) {
            return super.drawChild(canvas, view, j);
        }
        ViewGroup viewGroupFindTabRow = TabBarBridge.findTabRow(this.mBar);
        this.mBadgeExclusions.rewind();
        if (viewGroupFindTabRow != null && ViewGeom.drawingPositionIn(viewGroupFindTabRow, this, this.mRowOrigin)) {
            float[] fArr = this.mRowOrigin;
            DropletPanel.rowBadgePath(viewGroupFindTabRow, fArr[0], fArr[1], this.mBadgeExclusions);
        }
        // Draw mBar directly into each clipped saveLayer pass instead of an
        // intermediate RenderNode; re-recording a RenderNode containing
        // TextViews inside a ColorFilter saveLayer triggers a 1-frame HWUI
        // glyph-atlas flash during page transitions.
        return drawTabs(canvas, viewGroupFindTabRow, j, false);
    }

    private boolean buildSliderClip() {
        if (mIndicator == null) return false;
        int w = mIndicator.getWidth();
        int h = mIndicator.getHeight();
        if (w <= 0 || h <= 0) return false;
        float sx = mIndicator.getScaleX();
        float sy = mIndicator.getScaleY();
        float px = mIndicator.getPivotX();
        float py = mIndicator.getPivotY();
        float left = mIndicator.getLeft() + mIndicator.getTranslationX() + px * (1.0f - sx);
        float top = mIndicator.getTop() + mIndicator.getTranslationY() + py * (1.0f - sy);
        float right = left + w * sx;
        float bottom = top + h * sy;
        if (right <= left || bottom <= top) return false;
        float radius = Math.min(right - left, bottom - top) * 0.5f;
        mSliderBounds.set(left, top, right, bottom);
        mSliderClip.rewind();
        mSliderClip.addRoundRect(left, top, right, bottom, radius, radius, Path.Direction.CW);
        return true;
    }

    private boolean drawTabs(Canvas canvas, ViewGroup viewGroup, long j, boolean z) {
        if (viewGroup == null) return false;
        boolean hasSliderClip = buildSliderClip();
        // Silence native tab TextViews so WeChat's onPageScrolled/onResume
        // color mutations cannot cause 1-frame white glyph flashes; we draw
        // the 4 labels directly below in both unselected and green passes.
        silenceTabLabels(viewGroup);
        boolean directIcons = prepareTabIconBitmaps(viewGroup);

        boolean scaledBar = Math.abs(this.mPillShadowScale - 1.0f) > 0.0005f;
        float barCx = getPaddingLeft() + (getWidth() - getPaddingLeft() - getPaddingRight()) * 0.5f + this.mPillOffsetX;
        float barCy = getPaddingTop() + (getHeight() - getPaddingTop() - getPaddingBottom()) * 0.5f + this.mPillOffsetY;

        int neutralColor = mDarkMode ? 0xffffffff : 0xff000000;
        mSelectionPaint.setColorFilter(TabColors.tint(neutralColor));
        mSelectionPaint.setAlpha(255);
        int outer = canvas.save();
        if (hasSliderClip) {
            canvas.clipOutPath(this.mSliderClip);
        }
        if (scaledBar) {
            canvas.scale(this.mPillShadowScale, this.mPillShadowScale, barCx, barCy);
        }
        canvas.clipOutPath(this.mBadgeExclusions);
        boolean drawn = false;
        if (directIcons) {
            drawTabIconBitmaps(canvas, viewGroup, false, neutralColor);
        } else {
            drawn |= drawTabPass(canvas, j, z, mSelectionPaint);
        }
        drawTabLabels(canvas, viewGroup, neutralColor);
        canvas.restoreToCount(outer);

        int accent = GlassConfig.tabColor;
        if (accent == TabTint.ORIGINAL) accent = DropletPanel.WECHAT_ACCENT;
        if (mDarkMode) accent = TabTint.nightInk(accent);
        mAccentPaint.setColorFilter(TabColors.tint(accent));
        mAccentPaint.setAlpha(255);
        if (hasSliderClip) {
            float lensP = (mIndicator instanceof DropletPanel)
                    ? Math.max(0.0f, Math.min(1.0f, ((DropletPanel) mIndicator).progress()))
                    : 0.0f;
            // Fade the tab icon/label lens shader out quadratically ahead of the
            // spring tail so icons & text snap back to razor-sharp native Canvas
            // rendering quickly instead of lingering blurry during release.
            float tabLensLinear = Math.max(0.0f, Math.min(1.0f, (lensP - 0.18f) / 0.82f));
            float tabLensP = tabLensLinear * tabLensLinear;
            boolean usedLens = false;
            if (Build.VERSION.SDK_INT >= 33 && tabLensP > DropletPanel.PREVIEW_THRESHOLD && canvas.isHardwareAccelerated()) {
                try {
                    if (mSliderLensShader == null) {
                        mSliderLensShader = new android.graphics.RuntimeShader(DropletPanel.LENS_SHADER);
                    }
                    if (mSliderLensNode == null) {
                        mSliderLensNode = new android.graphics.RenderNode("wxSliderTabLens");
                    }
                    int pad = Math.round(24.0f * mDensity);
                    float sw = mSliderBounds.width();
                    float sh = mSliderBounds.height();
                    int nw = Math.max(1, Math.round(sw) + pad * 2);
                    int nh = Math.max(1, Math.round(sh) + pad * 2);
                    mSliderLensNode.setPosition(0, 0, nw, nh);
                    android.graphics.RecordingCanvas rc = mSliderLensNode.beginRecording(nw, nh);
                    try {
                        rc.translate(pad - mSliderBounds.left, pad - mSliderBounds.top);
                        if (scaledBar) {
                            rc.scale(this.mPillShadowScale, this.mPillShadowScale, barCx, barCy);
                        }
                        if (directIcons) {
                            drawTabIconBitmaps(rc, viewGroup, true, accent);
                        } else {
                            drawn |= drawTabPass(rc, j, z, mAccentPaint, true);
                        }
                        drawTabLabels(rc, viewGroup, accent);
                        // Include red badges/dots in the same refracted lens layer as icons & labels
                        if (!mBadgeExclusions.isEmpty()) {
                            int bSave = rc.save();
                            if (rc.clipPath(this.mBadgeExclusions)) {
                                drawTabPass(rc, j, z, null);
                            }
                            rc.restoreToCount(bSave);
                        }
                    } finally {
                        mSliderLensNode.endRecording();
                    }
                    float sr = Math.min(sw, sh) * 0.5f;
                    mSliderLensShader.setFloatUniform("size", sw, sh);
                    mSliderLensShader.setFloatUniform("offset", -pad, -pad);
                    mSliderLensShader.setFloatUniform("cornerRadii", sr, sr, sr, sr);
                    mSliderLensShader.setFloatUniform("refractionHeight", tabLensP * 14.5f * mDensity);
                    mSliderLensShader.setFloatUniform("refractionAmount", tabLensP * 14.5f * mDensity);
                    mSliderLensShader.setFloatUniform("depthEffect", 0.0f);
                    mSliderLensShader.setFloatUniform("centerZoom", tabLensP * 0.06f);
                    mSliderLensShader.setFloatUniform("chromaticAberration", tabLensP * 4.2f * mDensity);
                    mSliderLensNode.setRenderEffect(
                            android.graphics.RenderEffect.createRuntimeShaderEffect(mSliderLensShader, "content"));
                    int save = canvas.save();
                    if (canvas.clipPath(this.mSliderClip)) {
                        canvas.translate(mSliderBounds.left - pad, mSliderBounds.top - pad);
                        canvas.drawRenderNode(mSliderLensNode);
                    }
                    canvas.restoreToCount(save);
                    usedLens = true;
                } catch (Throwable th) {
                    mSliderLensShader = null;
                }
            }
            if (!usedLens) {
                int save = canvas.save();
                if (canvas.clipPath(this.mSliderClip)) {
                    if (scaledBar) {
                        canvas.scale(this.mPillShadowScale, this.mPillShadowScale, barCx, barCy);
                    }
                    if (canvas.clipOutPath(this.mBadgeExclusions)) {
                        if (directIcons) {
                            drawTabIconBitmaps(canvas, viewGroup, true, accent);
                        } else {
                            drawn |= drawTabPass(canvas, j, z, mAccentPaint, true);
                        }
                        drawTabLabels(canvas, viewGroup, accent);
                    }
                }
                canvas.restoreToCount(save);
            }
        } else {
            int tab = 0;
            for (int i = 0; i < viewGroup.getChildCount(); i++) {
                View child = viewGroup.getChildAt(i);
                if (child.getVisibility() == View.GONE) continue;
                if (tab == mSliderActive && child.getVisibility() == View.VISIBLE
                        && child.getWidth() > 0 && child.getHeight() > 0
                        && ViewGeom.drawingPositionIn(child, this, mRowOrigin)) {
                    mTabBounds.set(mRowOrigin[0], mRowOrigin[1],
                            mRowOrigin[0] + child.getWidth(), mRowOrigin[1] + child.getHeight());
                    int save = canvas.save();
                    if (canvas.clipRect(mTabBounds) && canvas.clipOutPath(this.mBadgeExclusions)) {
                        if (directIcons) {
                            drawTabIconBitmaps(canvas, viewGroup, true, accent);
                        } else {
                            drawn |= drawTabPass(canvas, j, z, mAccentPaint, true);
                        }
                        drawTabLabels(canvas, viewGroup, accent);
                    }
                    canvas.restoreToCount(save);
                }
                tab++;
            }
        }
        if (!mBadgeExclusions.isEmpty()) {
            int save = canvas.save();
            boolean skipInsideSlider = hasSliderClip
                    && Build.VERSION.SDK_INT >= 33
                    && (mIndicator instanceof DropletPanel)
                    && ((DropletPanel) mIndicator).progress() > DropletPanel.PREVIEW_THRESHOLD
                    && canvas.isHardwareAccelerated();
            if (skipInsideSlider) {
                canvas.clipOutPath(this.mSliderClip);
            }
            if (scaledBar) {
                canvas.scale(this.mPillShadowScale, this.mPillShadowScale, barCx, barCy);
            }
            if (canvas.clipPath(this.mBadgeExclusions)) {
                drawn |= drawTabPass(canvas, j, z, null);
            }
            canvas.restoreToCount(save);
        }
        return drawn;
    }

    /**
     * Extracts each TabIconView's [outlined, filled] Bitmap pair once so we can
     * draw filled green icons inside the glass slider and outlined neutral icons
     * outside it with zero View mutations or invalidation flicker.
     */
    private boolean prepareTabIconBitmaps(ViewGroup tabRow) {
        int found = 0;
        found = scanTabIconBitmaps(tabRow, found);
        return found >= 2;
    }

    private int scanTabIconBitmaps(View view, int count) {
        if (view == null || view.getVisibility() == View.GONE) return count;
        if (view instanceof android.widget.ImageView && view.getBackground() == null
                && view.getWidth() > 0 && view.getHeight() > 0) {
            Bitmap[] pair = mIconBitmaps.get(view);
            if (pair == null) {
                pair = extractBitmapPair(view);
                if (pair != null) {
                    mIconBitmaps.put(view, pair);
                }
            }
            if (pair != null && pair[0] != null && !pair[0].isRecycled()
                    && pair[1] != null && !pair[1].isRecycled()) {
                return count + 1;
            }
            return count;
        }
        if (view instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) view;
            for (int i = 0; i < vg.getChildCount(); i++) {
                count = scanTabIconBitmaps(vg.getChildAt(i), count);
            }
        }
        return count;
    }

    private static Bitmap[] extractBitmapPair(View iconView) {
        java.util.ArrayList<Bitmap> bitmaps = new java.util.ArrayList<>(3);
        for (Class<?> c = iconView.getClass(); c != null && c != View.class; c = c.getSuperclass()) {
            for (java.lang.reflect.Field f : c.getDeclaredFields()) {
                if (f.getType() != Bitmap.class) continue;
                try {
                    f.setAccessible(true);
                    Bitmap bm = (Bitmap) f.get(iconView);
                    if (bm != null && !bm.isRecycled() && bm.getWidth() > 0 && bm.getHeight() > 0
                            && !bitmaps.contains(bm)) {
                        bitmaps.add(bm);
                    }
                } catch (Throwable ignored) {
                }
            }
        }
        if (bitmaps.size() < 2) return null;
        // Pick the two bitmaps with lowest and highest opaque pixel count:
        // outlined (hollow) has fewer opaque pixels, filled has more.
        Bitmap outlined = null, filled = null;
        int minOpaque = Integer.MAX_VALUE, maxOpaque = -1;
        for (Bitmap bm : bitmaps) {
            int opaque = sampleOpaquePixels(bm);
            if (opaque < minOpaque) {
                minOpaque = opaque;
                outlined = bm;
            }
            if (opaque > maxOpaque) {
                maxOpaque = opaque;
                filled = bm;
            }
        }
        if (outlined == null || filled == null || outlined == filled) return null;
        return new Bitmap[]{outlined, filled};
    }

    private static int sampleOpaquePixels(Bitmap bm) {
        int w = bm.getWidth(), h = bm.getHeight();
        int stepX = Math.max(1, w / 16);
        int stepY = Math.max(1, h / 16);
        int count = 0;
        for (int y = 0; y < h; y += stepY) {
            for (int x = 0; x < w; x += stepX) {
                if (((bm.getPixel(x, y) >>> 24) & 0xff) > 40) count++;
            }
        }
        return count;
    }

    private void drawTabIconBitmaps(Canvas canvas, View view, boolean filled, int color) {
        if (view == null || view.getVisibility() != View.VISIBLE) return;
        Bitmap[] pair = mIconBitmaps.get(view);
        if (pair != null) {
            Bitmap bm = pair[filled ? 1 : 0];
            if (bm != null && !bm.isRecycled() && view.getWidth() > 0 && view.getHeight() > 0
                    && ViewGeom.drawingPositionIn(view, this, mRowOrigin)) {
                mIconPaint.setColorFilter(TabColors.tint(color));
                mIconPaint.setAlpha(255);
                int padL = view.getPaddingLeft();
                int padT = view.getPaddingTop();
                int padR = view.getPaddingRight();
                int padB = view.getPaddingBottom();
                float availW = Math.max(1f, view.getWidth() - padL - padR);
                float availH = Math.max(1f, view.getHeight() - padT - padB);
                float scale = Math.min(availW / bm.getWidth(), availH / bm.getHeight());
                float dw = bm.getWidth() * scale;
                float dh = bm.getHeight() * scale;
                float left = mRowOrigin[0] + padL + (availW - dw) * 0.5f;
                float top = mRowOrigin[1] + padT + (availH - dh) * 0.5f;
                mIconDst.set(left, top, left + dw, top + dh);
                canvas.drawBitmap(bm, null, mIconDst, mIconPaint);
            }
            return;
        }
        if (view instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) view;
            for (int i = 0; i < vg.getChildCount(); i++) {
                drawTabIconBitmaps(canvas, vg.getChildAt(i), filled, color);
            }
        }
    }

    private static void silenceTabLabels(View view) {
        if (view == null || view.getVisibility() == View.GONE) return;
        if (view instanceof TextView) {
            TextView tv = (TextView) view;
            if (tv.getBackground() == null && tv.getText() != null && tv.getText().length() > 0) {
                if (tv.getCurrentTextColor() != 0) {
                    tv.setTextColor(0);
                }
            }
            return;
        }
        if (view instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) view;
            for (int i = 0; i < vg.getChildCount(); i++) {
                silenceTabLabels(vg.getChildAt(i));
            }
        }
    }

    private void drawTabLabels(Canvas canvas, View view, int color) {
        if (view == null || view.getVisibility() != View.VISIBLE) return;
        if (view instanceof TextView) {
            TextView tv = (TextView) view;
            CharSequence text = tv.getText();
            if (tv.getBackground() == null && text != null && text.length() > 0
                    && tv.getWidth() > 0 && tv.getHeight() > 0
                    && ViewGeom.drawingPositionIn(tv, this, mRowOrigin)) {
                mLabelPaint.setColor(color);
                mLabelPaint.setTextSize(tv.getTextSize());
                mLabelPaint.setTypeface(tv.getTypeface());
                mLabelPaint.setTextAlign(Paint.Align.CENTER);
                float cx = mRowOrigin[0] + tv.getWidth() * 0.5f;
                int bl = tv.getBaseline();
                float y = mRowOrigin[1] + (bl > 0 ? bl : tv.getHeight() * 0.78f);
                canvas.drawText(text, 0, text.length(), cx, y, mLabelPaint);
            }
            return;
        }
        if (view instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) view;
            for (int i = 0; i < vg.getChildCount(); i++) {
                drawTabLabels(canvas, vg.getChildAt(i), color);
            }
        }
    }

    private boolean drawTabPass(Canvas canvas, long j, boolean z, Paint paint) {
        return drawTabPass(canvas, j, z, paint, false);
    }

    private boolean drawTabPass(Canvas canvas, long j, boolean z, Paint paint, boolean selectedLayer) {
        boolean zDrawChild = false;
        int iSaveLayer = paint == null ? 0 : canvas.saveLayer(0f, 0f, getWidth(), getHeight(), paint);
        if (Build.VERSION.SDK_INT >= 29 && z) {
            canvas.drawRenderNode(this.mTabLayer);
        } else {
            zDrawChild = super.drawChild(canvas, this.mBar, j);
        }
        if (paint != null) {
            canvas.restoreToCount(iSaveLayer);
        }
        return zDrawChild;
    }

    @Override // android.view.View
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        drawPillShadow(canvas);
        if (this.mTuner == null && getWidth() > 0 && getHeight() > 0) {
            drawLegacyFrost(canvas);
        }
    }

    private void drawLegacyFrost(Canvas canvas) {
        float f = this.mCornerRadius;
        Bitmap bitmap = this.mRegionBuf;
        if (bitmap != null && !bitmap.isRecycled()) {
            BitmapShader bitmapShader = new BitmapShader(this.mRegionBuf, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            Matrix matrix = new Matrix();
            matrix.setScale(getWidth() / this.mRegionBuf.getWidth(), getHeight() / this.mRegionBuf.getHeight());
            bitmapShader.setLocalMatrix(matrix);
            this.mBackdropPaint.setShader(bitmapShader);
        } else {
            this.mBackdropPaint.setShader(null);
            this.mBackdropPaint.setColor(this.mDarkMode ? 1342177280 : -1929379841);
        }
        canvas.drawRoundRect(this.mBounds, f, f, this.mBackdropPaint);
        canvas.drawRoundRect(this.mBounds, f, f, this.mTintPaint);
        canvas.drawRoundRect(this.mBounds, f, f, this.mGlossPaint);
        float strokeWidth = this.mBorderPaint.getStrokeWidth() * 0.5f;
        float f2 = f - strokeWidth;
        canvas.drawRoundRect(new RectF(strokeWidth, strokeWidth, getWidth() - strokeWidth, getHeight() - strokeWidth), f2, f2, this.mBorderPaint);
    }

    private void playRevealAnimation() {
        try {
            setPivotX(getWidth() * 0.5f);
            setPivotY(getHeight());
            setScaleY(0.86f);
            setAlpha(0.0f);
            animate().alpha(1.0f).scaleY(1.0f).setDuration(380L).setInterpolator(new OvershootInterpolator(1.1f)).start();
        } catch (Throwable unused) {
        }
    }
}
