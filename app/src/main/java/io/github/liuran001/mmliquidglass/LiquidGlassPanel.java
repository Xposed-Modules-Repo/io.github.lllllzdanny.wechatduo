package io.github.liuran001.mmliquidglass;

import android.annotation.TargetApi;
import android.content.Context;
import android.graphics.BlendMode;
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
import android.view.ViewTreeObserver;
import java.lang.ref.WeakReference;

/* JADX INFO: loaded from: classes.dex */
// Created only by the API 31+ renderer path in LiquidGlassInstaller.
@TargetApi(31)
final class LiquidGlassPanel extends View {
    private static final String HIGHLIGHT_SHADER = "uniform float alpha;\nuniform float radius;\nuniform float2 position;\nhalf4 main(float2 coord) {\n    float dist = distance(coord, position);\n    float intensity = 1.0 - smoothstep(radius * 0.5, radius, dist);\n    half a = half(alpha * intensity);\n    return half4(a, a, a, a);\n}\n";
    static final int LENS_MIN_SDK = 33;
    private static final String LENS_SHADER = "uniform shader content;\nuniform float2 size;\nuniform float2 offset;\nuniform float4 cornerRadii;\nuniform float refractionHeight;\nuniform float refractionAmount;\nuniform float depthEffect;\nfloat radiusAt(float2 coord, float4 radii) {\n    if (coord.x >= 0.0) {\n        if (coord.y <= 0.0) return radii.y; else return radii.z;\n    } else {\n        if (coord.y <= 0.0) return radii.x; else return radii.w;\n    }\n}\nfloat sdRoundedRect(float2 coord, float2 halfSize, float radius) {\n    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));\n    float outside = length(max(cornerCoord, 0.0)) - radius;\n    float inside = min(max(cornerCoord.x, cornerCoord.y), 0.0);\n    return outside + inside;\n}\nfloat2 gradSdRoundedRect(float2 coord, float2 halfSize, float radius) {\n    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));\n    if (cornerCoord.x >= 0.0 || cornerCoord.y >= 0.0) {\n        return sign(coord) * normalize(max(cornerCoord, 0.0));\n    } else {\n        float gradX = step(cornerCoord.y, cornerCoord.x);\n        return sign(coord) * float2(gradX, 1.0 - gradX);\n    }\n}\nfloat circleMap(float x) { return 1.0 - sqrt(1.0 - x * x); }\nhalf4 main(float2 coord) {\n    float2 halfSize = size * 0.5;\n    float2 centeredCoord = (coord + offset) - halfSize;\n    float radius = radiusAt(centeredCoord, cornerRadii);\n    float sd = sdRoundedRect(centeredCoord, halfSize, radius);\n    if (-sd >= refractionHeight) { return content.eval(coord); }\n    sd = min(sd, 0.0);\n    float d = circleMap(1.0 - -sd / refractionHeight) * refractionAmount;\n    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));\n    float2 grad = normalize(gradSdRoundedRect(centeredCoord, halfSize,            gradRadius) + depthEffect * normalize(centeredCoord));\n    float2 refractedCoord = coord + d * grad;\n    return content.eval(refractedCoord);\n}\n";
    static final int MIN_SDK = 31;
    private static final float PAD_DP = 24.0f;
    private static final float REFRACTION_DP = 13.0f;
    static final String SDF_SOURCE = "float radiusAt(float2 coord, float4 radii) {\n    if (coord.x >= 0.0) {\n        if (coord.y <= 0.0) return radii.y; else return radii.z;\n    } else {\n        if (coord.y <= 0.0) return radii.x; else return radii.w;\n    }\n}\nfloat sdRoundedRect(float2 coord, float2 halfSize, float radius) {\n    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));\n    float outside = length(max(cornerCoord, 0.0)) - radius;\n    float inside = min(max(cornerCoord.x, cornerCoord.y), 0.0);\n    return outside + inside;\n}\nfloat2 gradSdRoundedRect(float2 coord, float2 halfSize, float radius) {\n    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));\n    if (cornerCoord.x >= 0.0 || cornerCoord.y >= 0.0) {\n        return sign(coord) * normalize(max(cornerCoord, 0.0));\n    } else {\n        float gradX = step(cornerCoord.y, cornerCoord.x);\n        return sign(coord) * float2(gradX, 1.0 - gradX);\n    }\n}\n";
    private final WeakReference<ViewGroup> mBackdropRef;
    private final Paint mBloom;
    private boolean mCaptured;
    private final int[] mCapturedAt;
    private float mCapturedScale;
    private RenderEffect mChain;
    private int mChainH;
    private int mChainW;
    private final Path mClip;
    private final float mDensity;
    private RenderEffect mFrost;
    private int mLastDiffusion = -1;
    private RuntimeShader mHighlightShader;
    private float mInteraction;
    private float mInteractionX;
    private float mLastInteraction = -1.0f;
    private float mLastInteractionX = -1.0f;
    private final android.graphics.Outline mNodeOutline = new android.graphics.Outline();
    private RuntimeShader mLens;
    private boolean mNight;
    private final RenderNode mNode;
    private final int mPad;
    private final int[] mProbe;
    private boolean mRecapturedLastFrame;
    private final GlassMaterial.Rim mRim;
    private final ViewTreeObserver.OnDrawListener mStaleCheck;
    private boolean mSupported;
    private final Paint mSurfacePaint;
    private final Paint mWashPlus;

