package io.github.liuran001.mmliquidglass;

import android.annotation.TargetApi;
import android.graphics.RenderEffect;
import android.graphics.RuntimeShader;

/**
 * Single-pass 3D optical AGSL Liquid Glass shader (Android 13+ / API 33+):
 * - Circular-arc perimeter refraction (AM++ nativeGlassDisplacement)
 * - Luminous daytime Regular Glass face & dark roll-off (AM++ NavigationMaterialRenderer)
 * - Diffusion-driven frosted fill (0..1, default 0.5)
 * - Soft +8dp Gaussian inner depth shadow for daytime 3D floating volume
 * - Smooth, zero-aliasing 360-degree continuous iOS rim highlight (consistent across idle/press/release)
 * - Gentle internal touch glow + OLED anti-banding dither
 */
@TargetApi(33)
final class LiquidGlass3DShader {
    static final String SOURCE =
            "uniform shader uBackdrop;\n" +
            "uniform float2 uOffset;\n" +
            "uniform float2 uSize;\n" +
            "uniform float  uCornerRadius;\n" +
            "uniform float  uBevelWidth;\n" +
            "uniform float  uRefractPower;\n" +
            "uniform float  uDispersion;\n" +
            "uniform float  uDensity;\n" +
            "uniform float  uDiffusion;\n" +
            "uniform float  uIsDarkTheme;\n" +
            "uniform float2 uTouchPos;\n" +
            "uniform float  uPress;\n" +
            "\n" +
            "float hash12(float2 p) {\n" +
            "    float3 p3 = fract(float3(p.xyx) * 0.1031);\n" +
            "    p3 += dot(p3, p3.yzx + 33.33);\n" +
            "    return fract((p3.x + p3.y) * p3.z);\n" +
            "}\n" +
            "\n" +
            "float3 glassField(float2 p, float2 halfSize, float r) {\n" +
            "    float2 b = halfSize - float2(r);\n" +
            "    float2 q = abs(p) - b;\n" +
            "    float2 qMax = max(q, float2(0.0));\n" +
            "    float qLen = length(qMax);\n" +
            "    float d = qLen + min(max(q.x, q.y), 0.0) - r;\n" +
            "    float2 sgn = float2(p.x >= 0.0 ? 1.0 : -1.0, p.y >= 0.0 ? 1.0 : -1.0);\n" +
            "    float2 n2d;\n" +
            "    if (qLen > 1e-4) {\n" +
            "        n2d = (qMax / qLen) * sgn;\n" +
            "    } else if (q.x > q.y) {\n" +
            "        n2d = float2(sgn.x, 0.0);\n" +
            "    } else {\n" +
            "        n2d = float2(0.0, sgn.y);\n" +
            "    }\n" +
            "    return float3(d, n2d.x, n2d.y);\n" +
            "}\n" +
            "\n" +
            "float nativeGaussianTail(float value) {\n" +
            "    float x = clamp(value, -2.0, 2.0);\n" +
            "    float q = x * x;\n" +
            "    return (((0.00295448 * q - 0.03445430) * q + 0.168213) * q - 0.560546) * x + 0.5;\n" +
            "}\n" +
            "\n" +
            "float nativeGlassDisplacement(float signedDistance, float inverseHeight, float signedAmount) {\n" +
            "    float u = clamp(-signedDistance * inverseHeight, 0.0, 1.0);\n" +
            "    return signedAmount * (1.0 - clamp(sqrt(u * (2.0 - u)), 0.0, 1.0));\n" +
            "}\n" +
            "\n" +
            "half4 main(float2 fragCoord) {\n" +
            "    float2 local = fragCoord - uOffset;\n" +
            "    float2 halfSize = uSize * 0.5;\n" +
            "    float2 p = local - halfSize;\n" +
            "    float r = min(uCornerRadius, min(halfSize.x, halfSize.y));\n" +
            "    float dp = max(uDensity, 1.0);\n" +
            "\n" +
            "    float3 field = glassField(p, halfSize, r);\n" +
            "    float d = field.x;\n" +
            "    float2 n2d = field.yz;\n" +
            "    float shapeAlpha = 1.0 - smoothstep(-0.85, 0.85, d);\n" +
            "    if (shapeAlpha <= 0.001) return half4(0.0);\n" +
            "\n" +
            "    float distToEdge = max(-d, 0.0);\n" +
            "\n" +
            "    // A. Continuous smooth circular-arc perimeter refraction (zero 1dp edge discontinuity)\n" +
            "    float extent = min(uSize.x, uSize.y) / dp;\n" +
            "    float innerH = min(extent * 0.25, 20.0) * dp;\n" +
            "    float innerA = min(uRefractPower * 1.45, min(extent * 0.42, 32.0) * dp);\n" +
            "    float disp = nativeGlassDisplacement(d, 1.0 / max(innerH, 1.0), -innerA);\n" +
            "    float2 toTouch = local - uTouchPos;\n" +
            "    float touchDist = length(toTouch);\n" +
            "    float bulgeMask = exp(-touchDist * touchDist / max(max(halfSize.x, halfSize.y) * 260.0, 1.0)) * uPress;\n" +
            "    float2 baseOffset = n2d * disp - toTouch * (0.06 * bulgeMask);\n" +
            "    float2 dispDelta = n2d * (abs(disp) * uDispersion * 0.45);\n" +
            "\n" +
            "    float3 innerColor = float3(\n" +
            "        uBackdrop.eval(fragCoord + baseOffset + dispDelta).r,\n" +
            "        uBackdrop.eval(fragCoord + baseOffset).g,\n" +
            "        uBackdrop.eval(fragCoord + baseOffset - dispDelta).b\n" +
            "    );\n" +
            "\n" +
            "    // B. Apple SDR Regular Glass Material Face (AM++ NavigationMaterialRenderer)\n" +
            "    float lower = clamp(2.0 * uDiffusion, 0.0, 1.0);\n" +
            "    float upper = clamp(2.0 * (uDiffusion - 0.5), 0.0, 1.0);\n" +
            "    float luma = dot(innerColor, float3(0.2126, 0.7152, 0.0722));\n" +
            "    float3 color;\n" +
            "    if (uIsDarkTheme > 0.5) {\n" +
            "        float rollOff = 0.42;\n" +
            "        float gain = clamp(1.0 - luma * rollOff, 0.0, 1.0);\n" +
            "        float3 darkC = mix(float3(luma * gain), innerColor * gain, 1.0 + 0.3 * (1.0 - gain));\n" +
            "        float dl = dot(darkC, float3(0.2126, 0.7152, 0.0722));\n" +
            "        color = (dl * (1.088 - 0.088) + 0.088) + (darkC - dl) * 1.30;\n" +
            "        float fillA = 0.46 * upper;\n" +
            "        color = mix(color, float3(0.088), fillA);\n" +
            "    } else {\n" +
            "        color = (luma * (1.03 - 0.40) + 0.40) + (innerColor - luma) * 1.20;\n" +
            "        float fillA = uDiffusion < 0.5 ? (0.20 * lower) : (0.20 + 0.30 * upper);\n" +
            "        color = mix(color, float3(1.0), fillA);\n" +
            "    }\n" +
            "\n" +
            "    // C. Pure Silky Optical Glass Highlight (zero dark edge pixels inside shader -> zero aliasing/grain)\n" +
            "    // Shadow silhouette is rendered smoothly behind the glass capsule; shader handles only\n" +
            "    // wide-feathered, C-infinity smooth luminous top/bottom specular glass reflection.\n" +
            "    float outerLip  = 1.0 - smoothstep(0.0, 2.80 * dp, distToEdge);\n" +
            "    float innerGlow = 1.0 - smoothstep(0.0, 6.00 * dp, distToEdge);\n" +
            "    float ny2 = n2d.y * n2d.y;\n" +
            "\n" +
            "    float lightRim  = ny2 * 0.56 * outerLip + ny2 * 0.08 * innerGlow;\n" +
            "    float darkRim   = (0.04 + ny2 * 0.36) * outerLip + (0.015 + ny2 * 0.06) * innerGlow;\n" +
            "\n" +
            "    float totalSpec = mix(lightRim, darkRim, uIsDarkTheme);\n" +
            "    float3 glintColor = mix(float3(1.0), clamp(innerColor * 1.25 + float3(0.45), float3(0.0), float3(1.10)), 0.15);\n" +
            "    float3 specAdd = clamp(glintColor * totalSpec, float3(0.0), float3(mix(0.88, 0.72, uIsDarkTheme)));\n" +
            "    color = float3(1.0) - (float3(1.0) - color) * (float3(1.0) - specAdd);\n" +
            "\n" +
            "    // E. Subtle internal touch illumination (does not alter rim polarity or brightness)\n" +
            "    if (uPress > 0.001) {\n" +
            "        float glowR = max(min(uSize.x, uSize.y) * 0.75, 48.0 * dp);\n" +
            "        float innerTouch = exp(-touchDist * touchDist / max(glowR * glowR * 0.65, 1.0)) * uPress;\n" +
            "        float3 touchTint = mix(float3(1.0), clamp(innerColor * 1.15 + float3(0.35), 0.0, 1.0), 0.25);\n" +
            "        color = mix(color, clamp(color + touchTint * 0.16, 0.0, 1.0), innerTouch * mix(0.35, 0.55, uIsDarkTheme));\n" +
            "    }\n" +
            "\n" +
            "    float dither = (hash12(fragCoord) - 0.5) / 255.0;\n" +
            "    color = clamp(color + float3(dither), float3(0.0), float3(1.0));\n" +
            "    return half4(half3(color) * half(shapeAlpha), half(shapeAlpha));\n" +
            "}\n";

