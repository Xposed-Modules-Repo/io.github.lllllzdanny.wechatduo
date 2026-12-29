package io.github.liuran001.mmliquidglass;

import android.annotation.TargetApi;
import android.graphics.BlendMode;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RenderEffect;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.os.Build;

/* JADX INFO: loaded from: classes.dex */
final class GlassMaterial {
    private static final float BLUR_DP = 8.0f;
    /** Dynamic low-blur pass driven by GlassConfig.barClarity (0..100). */
    private static final float SATURATION = 1.35f;

    static float barBlurDp() {
        float t = 1.0f - (Math.max(0, Math.min(100, GlassConfig.barClarity)) / 100.0f);
        return 0.4f + (t * t * 3.8f);
    }

    static float kyantBlurDp(int kind, float lum) {
        float t = 1.0f - (Math.max(0, Math.min(100, GlassConfig.barClarity)) / 100.0f);
        if (kind == KyantGlassRenderer.PANEL) {
            float v = Math.max(-1f, Math.min(1f, lum * 2f - 1f));
            float l = v * Math.abs(v);
            float base = 8f + l * (l > 0 ? 8f : 6f);
            return Math.max(0.8f, base * (0.25f + t * 1.15f));
        }
        if (kind == KyantGlassRenderer.BAR) {
            return 0.5f + (t * t * 9.5f);
        }
        return 0.35f + (t * t * 3.5f);
    }

    static int kyantFillColor(int kind, boolean night, float lum) {
        float t = 1.0f - (Math.max(0, Math.min(100, GlassConfig.barClarity)) / 100.0f);
        if (kind == KyantGlassRenderer.BAR) {
            int alpha = night
                    ? Math.round(0x14 + t * (0x88 - 0x14))
                    : Math.round(0x14 + t * (0x8c - 0x14));
            return (alpha << 24) | (night ? 0x121212 : 0xfafafa);
        }
        if (kind == KyantGlassRenderer.PANEL) {
            int alpha = Math.round(0x12 + t * (0x68 - 0x12));
            return (alpha << 24) | (lum > 0.5f ? 0xffffff : 0x121212);
        }
        int alpha = night
                ? Math.round(0x18 + t * (0x9a - 0x18))
                : Math.round(0x16 + t * (0x92 - 0x16));
        return (alpha << 24) | (night ? 0x121212 : 0xfafafa);
    }

    static float menuBlurDp() {
        float t = 1.0f - (Math.max(0, Math.min(100, GlassConfig.barClarity)) / 100.0f);
        return 0.6f + (t * t * 5.0f);
    }

    static int[] menuColors(boolean dark) {
        float t = 1.0f - (Math.max(0, Math.min(100, GlassConfig.barClarity)) / 100.0f);
        if (dark) {
            int top = Math.round(0x28 + t * (0xb4 - 0x28));
            int bottom = Math.round(0x20 + t * (0xa0 - 0x20));
            return new int[]{(top << 24) | 0x24262b, (bottom << 24) | 0x181a1f};
        }
        int top = Math.round(0x22 + t * (0xa8 - 0x22));
        int bottom = Math.round(0x18 + t * (0x94 - 0x18));
        return new int[]{(top << 24) | 0xffffff, (bottom << 24) | 0xf2f5fa};
    }

    static int surfaceColor(boolean z) {
        float t = 1.0f - (Math.max(0, Math.min(100, GlassConfig.barClarity)) / 100.0f);
        int alpha = z
                ? Math.round(0x12 + t * (0x74 - 0x12))
                : Math.round(0x10 + t * (0x84 - 0x10));
        return (alpha << 24) | (z ? 0x141618 : 0xffffff);
    }

    private GlassMaterial() {
    }

    @TargetApi(31)
    static RenderEffect frost(float f) {
        return frost(f, BLUR_DP);
    }

    @TargetApi(31)
    static RenderEffect barFrost(float f) {
        return frost(f, barBlurDp());
    }

    @TargetApi(31)
    static RenderEffect frost(float f, float blurDp) {
        ColorMatrix colorMatrix = new ColorMatrix();
        colorMatrix.setSaturation(SATURATION);
        RenderEffect renderEffectCreateColorFilterEffect = RenderEffect.createColorFilterEffect(new ColorMatrixColorFilter(colorMatrix));
        float f2 = f * blurDp;
        return RenderEffect.createBlurEffect(f2, f2, renderEffectCreateColorFilterEffect, Shader.TileMode.CLAMP);
    }

    // Used by the API 31+ panel and composer paths.
    @TargetApi(31)
    static final class Rim {
        private static final String SOURCE = "uniform float2 size;\nhalf4 main(float2 coord) {\n    float2 halfSize = size * 0.5;\n    float2 p = coord - halfSize;\n    float radius = min(halfSize.x, halfSize.y);\n    float2 axis = halfSize - float2(radius);\n    float2 normal = p - clamp(p, -axis, axis);\n    normal *= inversesqrt(max(dot(normal, normal), 0.0001));\n    half light = half(abs(dot(normal, float2(0.707107, 0.707107))));\n    return half4(light);\n}\n";
        private int height;
        private final float inset;
        private final Paint paint;
        private final RuntimeShader shader;
        private int width;

        Rim(float f) {
            RuntimeShader runtimeShader;
            Paint paint = new Paint(1);
            this.paint = paint;
            float f2 = f * 0.25f;
            this.inset = f2;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(f2 * 2.0f);
            paint.setBlendMode(BlendMode.PLUS);
            if (Build.VERSION.SDK_INT >= 33) {
                try {
                    runtimeShader = new RuntimeShader(SOURCE);
                } catch (IllegalArgumentException e) {
                    LiquidGlassModule.logErr("rim shader rejected", e);
                    runtimeShader = null;
                }
            } else {
                runtimeShader = null;
            }
            this.shader = runtimeShader;
        }

        void draw(Canvas canvas, int i, int i2, float f, float f2) {
            if (f <= this.inset || f2 <= 0.0f) {
                return;
            }
            if (i != this.width || i2 != this.height) {
                this.width = i;
                this.height = i2;
                RuntimeShader runtimeShader = this.shader;
                if (Build.VERSION.SDK_INT >= 33 && runtimeShader != null) {
                    runtimeShader.setFloatUniform("size", i, i2);
                    this.paint.setShader(this.shader);
                } else {
                    this.paint.setShader(new LinearGradient(0.0f, 0.0f, i, i2, new int[]{-1, 1442840575, -1}, (float[]) null, Shader.TileMode.CLAMP));
                }
            }
            this.paint.setAlpha(Math.round(f2 * 255.0f));
            float f3 = this.inset;
            float f4 = f - f3;
            canvas.drawRoundRect(f3, f3, i - f3, i2 - f3, f4, f4, this.paint);
        }
    }
}
