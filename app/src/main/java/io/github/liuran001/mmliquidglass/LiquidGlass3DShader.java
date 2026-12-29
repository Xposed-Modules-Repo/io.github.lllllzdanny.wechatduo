package io.github.liuran001.mmliquidglass;

import android.annotation.TargetApi;
import android.graphics.RenderEffect;
import android.graphics.RuntimeShader;

/**
 * Single-pass 3D optical AGSL Liquid Glass shader (Android 13+ / API 33+).
 * Features analytic 3D bevel normals, Fresnel reflection, RGB chromatic dispersion,
 * dual-lobe specular, bgLuma-adaptive iOS sandwich edge, 3D touch caustics, and dithering.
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
            "uniform float  uTintAmount;\n" +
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
            "half4 main(float2 fragCoord) {\n" +
            "    float2 local = fragCoord - uOffset;\n" +
            "    float2 halfSize = uSize * 0.5;\n" +
            "    float2 p = local - halfSize;\n" +
            "    float r = min(uCornerRadius, min(halfSize.x, halfSize.y));\n" +
            "\n" +
            "    // Analytic rounded-box SDF and outward 2D normal\n" +
            "    float2 b = halfSize - float2(r);\n" +
            "    float2 q = abs(p) - b;\n" +
            "    float2 qMax = max(q, float2(0.0));\n" +
            "    float qLen = length(qMax);\n" +
            "    float d = qLen + min(max(q.x, q.y), 0.0) - r;\n" +
            "\n" +
            "    float shapeAlpha = 1.0 - smoothstep(-0.75, 0.75, d);\n" +
            "    if (shapeAlpha <= 0.001) return half4(0.0);\n" +
            "\n" +
            "    float2 sgn = float2(p.x >= 0.0 ? 1.0 : -1.0, p.y >= 0.0 ? 1.0 : -1.0);\n" +
            "    float2 n2d;\n" +
            "    if (qLen > 1e-4) {\n" +
            "        n2d = (qMax / qLen) * sgn;\n" +
            "    } else if (q.x > q.y) {\n" +
            "        n2d = float2(sgn.x, 0.0);\n" +
            "    } else {\n" +
            "        n2d = float2(0.0, sgn.y);\n" +
            "    }\n" +
            "\n" +
            "    float distToEdge = max(-d, 0.0);\n" +
            "    float effectiveBevel = min(uBevelWidth, min(halfSize.x, halfSize.y) * 0.42);\n" +
            "    float bevelT = clamp(distToEdge / max(effectiveBevel, 1.0), 0.0, 1.0);\n" +
            "\n" +
            "    // A. Sleek 3D bevel normal (flat crisp center, smooth curved rim)\n" +
            "    float rimCurve = 1.0 - bevelT;\n" +
            "    float nz = sqrt(max(1.0 - rimCurve * rimCurve * 0.85, 0.10));\n" +
            "    float3 N = normalize(float3(n2d * rimCurve, nz));\n" +
            "    float fresnel = pow(1.0 - clamp(N.z, 0.0, 1.0), 2.4);\n" +
            "\n" +
            "    // B. Refined edge-only lens refraction (no fish-eye center distortion)\n" +
            "    float2 toTouch = local - uTouchPos;\n" +
            "    float touchDist = length(toTouch);\n" +
            "    float bulgeMask = exp(-touchDist * touchDist / max(max(halfSize.x, halfSize.y) * 260.0, 1.0)) * uPress;\n" +
            "    float2 bulgeOffset = -toTouch * (0.10 * bulgeMask);\n" +
            "\n" +
            "    float refractScale = pow(rimCurve, 2.2) * uRefractPower * (1.0 - 0.30 * uTintAmount);\n" +
            "    float2 baseOffset = -n2d * refractScale + bulgeOffset;\n" +
            "    float2 dispDelta = n2d * (refractScale * uDispersion);\n" +
            "\n" +
            "    half rSample = uBackdrop.eval(fragCoord + baseOffset + dispDelta).r;\n" +
            "    half gSample = uBackdrop.eval(fragCoord + baseOffset).g;\n" +
            "    half bSample = uBackdrop.eval(fragCoord + baseOffset - dispDelta).b;\n" +
            "    half3 refracted = half3(rSample, gSample, bSample);\n" +
            "\n" +
            "    // C. Unified translucent glass body (single clean slab, no concentric rings)\n" +
            "    half3 lightWash = half3(0.985, 0.99, 1.00);\n" +
            "    half3 darkWash  = half3(0.13, 0.135, 0.15);\n" +
            "    half3 washColor = mix(lightWash, darkWash, half(uIsDarkTheme));\n" +
            "    float lightAlpha = mix(0.22, 0.78, uTintAmount);\n" +
            "    float darkAlpha  = mix(0.24, 0.72, uTintAmount);\n" +
            "    float baseWashAlpha = mix(lightAlpha, darkAlpha, uIsDarkTheme);\n" +
            "    half3 color = mix(refracted, washColor, half(baseWashAlpha));\n" +
            "\n" +
            "    // D. Refined iOS 26/27 continuous 360-degree Liquid Glass rim\n" +
            "    // Delicate 1.15dp crisp lip + soft 4.8dp inner bevel shoulder.\n" +
            "    // Gradually dims from top/bottom around the corners to soft-lit sides (never pitch black).\n" +
            "    float dp = max(uDensity, 1.0);\n" +
            "    float outerLip  = 1.0 - smoothstep(0.0, 1.15 * dp, distToEdge);\n" +
            "    float innerGlow = 1.0 - smoothstep(0.0, 4.80 * dp, distToEdge);\n" +
            "\n" +
            "    float topGrad  = pow(max(-n2d.y, 0.0), 1.25);\n" +
            "    float botGrad  = pow(max( n2d.y, 0.0), 1.35);\n" +
            "    float tlKiss   = pow(max(-(n2d.x * 0.45 + n2d.y * 0.893), 0.0), 2.0);\n" +
            "    float brKiss   = pow(max( (n2d.x * 0.45 + n2d.y * 0.893), 0.0), 2.2);\n" +
            "    float sideGrad = pow(abs(n2d.x), 1.6);\n" +
            "\n" +
            "    // Gentle gradual side shade (dims smoothly without cutting to pitch black)\n" +
            "    float sideShade = sideGrad * innerGlow * mix(0.08, 0.12, uIsDarkTheme);\n" +
            "    color *= half(1.0 - sideShade);\n" +
            "\n" +
            "    // Continuous rim highlight + soft inner glass shoulder\n" +
            "    float lightRim  = (0.26 + topGrad * 0.62 + botGrad * 0.44 + tlKiss * 0.08) * outerLip;\n" +
            "    float lightDome = topGrad * 0.10 * innerGlow;\n" +
            "    float darkRim   = (0.14 + topGrad * 0.28 + botGrad * 0.22 + tlKiss * 0.08 + brKiss * 0.05) * outerLip;\n" +
            "    float darkDome  = (0.02 + topGrad * 0.07 + botGrad * 0.04) * innerGlow;\n" +
            "\n" +
            "    float totalSpec = mix(lightRim + lightDome, darkRim + darkDome, uIsDarkTheme) * (1.0 + 0.18 * uPress);\n" +
            "    half3 glintColor = mix(half3(1.0), clamp(refracted * 1.25 + half3(0.45), half3(0.0), half3(1.10)), half(0.18));\n" +
            "    half3 specAdd = clamp(glintColor * half(totalSpec), half3(0.0), half3(mix(0.90, 0.72, uIsDarkTheme)));\n" +
            "    color = half3(1.0) - (half3(1.0) - color) * (half3(1.0) - specAdd);\n" +
            "\n" +
            "    // E. Interactive 3D touch caustics\n" +
            "    if (uPress > 0.001) {\n" +
            "        float innerTouch = exp(-touchDist / max(max(halfSize.x, halfSize.y) * 0.85, 1.0)) * uPress;\n" +
            "        float3 L_touch = normalize(float3(uTouchPos - local, 28.0));\n" +
            "        float edgeCaustic = pow(max(dot(N, L_touch), 0.0), 5.0) * outerLip * uPress;\n" +
            "        half3 touchTint = mix(half3(1.0), refracted * 1.2 + half3(0.35), half(0.30));\n" +
            "        color += touchTint * half(innerTouch * 0.14 + edgeCaustic * 0.40);\n" +
            "    }\n" +
            "\n" +
            "    float dither = (hash12(fragCoord) - 0.5) / 255.0;\n" +
            "    color = clamp(color + half3(dither), half3(0.0), half3(1.0));\n" +
            "\n" +
            "    return half4(color * half(shapeAlpha), half(shapeAlpha));\n" +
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
            float tintAmount,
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
        shader.setFloatUniform("uTintAmount", tintAmount);
        shader.setFloatUniform("uIsDarkTheme", dark ? 1.0f : 0.0f);
        shader.setFloatUniform("uTouchPos", touchX, touchY);
        shader.setFloatUniform("uPress", press);
        RenderEffect glassEffect = RenderEffect.createRuntimeShaderEffect(shader, "uBackdrop");
        return preEffect != null ? RenderEffect.createChainEffect(glassEffect, preEffect) : glassEffect;
    }
}
