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
    val frost = if (Build.VERSION.SDK_INT < 31) .94f else if (dark) .62f else .53f
    val finish = Brush.verticalGradient(listOf(
        light.copy(alpha = if (dark) .46f else .74f), surface.copy(alpha = frost),
        C.AccentSoft.copy(alpha = frost), light.copy(alpha = if (dark) .33f else .60f)))
    val rim = Brush.linearGradient(listOf(
        Color.White.copy(alpha = if (dark) .55f else .98f), C.Accent.copy(alpha = .16f),
        Color.White.copy(alpha = if (dark) .28f else .88f)))
    return shadow(6.dp, shape, clip = true).background(finish).border(1.dp, rim, shape)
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
    val shader = remember { if (Build.VERSION.SDK_INT >= 33) PanelLens() else null }
    if (viewport.width == 0 || viewport.height == 0 || (!blurTop && footer.height == 0)) return null
    return remember(viewport, footer, blurTop, density) {
        with(density) {
            val top = if (blurTop) minOf(32.dp.toPx(), viewport.height * .2f) else 0f
            val inset = glassBottomInset.roundToPx()
            val effect = if (Build.VERSION.SDK_INT >= 33 && shader != null) {
                shader.effect(viewport, footer, inset, top, this.density, glassRadius.toPx())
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
    private val shader = RuntimeShader(PANEL_SHADER)

    fun effect(view: IntSize, footer: IntSize, inset: Int, top: Float, scale: Float, radius: Float): RenderEffect {
        shader.setFloatUniform("viewport", view.width.toFloat(), view.height.toFloat())
        shader.setFloatUniform("action", footer.width.toFloat(), footer.height.toFloat())
        shader.setFloatUniform("bottomInset", inset.toFloat())
        shader.setFloatUniform("edgeHeight", top)
        shader.setFloatUniform("px", scale)
        shader.setFloatUniform("corner", radius)
        return RenderEffect.createRuntimeShaderEffect(shader, "page")
    }
}

// Sample an inner and outer ring. The sample radius shrinks continuously toward the reading area.
// The rounded edge bends rays inward. Slightly different RGB offsets only affect the lens rim.
private const val PANEL_SHADER = """
uniform shader page;
uniform float2 viewport;
uniform float2 action;
uniform float bottomInset;
uniform float edgeHeight;
uniform float px;
uniform float corner;

half4 readPage(float2 p) {
    return page.eval(clamp(p, float2(0.5), viewport - 0.5));
}

half4 diffuse(float2 p, float spread) {
    float2 a = float2(spread, 0.0);
    float2 b = float2(0.0, spread);
    float2 c = float2(0.39, 0.39) * spread;
    float2 d = float2(0.39, -0.39) * spread;
    half4 sides = readPage(p+a) + readPage(p-a) + readPage(p+b) + readPage(p-b);
    half4 inner = readPage(p+c) + readPage(p-c) + readPage(p+d) + readPage(p-d);
    half4 outer = readPage(p+c*2.0) + readPage(p-c*2.0) + readPage(p+d*2.0) + readPage(p-d*2.0);
    return (readPage(p)*4.0 + inner*3.0 + sides*2.0 + outer) / 28.0;
}

half4 main(float2 p) {
    if (p.y < edgeHeight) {
        float fade = 1.0 - smoothstep(0.0, edgeHeight, p.y);
        return diffuse(p, fade * 7.0 * px);
    }
    float y0 = viewport.y - bottomInset - action.y;
    if (action.y < 1.0 || p.y < y0 - 24.0 * px) return page.eval(p);
    float2 h = action * 0.5;
    float2 v = p - float2(viewport.x * 0.5, y0 + h.y);
    float radius = min(corner, min(h.x, h.y));
    float2 axis = h - radius;
    float2 ray = v - clamp(v, -axis, axis);
    float depth = radius - length(ray);
    if (depth <= 0.0) {
        float frost = 1.0 - smoothstep(0.0, 24.0 * px, -depth);
        if (frost <= 0.0) return page.eval(p);
        return diffuse(p, frost * 3.2 * px);
    }
    float2 normal = ray / max(length(ray), 0.001);
    float bevel = 1.0 - smoothstep(0.0, min(radius, 16.0 * px), depth);
    float2 bend = normal * bevel * bevel * 11.0 * px;
    float2 center = p - bend;
    half4 glass = diffuse(center, (6.0 - 3.8 * bevel) * px);
    if (bevel > 0.05) {
        float2 split = normal * (bevel * 0.65 * px);
        half3 prism = half3(readPage(center - split).r, readPage(center).g, readPage(center + split).b);
        glass.rgb = mix(glass.rgb, prism, 0.27 * bevel);
    }
    return glass;
}
"""
