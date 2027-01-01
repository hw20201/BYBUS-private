package com.example.limbuszhcn

import android.graphics.BlendMode
import android.graphics.LinearGradient
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.limbuszhcn.ui.theme.LauncherColors as C

internal val glassRadius = 28.dp
internal val glassBottomInset = 8.dp

/** The label, ripple and hit target are drawn after the filtered list. */
@Composable
internal fun Modifier.glassFinish(): Modifier {
    val surface = C.Panel
    val dark = surface.luminance() < .5f
    val shape = RoundedCornerShape(glassRadius)
    val light = if (dark) Color(0xFF738E80) else Color.White
    val effectsEnabled = LocalPanelEffectsEnabled.current
    val frost = if (!effectsEnabled || Build.VERSION.SDK_INT < 31) .94f else if (dark) .62f else .53f
    val finish = Brush.verticalGradient(listOf(
        light.copy(alpha = if (dark) .46f else .74f), surface.copy(alpha = frost),
        C.AccentSoft.copy(alpha = frost), light.copy(alpha = if (dark) .33f else .60f)))
    val rim = Brush.linearGradient(listOf(
        Color.White.copy(alpha = if (dark) .55f else .98f), C.Accent.copy(alpha = .16f),
        Color.White.copy(alpha = if (dark) .28f else .88f)))
    return shadow(if (effectsEnabled) 6.dp else 0.dp, shape, clip = true).background(finish).border(1.dp, rim, shape)
}

/** The input is the visible scroll layer, never the full document or a window screenshot. */
@Composable
internal fun rememberPanelEffect(
    viewport: IntSize,
    footer: IntSize,
    blurTop: Boolean
): androidx.compose.ui.graphics.RenderEffect? {
    val density = LocalDensity.current
    if (Build.VERSION.SDK_INT < 31) return null
    // Keep the program across trips to the top, even while the filter is off.
    val shader = remember { if (Build.VERSION.SDK_INT >= 33) lazy { PanelLens() } else null }
    if (!LocalPanelEffectsEnabled.current) return null
    if (viewport.width == 0 || viewport.height == 0 || (!blurTop && footer.height == 0)) return null
    return remember(viewport, footer, blurTop, density) {
        with(density) {
            val top = if (blurTop) minOf(32.dp.toPx(), viewport.height * .2f) else 0f
            val inset = glassBottomInset.roundToPx()
            val effect = if (Build.VERSION.SDK_INT >= 33 && shader != null) {
                shader.value.effect(viewport, footer, inset, top, this.density, glassRadius.toPx())
            } else {
                maskedBlur(viewport.height, if (footer.height > 0) footer.height + inset else 0, top, 5.dp.toPx())
            }
            effect.asComposeRenderEffect()
        }
    }
}

/** Android 12 supports a blur through a graduated alpha mask, without programmable refraction. */
@RequiresApi(31)
private fun maskedBlur(height: Int, footer: Int, top: Float, radius: Float): RenderEffect {
    val stops = mutableListOf(0f)
    val colors = mutableListOf(if (top > 0f) android.graphics.Color.BLACK else 0)
    if (top > 0f) {
        stops.add(top / height)
        colors.add(0)
    }
    if (footer > 0) {
        val edge = (height - footer).toFloat() / height
        val start = edge - 3f * radius / height
        if (start > stops.last()) {
            stops.add(start)
            colors.add(0)
        }
        if (edge > stops.last()) {
            stops.add(edge)
            colors.add(android.graphics.Color.BLACK)
        }
    }
    stops.add(1f)
    colors.add(if (footer > 0) android.graphics.Color.BLACK else 0)
    val mask = LinearGradient(0f, 0f, 0f, height.toFloat(), colors.toIntArray(),
        stops.toFloatArray(), Shader.TileMode.CLAMP)
    val blurred = RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP)
    val soft = RenderEffect.createBlendModeEffect(blurred, RenderEffect.createShaderEffect(mask), BlendMode.DST_IN)
    return RenderEffect.createBlendModeEffect(RenderEffect.createOffsetEffect(0f, 0f), soft, BlendMode.SRC_OVER)
}