    private LiquidGlass3DShader() {}

    static RuntimeShader create() {
        try {
            return new RuntimeShader(SOURCE);
        } catch (IllegalArgumentException e) {
            LiquidGlassModule.logErr("LiquidGlass3DShader rejected", e);
            return null;
        }
    }

    static RenderEffect buildEffect(
            RuntimeShader shader,
            RenderEffect preEffect,
            float offsetX, float offsetY,
            float width, float height,
            float cornerRadius,
            float bevelPx,
            float refractPx,
            float dispersion,
            float density,
            float diffusion,
            boolean dark,
            float touchX, float touchY,
            float press) {
        shader.setFloatUniform("uOffset", offsetX, offsetY);
        shader.setFloatUniform("uSize", width, height);
        shader.setFloatUniform("uCornerRadius", cornerRadius);
        shader.setFloatUniform("uBevelWidth", bevelPx);
        shader.setFloatUniform("uRefractPower", refractPx);
        shader.setFloatUniform("uDispersion", dispersion);
        shader.setFloatUniform("uDensity", density);
        shader.setFloatUniform("uDiffusion", Math.max(0.0f, Math.min(1.0f, diffusion)));
        shader.setFloatUniform("uIsDarkTheme", dark ? 1.0f : 0.0f);
        shader.setFloatUniform("uTouchPos", touchX, touchY);
        shader.setFloatUniform("uPress", press);
        RenderEffect glassEffect = RenderEffect.createRuntimeShaderEffect(shader, "uBackdrop");
        return preEffect != null ? RenderEffect.createChainEffect(glassEffect, preEffect) : glassEffect;
    }
}
