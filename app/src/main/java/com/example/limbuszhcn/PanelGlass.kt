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
    val blurred = RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.MIRROR)
    val soft = RenderEffect.createBlendModeEffect(blurred, RenderEffect.createShaderEffect(mask), BlendMode.DST_IN)
    return RenderEffect.createBlendModeEffect(RenderEffect.createOffsetEffect(0f, 0f), soft, BlendMode.SRC_OVER)
}

@RequiresApi(33)
private class PanelLens {
    private val shader = RuntimeShader(PANEL_SHADER)

    fun effect(view: IntSize, footer: IntSize, inset: Int, top: Float, scale: Float, radius: Float): RenderEffect {
        shader.setFloatUniform("viewport", view.width.toFloat(), view.height.toFloat())
        shader.setFloatUniform("edgeHeight", top)
        shader.setFloatUniform("center", view.width * .5f, view.height - inset - footer.height * .5f)
        shader.setFloatUniform("extent", footer.width * .5f, footer.height * .5f)
        shader.setFloatUniform("corner", radius)
        shader.setFloatUniform("px", scale)
        return RenderEffect.createRuntimeShaderEffect(shader, "page")
    }
}

// Sample the original viewport in one pass. A clamped texture repeats a single
// row across the blur footprint, which turns letters at the cut into streaks.
private const val PANEL_SHADER = """
uniform shader page;
uniform float2 viewport;
uniform float edgeHeight;
uniform float2 center;
uniform float2 extent;
uniform float corner;
uniform float px;

half4 mirrored(float2 p) {
    float2 last = viewport - 0.5;
    float2 q = 0.5 + abs(p - 0.5);
    return page.eval(last - abs(last - q));
}

// Four rotations keep the centre of the blur at the refracted position.
half4 ring(float2 p, float2 d) {
    float2 r = float2(-d.y, d.x);
    return mirrored(p + d) + mirrored(p - d) + mirrored(p + r) + mirrored(p - r);
}

half4 main(float2 p) {
    float2 inward;
    float depth, radius, frost;
    if (p.y < edgeHeight) {
        inward = float2(0.0, 1.0);
        depth = p.y;
        radius = edgeHeight;
        frost = 1.0 - smoothstep(0.0, edgeHeight, depth);
    } else {
        float2 v = p - center;
        if (abs(v.y) >= extent.y || abs(v.x) >= extent.x) return page.eval(p);
        radius = min(corner, min(extent.x, extent.y));
        float2 axis = extent - radius;
        float2 ray = v - clamp(v, -axis, axis);
        float dist = length(ray);
        depth = radius - dist;
        if (depth <= 0.0) return page.eval(p);
        inward = -ray / max(dist, 0.001);
        frost = smoothstep(4.0 * px, 26.0 * px, depth);
    }

    // Each transition spans at least 'width'. Max smoothstep slope is 1.5,
    // so bend and spread each change by at most 0.473px per pixel. Even the
    // farthest sample advances inward instead of folding back over a row.
    float width = min(22.0 * px, radius);
    float bend = 0.315 * width * (1.0 - smoothstep(0.0, width, depth));
    float2 q = p + inward * bend;
    float spread = min(0.315 * width, min(viewport.x, viewport.y) - 1.0) * frost;
    if (spread < 0.5) return page.eval(q);

    // Stagger the rings to soften both axes without copying whole rows or columns.
    half4 sum = page.eval(q);
    sum += ring(q, spread * float2(0.17, 0.06));
    sum += ring(q, spread * float2(-0.12, 0.31));
    sum += ring(q, spread * float2(0.32, 0.30));
    sum += ring(q, spread * float2(0.55, -0.10));
    sum += ring(q, spread * float2(0.23, 0.67));
    sum += ring(q, spread * float2(0.77, -0.55));
    return sum / 25.0;
}
"""