    void setInteraction(float f, float f2) {
        this.mInteraction = f;
        this.mInteractionX = f2;
    }

    /* JADX INFO: renamed from: lambda$new$0$io-github-liuran001-mmliquidglass-LiquidGlassPanel, reason: not valid java name */
    /* synthetic */ void m20lambda$new$0$iogithubliuran001mmliquidglassLiquidGlassPanel() {
        if (backdropStale()) {
            invalidate();
        }
    }

    LiquidGlassPanel(Context context, ViewGroup viewGroup, float f, boolean z) {
        super(context);
        this.mNode = new RenderNode("wxLiquidGlass");
        this.mProbe = new int[2];
        this.mCapturedAt = new int[2];
        Paint paint = new Paint(1);
        this.mBloom = paint;
        Paint paint2 = new Paint(1);
        this.mWashPlus = paint2;
        this.mSurfacePaint = new Paint(1);
        this.mClip = new Path();
        this.mSupported = true;
        this.mStaleCheck = new LiquidGlassPanel$$ExternalSyntheticLambda0(this);
        this.mBackdropRef = new WeakReference<>(viewGroup);
        this.mDensity = f;
        this.mPad = Math.round(PAD_DP * f);
        this.mFrost = GlassMaterial.barFrost(f);
        this.mRim = new GlassMaterial.Rim(f);
        paint.setBlendMode(BlendMode.PLUS);
        paint2.setColor(-1);
        paint2.setBlendMode(BlendMode.PLUS);
        if (Build.VERSION.SDK_INT >= LENS_MIN_SDK) {
            this.mLens = LiquidGlass3DShader.create();
            try {
                this.mHighlightShader = new RuntimeShader(HIGHLIGHT_SHADER);
            } catch (IllegalArgumentException e2) {
                LiquidGlassModule.logErr("interaction shader rejected", e2);
            }
        }
        setTheme(z);
        setWillNotDraw(false);
    }

    void setTheme(boolean z) {
        if (this.mNight != z) {
            this.mCaptured = false;
            this.mChain = null;
        }
        this.mNight = z;
        this.mSurfacePaint.setColor(GlassMaterial.surfaceColor(z));
        invalidate();
    }

    boolean hasLens() {
        return this.mLens != null;
    }

    @Override // android.view.View
    protected void onMeasure(int i, int i2) {
        setMeasuredDimension(View.MeasureSpec.getMode(i) == View.MeasureSpec.EXACTLY ? View.MeasureSpec.getSize(i) : 0, View.MeasureSpec.getMode(i2) == View.MeasureSpec.EXACTLY ? View.MeasureSpec.getSize(i2) : 0);
    }

    @Override // android.view.View
    protected void onSizeChanged(int i, int i2, int i3, int i4) {
        super.onSizeChanged(i, i2, i3, i4);
        this.mClip.reset();
        float fMin = Math.min(i, i2) * 0.5f;
        this.mClip.addRoundRect(0.0f, 0.0f, i, i2, fMin, fMin, Path.Direction.CW);
    }

