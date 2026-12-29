package io.github.liuran001.mmliquidglass

import android.annotation.TargetApi
import android.graphics.Canvas
import android.graphics.RenderNode
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.shape.RoundedCornerShape
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.highlight.HighlightStyle
import com.kyant.shapes.Capsule
import com.kyant.backdrop.shadow.Shadow
import kotlin.math.abs

// Backdrop catalog 28df770f: LiquidButton, LiquidBottomTabs and AdaptiveLuminanceGlassContent.
@TargetApi(31)
internal class KyantLens(dp: Float, private val kind: Int, radius: Float) {
    private val density = Density(dp)
    private val drawScope = CanvasDrawScope()
    private val scope = KyantScope(when (kind) {
        KyantGlassRenderer.PANEL -> RoundedCornerShape(radius, radius, 0f, 0f)
        KyantGlassRenderer.BAR -> if (radius > 0f) RoundedCornerShape(radius) else Capsule()
        else -> Capsule()
    })

    companion object {
        @JvmStatic fun shadowPaint(dp: Float): android.graphics.Paint {
            val shadow = Shadow.Default
            return android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                // Use white fill under clipOutPath so AA fringe never bleeds
                // a dark cut line along the top/left edge of light buttons.
                color = android.graphics.Color.WHITE
                setShadowLayer(shadow.radius.value * dp, shadow.offset.x.value * dp,
                    shadow.offset.y.value * dp, shadow.color.toArgb())
            }
        }
    }

    fun configure(canvas: Canvas, layer: RenderNode, w: Int, h: Int, lum: Float): android.graphics.Shader? {
        var highlight: android.graphics.Shader? = null
        drawScope.draw(density, LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(canvas),
            Size(w.toFloat(), h.toFloat())) {
            scope.update(this)
            scope.apply {
                if (kind == KyantGlassRenderer.PANEL) {
                    val v = (lum * 2f - 1f).coerceIn(-1f, 1f)
                    val l = v * abs(v)
                    colorControls(brightness = .1f + l * (if (l > 0) .4f else .3f),
                        contrast = 1f - l.coerceAtLeast(0f), saturation = 1.5f)
                    blur(GlassMaterial.kyantBlurDp(kind, lum) * density)
                    lens(24f * density, size.minDimension / 2f, depthEffect = true)
                } else {
                    vibrancy()
                    val bar = kind == KyantGlassRenderer.BAR
                    blur(GlassMaterial.kyantBlurDp(kind, lum) * density)
                    // Scale AGSL edge refraction height & amount proportionally
                    // to each button's actual dimensions so small circular
                    // buttons don't over-refract or sample out-of-bounds edges.
                    val minDim = size.minDimension
                    val edge = if (bar) {
                        (minDim * 0.38f).coerceIn(10f * density, 22f * density)
                    } else {
                        (minDim * 0.42f).coerceIn(10f * density, 20f * density)
                    }
                    val amount = if (bar) {
                        (minDim * 0.36f).coerceIn(10f * density, 20f * density)
                    } else {
                        (minDim * 0.48f).coerceIn(12f * density, 22f * density)
                    }
                    lens(edge, amount, depthEffect = !bar)
                }
            }
            layer.setRenderEffect(scope.renderEffect?.asAndroidRenderEffect())
            if (kind != KyantGlassRenderer.PANEL) {
                val shader = with(HighlightStyle.Default) { createShader(scope.shape, scope) }
                if (shader != null) highlight = KyantScope.nativeShader(shader)
            }
        }
        return highlight
    }
}
