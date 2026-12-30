package io.github.liuran001.mmliquidglass;

import android.annotation.TargetApi;
import android.graphics.*;
import android.os.Build;

// The source is recorded
// before any glass or icons, so adjacent controls never sample each other.
final class KyantGlassRenderer {
    static final int BUTTON = 0, BAR = 1, PANEL = 2, HEADER_BUTTON = 3;
    private final float dp;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clip = new Path();
    private final ComposerContour contour = new ComposerContour();
    private final float[] corners = new float[8];
    private final Surface[] surfaces = new Surface[7];
    private Paint shadowLight;
    private Paint shadowDark;
    private Paint contactLight;
    private Paint contactDark;
    private Paint headerShadowMask;
    private final boolean inlineShadow;
    private boolean failed;

    KyantGlassRenderer(float dp) {
        this(dp, true);
    }

    KyantGlassRenderer(float dp, boolean inlineShadow) {
        this.inlineShadow = inlineShadow;
        this.dp = dp;
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(Math.max(1f, dp));
    }

    void addControl(int slot, RectF rect, float radius, float[] light, GlassButtonInteraction fx) {
        contour.add(slot, rect, radius, light, fx.glowAmount(), fx.dragReach(dp));
    }

    void drawComposer(Canvas canvas, RenderNode raw, int pad, ComposerMorph motion, boolean night) {
        float left = motion.toggleNeckDp() * dp, right = motion.neckDp() * dp;
        for (int i = contour.take(); i < ComposerContour.COUNT; i = contour.take()) {
            int hot = contour.build(i, left, right);
            int kind = i == 0 ? BAR : BUTTON;
            if (contour.path.isEmpty()) {
                draw(canvas, i, kind, raw, pad, contour.rect[i], contour.radius[i], night, 0f,
                        contour.light[i], contour.glow[i]);
            } else {
                drawSurface(canvas, i, kind, raw, pad, contour.bounds, 0f, night, 0f,
                        contour.light[hot], contour.glow[hot], contour.path);
            }
        }
    }

    void draw(Canvas canvas, int slot, int kind, RenderNode raw, int pad, RectF rect,
              float radius, boolean night, float luminance, float[] light, float glow) {
        if (rect.width() < 1 || rect.height() < 1) return;
        float w = rect.width(), h = rect.height();
        float r = Math.min(radius, Math.min(w,h) * .5f);
        clip.rewind();
        if (kind == PANEL) {
            corners[0] = corners[1] = corners[2] = corners[3] = r;
            clip.addRoundRect(0, 0, w, h, corners, Path.Direction.CW);
        } else {
            clip.addRoundRect(0, 0, w, h, r, r, Path.Direction.CW);
        }
        drawSurface(canvas, slot, kind, raw, pad, rect, kind == BAR && r == h * .5f ? 0f : r,
                night, luminance, light, glow, clip);
    }