@RequiresApi(33)
private class PanelLens {
    private val sharp by lazy { RuntimeShader(LENS_SHADER) }
    private val soft by lazy { RuntimeShader(LENS_SHADER) }
    private val horizontal by lazy { RuntimeShader(TOP_SHADER) }
    private val vertical by lazy { RuntimeShader(TOP_SHADER) }

    fun effect(view: IntSize, footer: IntSize, inset: Int, top: Float, scale: Float, radius: Float): RenderEffect {
        fun RuntimeShader.lens(frost: Boolean): RenderEffect {
            setFloatUniform("center", view.width * .5f, view.height - inset - footer.height * .5f)
            setFloatUniform("extent", footer.width * .5f, footer.height * .5f)
            setFloatUniform("corner", radius)
            setFloatUniform("px", scale)
            setFloatUniform("frost", if (frost) 1f else 0f)
            return RenderEffect.createRuntimeShaderEffect(this, "page")
        }
        fun RuntimeShader.edge(dx: Float, dy: Float): RenderEffect {
            setFloatUniform("viewport", view.width.toFloat(), view.height.toFloat())
            setFloatUniform("edgeHeight", top)
            setFloatUniform("axis", dx, dy)
            return RenderEffect.createRuntimeShaderEffect(this, "page")
        }
        val upper = if (top > 0f) RenderEffect.createChainEffect(
            vertical.edge(0f, scale), horizontal.edge(scale, 0f)) else null
        if (footer.height == 0) return checkNotNull(upper)

        // Only the interior samples the hardware blur. Keep the original layer
        // available to refract sharp edges without magnifying a blurred copy.
        val blur = RenderEffect.createBlurEffect(5f * scale, 5f * scale, Shader.TileMode.CLAMP)
        val inside = RenderEffect.createChainEffect(soft.lens(true), blur)
        val lens = RenderEffect.createBlendModeEffect(sharp.lens(false), inside, BlendMode.SRC_OVER)
        return if (upper == null) lens else RenderEffect.createChainEffect(upper, lens)
    }
}

private const val LENS_SHADER = """
uniform shader page;
uniform float2 center;
uniform float2 extent;
uniform float corner;
uniform float px;
uniform float frost;

half4 main(float2 p) {
    float2 v = p - center;
    if (abs(v.y) >= extent.y || abs(v.x) >= extent.x) {
        if (frost > 0.5) return half4(0.0);
        return page.eval(p);
    }
    float radius = min(corner, min(extent.x, extent.y));
    float2 axis = extent - radius;
    float2 ray = v - clamp(v, -axis, axis);
    float depth = radius - length(ray);
    if (frost > 0.5) {
        return page.eval(p) * smoothstep(5.0 * px, 12.0 * px, depth);
    }
    if (depth <= 0.0 || depth >= 16.0 * px) return page.eval(p);
    float2 normal = ray / max(length(ray), 0.001);
    float bevel = 1.0 - smoothstep(0.0, min(radius, 16.0 * px), depth);
    float2 bent = p - normal * (bevel * bevel * 11.0 * px);
    float2 split = normal * (bevel * 0.45 * px);
    half4 color = page.eval(bent);
    color.r = page.eval(bent - split).r;
    color.b = page.eval(bent + split).b;
    return color;
}
"""

// Separable Gaussian weights [1, 6, 15, 20, 15, 6, 1]. Both passes taper
// toward the reading area, with clamped samples at the top and side edges.
private const val TOP_SHADER = """
uniform shader page;
uniform float2 viewport;
uniform float edgeHeight;
uniform float2 axis;

half4 samplePage(float2 p) {
    return page.eval(clamp(p, float2(0.5), viewport - 0.5));
}

half4 main(float2 p) {
    if (p.y >= edgeHeight) return page.eval(p);
    float2 d = axis * (2.7 * (1.0 - smoothstep(0.0, edgeHeight, p.y)));
    half4 sum = page.eval(p) * 20.0;
    sum += (samplePage(p - d) + samplePage(p + d)) * 15.0;
    sum += (samplePage(p - d * 2.0) + samplePage(p + d * 2.0)) * 6.0;
    sum += samplePage(p - d * 3.0) + samplePage(p + d * 3.0);
    return sum / 64.0;
}
"""
