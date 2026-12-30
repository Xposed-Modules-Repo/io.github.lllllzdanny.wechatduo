package io.github.liuran001.mmliquidglass;

import android.annotation.TargetApi;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RecordingCanvas;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.RuntimeShader;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.lang.ref.WeakReference;

/* JADX INFO: loaded from: classes.dex */
// Created only by the API 31+ renderer path in LiquidGlassInstaller.
@TargetApi(31)
final class DropletPanel extends View {
    private static final float ABERRATION = 1.0f;
    private static final float AMOUNT_DP = 16.5f;
    private static final float CENTER_ZOOM = 0.06f;
    private static final String INNER_SHADOW_SHADER =
            "uniform float2 size;\n" +
            "uniform float radius;\n" +
            "uniform float density;\n" +
            "uniform float progress;\n" +
            "uniform float isDark;\n" +
            "float3 glassField(float2 p, float2 halfSize, float r) {\n" +
            "    float2 q = abs(p) - (halfSize - float2(r));\n" +
            "    float2 qMax = max(q, float2(0.0));\n" +
            "    float qLen = length(qMax);\n" +
            "    float d = qLen + min(max(q.x, q.y), 0.0) - r;\n" +
            "    float2 sgn = float2(p.x >= 0.0 ? 1.0 : -1.0, p.y >= 0.0 ? 1.0 : -1.0);\n" +
            "    float2 n2d;\n" +
            "    if (qLen > 0.0001) {\n" +
            "        n2d = (qMax / qLen) * sgn;\n" +
            "    } else if (q.x > q.y) {\n" +
            "        n2d = float2(sgn.x, 0.0);\n" +
            "    } else {\n" +
            "        n2d = float2(0.0, sgn.y);\n" +
            "    }\n" +
            "    return float3(d, n2d.x, n2d.y);\n" +
            "}\n" +
            "float nativeGaussianTail(float value) {\n" +
            "    float x = clamp(value, -2.0, 2.0);\n" +
            "    float q = x * x;\n" +
            "    return (((0.00295448 * q - 0.03445430) * q + 0.168213) * q - 0.560546) * x + 0.5;\n" +
            "}\n" +
            "half4 main(float2 coord) {\n" +
            "    float2 halfSize = size * 0.5;\n" +
            "    float2 p = coord - halfSize;\n" +
            "    float3 field = glassField(p, halfSize, radius);\n" +
            "    float sd = field.x;\n" +
            "    float2 n2d = field.yz;\n" +
            "    float cov = 1.0 - smoothstep(-0.85, 0.85, sd);\n" +
            "    if (cov <= 0.001) return half4(0.0);\n" +
            "    float dp = max(density, 1.0);\n" +
            "    float dist = max(-sd, 0.0);\n" +
            "    float nx2 = n2d.x * n2d.x;\n" +
            "    float ny2 = n2d.y * n2d.y;\n" +
            "    // 1. Crisp, smooth optical glass perimeter rim (makes droplet unmistakably visible on white & dark)\n" +
            "    float rimLip = 1.0 - smoothstep(0.0, 1.45 * dp, dist);\n" +
            "    float rimBody = 1.0 - smoothstep(0.0, 4.5 * dp, dist);\n" +
            "    float contourDark = (rimLip * mix(0.24, 0.18, isDark) + rimBody * mix(0.06, 0.10, isDark) * (0.45 + 0.55 * nx2));\n" +
            "    // 2. AM++ NativeControlLensOptics +8dp Gaussian inner 3D depth ring\n" +
            "    float ringD = glassField(p - float2(0.0, 8.0 * dp), halfSize, radius).x;\n" +
            "    float ring = clamp(nativeGaussianTail(ringD / (3.5 * dp) * 0.70710678)\n" +
            "        - nativeGaussianTail((ringD + 4.0 * dp) / (3.5 * dp) * 0.70710678), 0.0, 1.0) * 0.095;\n" +
            "    float darkA = clamp(contourDark + ring, 0.0, 0.42) * progress * cov;\n" +
            "    // 3. Luminous top & bottom crystal rim specular highlight (matches Image 2)\n" +
            "    float hlLip = 1.0 - smoothstep(0.0, 1.65 * dp, dist);\n" +
            "    float hlSoft = 1.0 - smoothstep(0.0, 5.2 * dp, dist);\n" +
            "    float lightA = clamp((ny2 * hlLip * mix(0.36, 0.52, isDark) + ny2 * hlSoft * mix(0.06, 0.12, isDark)), 0.0, 0.65) * progress * cov;\n" +
            "    float outA = lightA + darkA * (1.0 - lightA);\n" +
            "    return half4(half(lightA), half(lightA), half(lightA), half(outA));\n" +
            "}\n";
    static final String LENS_SHADER = "uniform shader content;\nuniform float2 size;\nuniform float2 offset;\nuniform float4 cornerRadii;\nuniform float refractionHeight;\nuniform float refractionAmount;\nuniform float depthEffect;\nuniform float centerZoom;\nuniform float chromaticAberration;\nfloat radiusAt(float2 coord, float4 radii) {\n    if (coord.x >= 0.0) {\n        if (coord.y <= 0.0) return radii.y; else return radii.z;\n    } else {\n        if (coord.y <= 0.0) return radii.x; else return radii.w;\n    }\n}\nfloat sdRoundedRect(float2 coord, float2 halfSize, float radius) {\n    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));\n    float outside = length(max(cornerCoord, 0.0)) - radius;\n    float inside = min(max(cornerCoord.x, cornerCoord.y), 0.0);\n    return outside + inside;\n}\nfloat2 gradSdRoundedRect(float2 coord, float2 halfSize, float radius) {\n    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));\n    if (cornerCoord.x >= 0.0 || cornerCoord.y >= 0.0) {\n        return sign(coord) * normalize(max(cornerCoord, 0.0));\n    } else {\n        float gradX = step(cornerCoord.y, cornerCoord.x);\n        return sign(coord) * float2(gradX, 1.0 - gradX);\n    }\n}\nfloat nativeGlassDisp(float sd, float h, float amount) {\n    float u = clamp(-sd / max(h, 0.0001), 0.0, 1.0);\n    return amount * (1.0 - clamp(sqrt(u * (2.0 - u)), 0.0, 1.0));\n}\nhalf4 main(float2 coord) {\n    float2 halfSize = size * 0.5;\n    float2 centeredCoord = (coord + offset) - halfSize;\n    float radius = radiusAt(centeredCoord, cornerRadii);\n    float sd = sdRoundedRect(centeredCoord, halfSize, radius);\n    float2 baseCoord = coord - centeredCoord * centerZoom;\n    float gradRadius = min(radius, min(halfSize.x, halfSize.y));\n    float2 grad = normalize(gradSdRoundedRect(centeredCoord, halfSize, gradRadius) + depthEffect * normalize(centeredCoord));\n    float2 refractedCoord = baseCoord;\n    if (-sd < refractionHeight) {\n        float d = nativeGlassDisp(min(sd, 0.0), refractionHeight, refractionAmount);\n        refractedCoord = baseCoord + d * grad;\n    }\n    float edge = -min(size.x, size.y) * 0.24;\n    float atten = clamp((sd - edge) / max(-edge, 0.0001), 0.0, 1.0);\n    if (chromaticAberration <= 0.001 || atten <= 0.001) { return content.eval(refractedCoord); }\n    float2 delta = float2(dot(float2(-0.25881905, 0.96592583), grad), dot(float2(0.96592583, 0.25881905), grad)) * (chromaticAberration * atten);\n    half4 color = half4(0.0);\n    for (int band = 0; band < 7; ++band) {\n        float off = (3.0 - float(band)) * (1.0 / 3.0);\n        half4 s = content.eval(refractedCoord + delta * off);\n        float rw = max(1.0 - float(band) * (1.0 / 3.0), 0.0) * 0.5;\n        float gw = max(1.0 - abs(float(band) - 3.0) * (1.0 / 3.0), 0.0) * (1.0 / 3.0);\n        float bw = max(1.0 - float(6 - band) * (1.0 / 3.0), 0.0) * 0.5;\n        color.rgb += half3(s.r * rw, s.g * gw, s.b * bw);\n        color.a += s.a * (1.0 / 7.0);\n    }\n    return color;\n}\n";
    static final float PREVIEW_THRESHOLD = 0.001f;
    private static final float REFRACTION_DP = 15.5f;
    private static final float BAR_EDGE_REFRACTION_DP = 15.5f;
    private static final float BAR_EDGE_AMOUNT_DP = -11.5f;
    private static final float BAR_EDGE_ABERRATION_DP = 0.0f;
    private static final float TAB_BACKDROP_REFRACTION_DP = 11.0f;
    private static final float TAB_ZOOM = 0.2f;
    private static final float WECHAT_ABERRATION_DP = 3.0f;
    static final int WECHAT_ACCENT = -16268960;
    private int mAccentCache;
    private RenderEffect mBackdropEffect;
    private int mLastDiffusion = -1;
    private final RenderNode mBackdropNode;
    private boolean mPageCaptured;
    private int mPageX;
    private int mPageY;
    private int mPageW;
    private int mPageH;
    private boolean mPageNight;
    private RenderEffect mCachedTabEffect;
    private float mCachedTabX = Float.NaN;
    private float mCachedTabY = Float.NaN;
    private float mCachedTabW = Float.NaN;
    private float mCachedTabH = Float.NaN;
    private int mCachedTabDiffusion = -1;
    private boolean mCachedTabNight;
    private final Path mClip;
    private final float mDensity;
    private final Paint mFallbackFill;
    private RuntimeShader mInnerShader;
    private final Paint mInnerShadow;
    private RuntimeShader mLens;
    private boolean mNight;
    private final RenderNode mNode;
    private final int mPad;
    private final RenderNode mPageNode;
    private final RenderNode mPageLensNode;
    private final RenderNode mBarLayerNode;
    private RuntimeShader mBarEdgeLens;
    private float mTabBarCenterY;
    private final WeakReference<ViewGroup> mPagerRef;
    private final Paint mPillSurface;
    private final Paint mBarRimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mPressTint;
    private float mProgress;
    private final GlassMaterial.Rim mRim;
    private final int[] mSelf;
    private final Paint mShadow;
    private final Paint mSheen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int[] mSrc;
    private final Path mTabBackdropClip;
    private final android.graphics.Outline mNodeOutline = new android.graphics.Outline();
    private RuntimeShader mTabBackdrop3D;
    private RuntimeShader mTabBackdropLens;
    private WeakReference<ViewGroup> mTabRowRef;
    private final Paint mWash;