    private void drawSurface(Canvas canvas, int slot, int kind, RenderNode raw, int pad,
                             RectF rect, float r, boolean night, float luminance,
                             float[] light, float glow, Path outline) {
        float w = rect.width(), h = rect.height();
        int save = canvas.save();
        try {
            canvas.translate(rect.left, rect.top);
            Surface surface = null;
            if (!failed && Build.VERSION.SDK_INT >= 31 && raw != null && canvas.isHardwareAccelerated()) {
                try {
                    if (inlineShadow && kind != PANEL) {
                        Paint sp = outerShadowPaint(night);
                        Paint cp = contactShadowPaint(night);
                        if (kind == HEADER_BUTTON) {
                            drawHeaderShadow(canvas, outline, rect, sp);
                            drawHeaderShadow(canvas, outline, rect, cp);
                        } else {
                            canvas.drawPath(outline, sp);
                            canvas.drawPath(outline, cp);
                        }
                    }
                    Surface s = surfaces[slot];
                    if (s == null || s.kind != kind || ((kind == BAR || kind == PANEL) && s.radius != r)) {
                        s = surfaces[slot] = new Surface(dp, kind, r);
                    }
                    boolean useHardwareOutline = s.uses3D && outline == clip;
                    if (!useHardwareOutline) {
                        canvas.clipPath(outline);
                    }
                    s.draw(canvas, raw, pad, rect, luminance, night, light, glow, useHardwareOutline);
                    surface = s;
                } catch (RuntimeException | LinkageError e) {
                    failed = true;
                    LiquidGlassModule.logErr("Kyant Backdrop unavailable", e);
                }
            }
            if (surface == null) canvas.clipPath(outline);
            if (surface != null && surface.uses3D) {
                return;
            }
            int color;
            if (surface == null) color = night ? 0xd5303034 : 0xc8fafafa;
            else color = GlassMaterial.kyantFillColor(kind, night, luminance);
            fill.setColor(color);
            canvas.drawRect(0, 0, w, h, fill);
            if (glow > .001f && light != null) {
                fill.setShader(new RadialGradient(light[0]-rect.left, light[1]-rect.top,
                        Math.min(Math.max(w,h), 72f * dp), 0x55ffffff, 0x00ffffff, Shader.TileMode.CLAMP));
                fill.setAlpha(Math.round(255 * glow));
                canvas.drawRect(0, 0, w, h, fill);
                fill.setShader(null);
            }
            rim.setShader(surface == null ? null : surface.highlight);
            rim.setColor(surface != null && surface.highlight != null ? 0x80ffffff : 0x36ffffff);
            if (kind == PANEL) canvas.clipRect(0, 0, w, r);
            canvas.drawPath(outline, rim);
        } finally {
            canvas.restoreToCount(save);
        }
    }

    private Paint outerShadowPaint(boolean night) {
        if (night) {
            if (shadowDark == null) {
                shadowDark = new Paint(Paint.ANTI_ALIAS_FLAG);
                shadowDark.setStyle(Paint.Style.FILL);
                shadowDark.setColor(0x45000000);
                shadowDark.setMaskFilter(new BlurMaskFilter(9f * dp, BlurMaskFilter.Blur.OUTER));
            }
            return shadowDark;
        }
        if (shadowLight == null) {
            shadowLight = new Paint(Paint.ANTI_ALIAS_FLAG);
            shadowLight.setStyle(Paint.Style.FILL);
            shadowLight.setColor(0x22000000);
            shadowLight.setMaskFilter(new BlurMaskFilter(11f * dp, BlurMaskFilter.Blur.OUTER));
        }
        return shadowLight;
    }

    private Paint contactShadowPaint(boolean night) {
        if (night) {
            if (contactDark == null) {
                contactDark = new Paint(Paint.ANTI_ALIAS_FLAG);
                contactDark.setStyle(Paint.Style.FILL);
                contactDark.setColor(0x2E000000);
                contactDark.setMaskFilter(new BlurMaskFilter(2.2f * dp, BlurMaskFilter.Blur.OUTER));
            }
            return contactDark;
        }
        if (contactLight == null) {
            contactLight = new Paint(Paint.ANTI_ALIAS_FLAG);
            contactLight.setStyle(Paint.Style.FILL);
            contactLight.setColor(0x1E000000);
            contactLight.setMaskFilter(new BlurMaskFilter(2.2f * dp, BlurMaskFilter.Blur.OUTER));
        }
        return contactLight;
    }

    // Fade in only the outside shadow below the button's top edge. The status
    // strip ends at toolbar y=0, even while the pressed glass moves upwards.
    @androidx.annotation.RequiresApi(31)
    private void drawHeaderShadow(Canvas canvas, Path outline, RectF rect, Paint sp) {
        if (headerShadowMask == null) {
            headerShadowMask = new Paint();
            headerShadowMask.setBlendMode(BlendMode.DST_IN);
            headerShadowMask.setShader(new LinearGradient(0, 0, 0, 16f * dp,
                    Color.TRANSPARENT, Color.BLACK, Shader.TileMode.CLAMP));
        }
        float top = Math.max(0f, -rect.top);
        float pad = 24f * dp;
        float right = rect.width() + pad, bottom = rect.height() + pad;
        int layer = canvas.saveLayer(-pad, top, right, bottom, null);
        try {
            canvas.clipRect(-pad, top, right, bottom);
            canvas.drawPath(outline, sp);
            canvas.translate(0, top);
            canvas.drawRect(-pad, 0, right, bottom - top, headerShadowMask);
        } finally {
            canvas.restoreToCount(layer);
        }
    }