    @Override // android.view.View
    protected void onDraw(Canvas canvas) {
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }
        this.mCaptured = true;
        ViewGeom.unscaledScreenPos(this, this.mCapturedAt);
        this.mCapturedScale = ViewGeom.cumulativeScale(this);
        drawPanel(canvas, width, height, Math.min(width, height) * 0.5f, this.mNode, this.mCapturedAt, this.mCapturedScale);
    }

    @Override // android.view.View
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        getViewTreeObserver().addOnDrawListener(this.mStaleCheck);
    }

    @Override // android.view.View
    protected void onDetachedFromWindow() {
        getViewTreeObserver().removeOnDrawListener(this.mStaleCheck);
        super.onDetachedFromWindow();
    }

    private boolean backdropStale() {
        ViewGroup viewGroup = this.mBackdropRef.get();
        if (!this.mSupported || viewGroup == null || getWidth() <= 0 || getHeight() <= 0 || !isShown() || getAlpha() == 0.0f || !viewGroup.isShown()) {
            this.mCaptured = false;
            this.mRecapturedLastFrame = false;
            return false;
        }
        boolean dirty = !this.mCaptured || viewGroup.isDirty();
        if (!dirty) {
            ViewGeom.unscaledScreenPos(this, this.mProbe);
            int[] iArr = this.mProbe;
            int[] iArr2 = this.mCapturedAt;
            dirty = iArr[0] != iArr2[0] || iArr[1] != iArr2[1]
                    || Math.abs(ViewGeom.cumulativeScale(this) - this.mCapturedScale) >= 0.05f;
        }
        if (dirty) {
            // Capture now and allow exactly one settle frame after motion stops.
            this.mRecapturedLastFrame = true;
            return true;
        }
        if (this.mRecapturedLastFrame) {
            this.mRecapturedLastFrame = false;
            return true;
        }
        return false;
    }

    private void drawPanel(Canvas canvas, int i, int i2, float f, RenderNode renderNode, int[] iArr, float f2) {
        int diffusion = GlassConfig.glassDiffusion;
        if (diffusion != this.mLastDiffusion) {
            this.mLastDiffusion = diffusion;
            this.mFrost = GlassMaterial.barFrost(this.mDensity);
            this.mChain = null;
            this.mSurfacePaint.setColor(GlassMaterial.surfaceColor(this.mNight));
        }
        boolean drawn3D = false;
        if (this.mSupported && canvas.isHardwareAccelerated()) {
            try {
                drawGlass(canvas, i, i2, f, renderNode, iArr, f2);
                drawn3D = Build.VERSION.SDK_INT >= LENS_MIN_SDK && this.mLens != null;
            } catch (Throwable th) {
                this.mSupported = false;
                HostDiagnostics.record(this, DiagnosticEvent.RENDER);
                LiquidGlassModule.logErr("glass draw failed, flat fallback", th);
            }
        }
        if (!drawn3D) {
            canvas.drawRoundRect(0.0f, 0.0f, i, i2, f, f, this.mSurfacePaint);
            float f3 = LiquidGlassModule.app() == HostApp.WECHAT ? 0.7f : 0.38f;
            GlassMaterial.Rim rim = this.mRim;
            if (this.mNight) {
                f3 = 0.5f;
            }
            rim.draw(canvas, i, i2, f, f3);
        }
        drawInteractiveHighlight(canvas, i, i2);
    }

    private void drawInteractiveHighlight(Canvas canvas, int i, int i2) {
        // Keep the bar background strictly faithful to the sampled backdrop
        // color without additive white wash/bloom when touched.
    }

    private void drawGlass(Canvas canvas, int i, int i2, float f, RenderNode renderNode, int[] iArr, float f2) {
        ViewGroup viewGroup = this.mBackdropRef.get();
        if (viewGroup == null || viewGroup.getWidth() <= 0) {
            return;
        }
        int i3 = this.mPad;
        int i4 = i + (i3 * 2);
        int i5 = i2 + (i3 * 2);
        renderNode.setPosition(0, 0, i4, i5);
        RecordingCanvas recordingCanvasBeginRecording = renderNode.beginRecording(i4, i5);
        try {
            if (Math.abs(f2 - 1.0f) > 0.001f) {
                float f3 = 1.0f / f2;
                recordingCanvasBeginRecording.scale(f3, f3, i4 * 0.5f, i5 * 0.5f);
            }
            boolean z = this.mNight;
            int i6 = iArr[0];
            int i7 = this.mPad;
            Backdrop.draw(recordingCanvasBeginRecording, viewGroup, z, i6 - i7, iArr[1] - i7, i4, i5);
            renderNode.endRecording();
            if (this.mChain == null || this.mChainW != i || this.mChainH != i2) {
                RuntimeShader runtimeShader = this.mLens;
                if (Build.VERSION.SDK_INT >= LENS_MIN_SDK && runtimeShader != null) {
                    float diffusionNorm = GlassConfig.diffusion();
                    this.mChain = LiquidGlass3DShader.buildEffect(
                            runtimeShader,
                            this.mFrost,
                            this.mPad, this.mPad,
                            i, i2, f,
                            Math.min(this.mDensity * 9.5f, f * 0.42f),
                            this.mDensity * 9.5f,
                            0.10f,
                            this.mDensity,
                            diffusionNorm,
                            this.mNight,
                            i * 0.5f, i2 * 0.5f,
                            0.0f);
                } else {
                    this.mChain = this.mFrost;
                }
                this.mChainW = i;
                this.mChainH = i2;
            }
            renderNode.setRenderEffect(this.mChain);
            this.mNodeOutline.setRoundRect(i3, i3, i3 + i, i3 + i2, f);
            renderNode.setOutline(this.mNodeOutline);
            renderNode.setClipToOutline(true);
            canvas.save();
            int i9 = this.mPad;
            canvas.translate(-i9, -i9);
            canvas.drawRenderNode(renderNode);
            canvas.restore();
        } catch (Throwable th) {
            renderNode.endRecording();
            throw th;
        }
    }
}