    static float previewTabScale(float f) {
        return (f * TAB_ZOOM) + ABERRATION;
    }

    int accentColour(ViewGroup viewGroup) {
        return WECHAT_ACCENT;
    }

    private static boolean isBadge(View view) {
        CharSequence text;
        String simpleName = view.getClass().getSimpleName();
        if (simpleName.contains("Badge") || simpleName.contains("RedDot")) {
            return true;
        }
        // WeChat draws the plain unread dot as a tiny ImageView with a
        // GradientDrawable background. Exclude it together with the numeric
        // TextView badges so its native red survives the tab tint passes.
        if (view instanceof android.widget.ImageView && view.getBackground() != null) {
            return true;
        }
        if (!(view instanceof TextView) || view.getBackground() == null || (text = ((TextView) view).getText()) == null) {
            return false;
        }
        for (int i = 0; i < text.length(); i++) {
            char cCharAt = text.charAt(i);
            if (!Character.isDigit(cCharAt) && cCharAt != '+' && cCharAt != 8230) {
                return false;
            }
        }
        return true;
    }

    static void rowBadgePath(ViewGroup viewGroup, float f, float f2, Path path) {
        path.rewind();
        for (int i = 0; i < viewGroup.getChildCount(); i++) {
            View childAt = viewGroup.getChildAt(i);
            if ((childAt instanceof ViewGroup) && childAt.getVisibility() == View.VISIBLE) {
                collectBadges((ViewGroup) childAt, (childAt.getX() + f) - viewGroup.getScrollX(), (childAt.getY() + f2) - viewGroup.getScrollY(), 0, path);
            }
        }
    }