    @TargetApi(31)
    private static final class Surface {
        final RenderNode layer = new RenderNode("Kyant Backdrop");
        final Outline nodeOutline = new Outline();
        final KyantLens lens;
        final RuntimeShader shader3D;
        final boolean uses3D;
        final float dp;
        final float radius;
        final int kind;
        Shader highlight;
        float lastLum = -1f;
        float lastGlow = -1f;
        float lastTouchX = -1f;
        float lastTouchY = -1f;
        int lastDiffusion = -1;
        boolean lastNight;
        Surface(float dp, int kind, float radius) {
            this.dp = dp;
            this.kind = kind;
            this.radius = radius;
            lens = new KyantLens(dp, kind, radius);
            if (Build.VERSION.SDK_INT >= 33 && kind != PANEL) {
                shader3D = LiquidGlass3DShader.create();
            } else {
                shader3D = null;
            }
            uses3D = shader3D != null;
        }

        void draw(Canvas canvas, RenderNode source, int pad, RectF rect, float lum,
                  boolean night, float[] light, float glow, boolean useHardwareOutline) {
            int w = (int) Math.ceil(rect.width()), h = (int) Math.ceil(rect.height());
            int diffusion = GlassConfig.glassDiffusion;
            if (uses3D && Build.VERSION.SDK_INT >= 33) {
                float tx = light != null ? (light[0] - rect.left) : w * 0.5f;
                float ty = light != null ? (light[1] - rect.top) : h * 0.5f;
                boolean touchMoved = glow > 0.001f && (Math.abs(lastTouchX - tx) > 0.5f || Math.abs(lastTouchY - ty) > 0.5f);
                if (layer.getWidth() != w || layer.getHeight() != h || lastDiffusion != diffusion
                        || lastNight != night || Math.abs(lastGlow - glow) > 0.001f || touchMoved) {
                    layer.setPosition(0, 0, w, h);
                    float diffusionNorm = GlassConfig.diffusion();
                    float blurDp = GlassMaterial.kyantBlurDp(kind, lum);
                    RenderEffect pre = GlassMaterial.frost(dp, blurDp);
                    float r = radius > 0f ? radius : Math.min(w, h) * 0.5f;
                    if (useHardwareOutline) {
                        nodeOutline.setRoundRect(0, 0, w, h, r);
                        layer.setOutline(nodeOutline);
                        layer.setClipToOutline(true);
                    } else {
                        layer.setClipToOutline(false);
                    }
                    float bevel = Math.min((kind == BAR ? 9.5f : 9f) * dp, Math.min(w, h) * 0.42f);
                    float refract = (kind == BAR ? 9.5f : 9f) * dp;
                    layer.setRenderEffect(LiquidGlass3DShader.buildEffect(
                            shader3D, pre, 0f, 0f, w, h, r, bevel, refract,
                            0.10f, dp, diffusionNorm, night, tx, ty, glow));
                    lastDiffusion = diffusion;
                    lastNight = night;
                    lastGlow = glow;
                    lastTouchX = tx;
                    lastTouchY = ty;
                }
            } else if (layer.getWidth() != w || layer.getHeight() != h || lastDiffusion != diffusion ||
                    (kind == PANEL && Math.abs(lastLum - lum) > .02f)) {
                layer.setPosition(0, 0, w, h);
                highlight = lens.configure(canvas, layer, w, h, lum);
                lastLum = lum;
                lastDiffusion = diffusion;
            }
            RecordingCanvas rc = layer.beginRecording(w,h);
            try {
                rc.translate(-pad - rect.left, -pad - rect.top);
                rc.drawRenderNode(source);
            } finally {
                layer.endRecording();
            }
            canvas.drawRenderNode(layer);
        }
    }
}