    private static void collectBadges(ViewGroup viewGroup, float f, float f2, int i, Path path) {
        if (i > 8) {
            return;
        }
        for (int i2 = 0; i2 < viewGroup.getChildCount(); i2++) {
            View childAt = viewGroup.getChildAt(i2);
            if (childAt.getVisibility() == View.VISIBLE && childAt.getWidth() > 0 && childAt.getHeight() > 0) {
                float x = (childAt.getX() + f) - viewGroup.getScrollX();
                float y = (f2 + childAt.getY()) - viewGroup.getScrollY();
                if (isBadge(childAt)) {
                    float fMin = Math.min(childAt.getWidth(), childAt.getHeight()) * 0.5f;
                    path.addRoundRect(x, y, x + childAt.getWidth(), y + childAt.getHeight(), fMin, fMin, Path.Direction.CW);
                } else if (childAt instanceof ViewGroup) {
                    collectBadges((ViewGroup) childAt, x, y, i + 1, path);
                }
            }
        }
    }

    DropletPanel(Context context, ViewGroup viewGroup, ViewGroup viewGroup2, float f, boolean z) {
        super(context);
        this.mNode = new RenderNode("wxDroplet");
        this.mPageNode = new RenderNode("wxDropletPage");
        this.mPageLensNode = new RenderNode("wxDropletPageLens");
        this.mBarLayerNode = new RenderNode("wxDropletBarLayer");
        this.mBackdropNode = new RenderNode("wxDropletBackdrop");
        this.mWash = new Paint(1);
        this.mPressTint = new Paint(1);
        Paint paint = new Paint(1);
        this.mShadow = paint;
        this.mInnerShadow = new Paint(1);
        this.mClip = new Path();
        this.mPillSurface = new Paint(1);
        this.mFallbackFill = new Paint(1);
        this.mTabBackdropClip = new Path();
        this.mSelf = new int[2];
        this.mSrc = new int[2];
        this.mPagerRef = new WeakReference<>(viewGroup);
        this.mTabRowRef = new WeakReference<>(viewGroup2);
        this.mDensity = f;
        this.mPad = Math.round(60.0f * f);
        this.mRim = new GlassMaterial.Rim(f);
        paint.setColor(0xffffffff);
        this.mBackdropEffect = GlassMaterial.barFrost(f);
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                this.mLens = new RuntimeShader(LENS_SHADER);
                this.mBarEdgeLens = new RuntimeShader(LENS_SHADER);
                this.mTabBackdrop3D = LiquidGlass3DShader.create();
                this.mTabBackdropLens = new RuntimeShader(LENS_SHADER);
                this.mInnerShader = new RuntimeShader(INNER_SHADOW_SHADER);
            } catch (Throwable th) {
                this.mLens = null;
                LiquidGlassModule.logErr("droplet shader rejected", th);
            }
        }
        setTheme(z);
        setWillNotDraw(false);
        setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override
            public void getOutline(View view, android.graphics.Outline outline) {
                int w = view.getWidth();
                int h = view.getHeight();
                if (w > 0 && h > 0) {
                    outline.setRoundRect(0, 0, w, h, Math.min(w, h) * 0.5f);
                }
            }
        });
        if (Build.VERSION.SDK_INT >= 28) {
            setOutlineAmbientShadowColor(0x24000000);
            setOutlineSpotShadowColor(0x36000000);
        }
    }

    void setTheme(boolean z) {
        this.mNight = z;
        this.mPillSurface.setColor(GlassMaterial.surfaceColor(z));
        this.mBarRimPaint.setStyle(Paint.Style.FILL);
        this.mBarRimPaint.setColor(z ? 0x30000000 : 0x22000000);
        this.mBarRimPaint.setMaskFilter(new android.graphics.BlurMaskFilter(2.2f * this.mDensity, android.graphics.BlurMaskFilter.Blur.OUTER));
        this.mWash.setColor(z ? 0xffffffff : 0xff000000);
        this.mPressTint.setColor(0xffffffff);
        updateSheen(getHeight());
        invalidate();
    }

    private void updateSheen(int h) {
        mSheen.setShader(h > 0 ? new android.graphics.LinearGradient(0f, 0f, 0f, h * 0.52f,
                mNight ? 0x1AFFFFFF : 0x22FFFFFF, 0x00FFFFFF,
                android.graphics.Shader.TileMode.CLAMP) : null);
    }

    void setTabRow(ViewGroup viewGroup) {
        this.mTabRowRef = new WeakReference<>(viewGroup);
        invalidate();
    }

    float progress() {
        return this.mProgress;
    }

    void setProgress(float f) {
        if (this.mProgress != f) {
            this.mProgress = f;
            invalidate();
        }
    }

    void refresh() {
        if (this.mProgress > PREVIEW_THRESHOLD) {
            invalidate();
        }
    }

    @Override // android.view.View
    protected void onSizeChanged(int i, int i2, int i3, int i4) {
        super.onSizeChanged(i, i2, i3, i4);
        this.mClip.reset();
        float fMin = Math.min(i, i2) * 0.5f;
        this.mClip.addRoundRect(0.0f, 0.0f, i, i2, fMin, fMin, Path.Direction.CW);
        updateSheen(i2);
    }

    @Override // android.view.View
    protected void onDraw(Canvas canvas) {
        boolean zDrawLens;
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }
        int diffusion = GlassConfig.glassDiffusion;
        if (diffusion != this.mLastDiffusion) {
            this.mLastDiffusion = diffusion;
            this.mBackdropEffect = GlassMaterial.barFrost(this.mDensity);
            this.mPillSurface.setColor(GlassMaterial.surfaceColor(this.mNight));
        }
        float fMin = Math.min(width, height) * 0.5f;
        float fMax = Math.max(0.0f, Math.min(ABERRATION, this.mProgress));
        if (fMax > PREVIEW_THRESHOLD) {
            drawPressedShadow(canvas, width, height, fMin, fMax);
        }
        if (Build.VERSION.SDK_INT < 33 || this.mLens == null || fMax <= PREVIEW_THRESHOLD || !canvas.isHardwareAccelerated()) {
            zDrawLens = false;
        } else {
            try {
                zDrawLens = drawLens(canvas, width, height, fMin, fMax);
            } catch (Throwable th) {
                this.mLens = null;
                LiquidGlassModule.logErr("droplet lens failed", th);
                zDrawLens = false;
            }
        }
        if (!zDrawLens && fMax > PREVIEW_THRESHOLD) {
            drawFallbackBackdrop(canvas, width, height, fMin);
        }
        drawSurfaceTints(canvas, 0.0f, 0.0f, width, height, fMin, fMax);
        if (fMax > PREVIEW_THRESHOLD) {
            int sheenSave = canvas.save();
            canvas.clipPath(this.mClip);
            mSheen.setAlpha(Math.round(fMax * fMax * (this.mNight ? 18f : 12f)));
            canvas.drawRect(0f, 0f, width, height, mSheen);
            canvas.restoreToCount(sheenSave);
        }
        if (fMax > 0.0f) {
            if (Build.VERSION.SDK_INT >= 33 && this.mInnerShader != null && canvas.isHardwareAccelerated()) {
                float f2 = width;
                float f3 = height;
                this.mInnerShader.setFloatUniform("size", f2, f3);
                this.mInnerShader.setFloatUniform("radius", fMin);
                this.mInnerShader.setFloatUniform("density", this.mDensity);
                this.mInnerShader.setFloatUniform("progress", fMax * fMax);
                this.mInnerShader.setFloatUniform("isDark", this.mNight ? 1.0f : 0.0f);
                this.mInnerShadow.setShader(this.mInnerShader);
                this.mInnerShadow.setAlpha(255);
                canvas.drawRoundRect(0.0f, 0.0f, f2, f3, fMin, fMin, this.mInnerShadow);
            }
        }
    }

    private void drawPressedShadow(Canvas canvas, int i, int i2, float f, float f2) {
        // Handled natively on RenderThread via hardware View elevation + rounded OutlineProvider
        // (zero concentric rings, zero rectangular View-bounds clipping, zero 120Hz frame drops).
    }

    private void drawSurfaceTints(Canvas canvas, float f, float f2, float f3, float f4, float f5, float f6) {
        // Subtle resting wash marks the current page and fades out smoothly on
        // touch without adding a bright-white press overlay over the backdrop.
        int iRound = Math.round((ABERRATION - f6) * (this.mNight ? 24.0f : 18.0f));
        if (iRound > 0) {
            this.mWash.setAlpha(iRound);
            canvas.drawRoundRect(f, f2, f3, f4, f5, f5, this.mWash);
        }
    }

    private void drawFallbackBackdrop(Canvas canvas, int i, int i2, float f) {
        this.mFallbackFill.setColor(this.mNight ? -15592942 : -328966);
        if (canvas.isHardwareAccelerated() && this.mPagerRef.get() != null) {
            ViewGeom.unscaledScreenPos(this, this.mSelf);
            int i3 = this.mPad;
            recordBackdrop((i3 * 2) + i, (i3 * 2) + i2, this.mSelf, this.mBackdropEffect, null);
            int iSave = canvas.save();
            canvas.clipPath(this.mClip);
            canvas.scale(ABERRATION / getScaleX(), ABERRATION / getScaleY(), i * 0.5f, i2 * 0.5f);
            int i4 = this.mPad;
            canvas.translate(-i4, -i4);
            canvas.drawRenderNode(this.mBackdropNode);
            canvas.restoreToCount(iSave);
        } else {
            canvas.drawRoundRect(0.0f, 0.0f, i, i2, f, f, this.mFallbackFill);
        }
        canvas.drawRoundRect(0.0f, 0.0f, i, i2, f, f, this.mPillSurface);
    }

    private void recordBackdrop(int i, int i2, int[] iArr, RenderEffect renderEffect, RenderEffect pageLensEffect) {
        ViewGroup viewGroup = this.mPagerRef.get();
        if (viewGroup == null) {
            return;
        }
        this.mPageNode.setPosition(0, 0, i, i2);
        RecordingCanvas recordingCanvasBeginRecording = this.mPageNode.beginRecording(i, i2);
        try {
            boolean z = this.mNight;
            int i3 = iArr[0];
            int i4 = this.mPad;
            Backdrop.draw(recordingCanvasBeginRecording, viewGroup, z, i3 - i4, iArr[1] - i4, i, i2);
        } finally {
            this.mPageNode.endRecording();
        }
        this.mPageLensNode.setPosition(0, 0, i, i2);
        try {
            this.mPageLensNode.beginRecording(i, i2).drawRenderNode(this.mPageNode);
        } finally {
            this.mPageLensNode.endRecording();
        }
        this.mPageLensNode.setRenderEffect(pageLensEffect);
        this.mBackdropNode.setPosition(0, 0, i, i2);
        try {
            this.mBackdropNode.beginRecording(i, i2).drawRenderNode(this.mPageLensNode);
        } finally {
            this.mBackdropNode.endRecording();
        }
        this.mBackdropNode.setRenderEffect(renderEffect);
    }

    @TargetApi(33)
    private RenderEffect tabBackdropEffect(int[] iArr, float f) {
        this.mTabBackdropClip.rewind();
        if (!(getParent() instanceof LiquidGlassHostLayout)) {
            return this.mBackdropEffect;
        }
        LiquidGlassHostLayout liquidGlassHostLayout = (LiquidGlassHostLayout) getParent();
        ViewGeom.unscaledScreenPos(liquidGlassHostLayout, this.mSrc);
        // Use the full LiquidGlassPanel bar bounds (without subtracting indicatorInset)
        // so the slider lens captures and refracts the bar's actual top/bottom/side highlight border!
        float width = (liquidGlassHostLayout.getWidth() - liquidGlassHostLayout.getPaddingLeft()) - liquidGlassHostLayout.getPaddingRight();
        float height = (liquidGlassHostLayout.getHeight() - liquidGlassHostLayout.getPaddingTop()) - liquidGlassHostLayout.getPaddingBottom();
        if (width <= 0.0f || height <= 0.0f) {
            return this.mBackdropEffect;
        }
        float paddingLeft = this.mSrc[0] + liquidGlassHostLayout.getPaddingLeft() + liquidGlassHostLayout.pillOffsetX();
        float top = this.mSrc[1] + liquidGlassHostLayout.getPaddingTop() + liquidGlassHostLayout.pillOffsetY();
        float fPillScale = liquidGlassHostLayout.pillScale();
        float f2 = ABERRATION - fPillScale;
        paddingLeft += width * f2 * 0.5f;
        top += height * f2 * 0.5f;
        width *= fPillScale;
        height *= fPillScale;
        float fMin = Math.min(width, height) * 0.5f;
        int i = this.mPad;
        float f4 = (paddingLeft - iArr[0]) + i;
        float f5 = (top - iArr[1]) + i;
        this.mTabBarCenterY = f5 + height * 0.5f;
        this.mTabBackdropClip.addRoundRect(f4, f5, f4 + width, f5 + height, fMin, fMin, Path.Direction.CW);
        // Use the full unscaled bar bounds in DropletPanel's local canvas space
        // so the droplet lens refracts the bar's actual top/bottom highlight edge.
        if (this.mTabBackdrop3D != null) {
            int diffInt = GlassConfig.glassDiffusion;
            if (this.mCachedTabEffect == null
                    || Math.abs(this.mCachedTabX - f4) > 0.5f
                    || Math.abs(this.mCachedTabY - f5) > 0.5f
                    || Math.abs(this.mCachedTabW - width) > 0.5f
                    || Math.abs(this.mCachedTabH - height) > 0.5f
                    || this.mCachedTabDiffusion != diffInt
                    || this.mCachedTabNight != this.mNight) {
                float diffusionNorm = GlassConfig.diffusion();
                this.mCachedTabEffect = LiquidGlass3DShader.buildEffect(
                        this.mTabBackdrop3D,
                        this.mBackdropEffect,
                        f4, f5,
                        width, height, fMin,
                        Math.min(this.mDensity * 9.5f, fMin * 0.42f),
                        this.mDensity * 9.5f,
                        0.10f,
                        this.mDensity,
                        diffusionNorm,
                        this.mNight,
                        width * 0.5f, height * 0.5f,
                        0.0f);
                this.mCachedTabX = f4;
                this.mCachedTabY = f5;
                this.mCachedTabW = width;
                this.mCachedTabH = height;
                this.mCachedTabDiffusion = diffInt;
                this.mCachedTabNight = this.mNight;
            }
            return this.mCachedTabEffect;
        }
        RuntimeShader runtimeShader = this.mTabBackdropLens;
        int i2 = iArr[0];
        int i3 = this.mPad;
        float f6 = (iArr[1] - i3) - top;
        float f7 = f * TAB_BACKDROP_REFRACTION_DP;
        setLens(runtimeShader, width, height, (i2 - i3) - paddingLeft, f6, fMin, f7, -f7, 0.0f, 0.0f);
        return RenderEffect.createChainEffect(RenderEffect.createRuntimeShaderEffect(this.mTabBackdropLens, "content"), this.mBackdropEffect);
    }

    @TargetApi(33)
    private void setLens(RuntimeShader runtimeShader, float f, float f2, float f3, float f4, float f5, float f6, float f7, float centerZoom, float f8) {
        runtimeShader.setFloatUniform("size", f, f2);
        runtimeShader.setFloatUniform("offset", f3, f4);
        runtimeShader.setFloatUniform("cornerRadii", f5, f5, f5, f5);
        runtimeShader.setFloatUniform("refractionHeight", f6 * this.mDensity);
        runtimeShader.setFloatUniform("refractionAmount", f7 * this.mDensity);
        runtimeShader.setFloatUniform("depthEffect", 0.0f);
        runtimeShader.setFloatUniform("centerZoom", centerZoom);
        runtimeShader.setFloatUniform("chromaticAberration", f8);
    }

    private void paintBackdrop(Canvas canvas, int i, int i2, float f) {
        float scaleX = ABERRATION / getScaleX();
        float scaleY = ABERRATION / getScaleY();
        int iSave = canvas.save();
        float f2 = i;
        float f3 = i2;
        canvas.scale(scaleX, scaleY, f2 * 0.5f, f3 * 0.5f);
        // Layer 1: Underlying WeChat page with full large-area iOS 27 convex lens refraction
        // across both straight edges and left/right rounded corners.
        canvas.drawRenderNode(this.mPageLensNode);
        // Layer 2: Bottom bar edges stay flat & vertically shrunk across the center,
        // while flaring OUTWARD (top curves up, bottom curves down) near the droplet rim
        // via mBarEdgeLens (negative refractionAmount) to match iOS 26/27 liquid glass.
        if (!this.mTabBackdropClip.isEmpty()) {
            if (Build.VERSION.SDK_INT >= 33 && this.mBarEdgeLens != null) {
                this.mBarLayerNode.setPosition(0, 0, i, i2);
                RecordingCanvas barCanvas = this.mBarLayerNode.beginRecording(i, i2);
                try {
                    float barShrinkY = 1.0f - (0.16f * f);
                    barCanvas.scale(1.0f, barShrinkY, f2 * 0.5f, this.mTabBarCenterY);
                    barCanvas.drawPath(this.mTabBackdropClip, this.mBarRimPaint);
                    if (this.mTabBackdrop3D != null) {
                        barCanvas.drawRenderNode(this.mBackdropNode);
                    } else if (barCanvas.clipPath(this.mTabBackdropClip)) {
                        barCanvas.drawRenderNode(this.mBackdropNode);
                        barCanvas.drawRect(0.0f, 0.0f, f2, f3, this.mPillSurface);
                    }
                } finally {
                    this.mBarLayerNode.endRecording();
                }
                canvas.drawRenderNode(this.mBarLayerNode);
            } else {
                int barSave = canvas.save();
                float barShrinkY = 1.0f - (0.16f * f);
                canvas.scale(1.0f, barShrinkY, f2 * 0.5f, this.mTabBarCenterY);
                canvas.drawPath(this.mTabBackdropClip, this.mBarRimPaint);
                if (this.mTabBackdrop3D != null) {
                    canvas.drawRenderNode(this.mBackdropNode);
                } else if (canvas.clipPath(this.mTabBackdropClip)) {
                    canvas.drawRenderNode(this.mBackdropNode);
                    canvas.drawRect(0.0f, 0.0f, f2, f3, this.mPillSurface);
                }
                canvas.restoreToCount(barSave);
            }
        }
        canvas.restoreToCount(iSave);
    }

    @TargetApi(33)
    private boolean drawLens(Canvas canvas, int i, int i2, float f, float f2) {
        if (this.mPagerRef.get() == null) {
            return false;
        }
        int i3 = this.mPad;
        int i4 = (i3 * 2) + i;
        int i5 = (i3 * 2) + i2;
        this.mNode.setPosition(0, 0, i4, i5);
        int[] iArr = this.mSelf;
        if (!ViewGeom.unscaledScreenPos(this, iArr)) {
            return false;
        }
        // Apply large-area iOS 27 lens refraction + spectral dispersion to underlying WeChat page
        float curSx = Math.max(0.5f, getScaleX());
        float curSy = Math.max(0.5f, getScaleY());
        float lensW = i * curSx;
        float lensH = i2 * curSy;
        float lensR = Math.min(lensW, lensH) * 0.5f;
        float lensOffX = -((i4 - lensW) * 0.5f);
        float lensOffY = -((i5 - lensH) * 0.5f);
        setLens(this.mLens, lensW, lensH, lensOffX, lensOffY, lensR, f2 * REFRACTION_DP, f2 * AMOUNT_DP, f2 * CENTER_ZOOM, f2 * WECHAT_ABERRATION_DP * this.mDensity);
        RenderEffect pageLensEffect = RenderEffect.createRuntimeShaderEffect(this.mLens, "content");
        if (this.mBarEdgeLens != null) {
            setLens(this.mBarEdgeLens, lensW, lensH, lensOffX, lensOffY, lensR,
                    f2 * BAR_EDGE_REFRACTION_DP, f2 * BAR_EDGE_AMOUNT_DP,
                    0.0f, f2 * BAR_EDGE_ABERRATION_DP * this.mDensity);
            this.mBarLayerNode.setRenderEffect(RenderEffect.createRuntimeShaderEffect(this.mBarEdgeLens, "content"));
        }
        recordBackdrop(i4, i5, iArr, tabBackdropEffect(iArr, f2), pageLensEffect);
        try {
            paintBackdrop(this.mNode.beginRecording(i4, i5), i4, i5, f2);
            this.mNode.endRecording();
            this.mNode.setRenderEffect(null);
            // Hardware-composited alpha fade (zero saveLayer allocation) so the
            // lens crossfades seamlessly into LiquidGlassPanel with no pop/twitch.
            this.mNode.setAlpha(f2);
            this.mNodeOutline.setRoundRect(i3, i3, i3 + i, i3 + i2, f);
            this.mNode.setOutline(this.mNodeOutline);
            this.mNode.setClipToOutline(true);
            canvas.save();
            canvas.translate(-i3, -i3);
            canvas.drawRenderNode(this.mNode);
            canvas.restore();
            return true;
        } catch (Throwable th) {
            this.mNode.endRecording();
            throw th;
        }
    }
}
