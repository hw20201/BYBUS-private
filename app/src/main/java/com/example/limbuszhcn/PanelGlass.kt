package com.example.limbuszhcn

import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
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

internal val glassTopHeight = 32.dp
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
    topProgress: Float
): androidx.compose.ui.graphics.RenderEffect? {
    val density = LocalDensity.current
    if (Build.VERSION.SDK_INT < 31) return null
    // Keep the program across trips to the top, even while the filter is off.
    val shader = remember { if (Build.VERSION.SDK_INT >= 33) lazy { PanelLens() } else null }
    if (viewport.width == 0 || viewport.height == 0) return null
    val inset = with(density) { glassBottomInset.roundToPx() }
    val radius = with(density) { glassRadius.toPx() }
    val progress = topProgress.coerceIn(0f, 1f)
    val hasFooter = footer.width > 0 && footer.height > 0
    // Grow the footprint, bend and blur together from the first pixel of scroll.
    val available = if (hasFooter) (viewport.height - inset - footer.height).coerceAtLeast(0) else viewport.height
    val top = minOf(with(density) { glassTopHeight.toPx() }, viewport.height * .2f, available.toFloat()) * progress
    if (top <= 0f && !hasFooter) return null
    if (Build.VERSION.SDK_INT >= 33 && shader != null) {
        return remember(viewport, footer, top, density) {
            shader.value.effect(viewport, footer, inset, top, density.density, radius).asComposeRenderEffect()
        }
    }
    // Android 12 has no runtime shaders. Cache the small rounded mask separately
    // so scrolling the first few rows never redraws or reallocates the button.
    val button = remember(viewport, footer, density) {
        if (hasFooter) buttonMask(viewport, footer, inset, radius) else null
    }
    return remember(button, top, progress, density) {
        maskedBlur(button, top, progress, with(density) { 5.dp.toPx() }).asComposeRenderEffect()
    }
}

@RequiresApi(31)
private fun buttonMask(view: IntSize, footer: IntSize, inset: Int, radius: Float): RenderEffect {
    val bitmap = Bitmap.createBitmap(footer.width, footer.height, Bitmap.Config.ALPHA_8)
    Canvas(bitmap).drawRoundRect(0f, 0f, footer.width.toFloat(), footer.height.toFloat(),
        radius, radius, Paint(Paint.ANTI_ALIAS_FLAG))
    val left = (view.width - footer.width) / 2
    val bottom = view.height - inset
    return RenderEffect.createBitmapEffect(bitmap, null, Rect(left, bottom - footer.height, left + footer.width, bottom))
}

@RequiresApi(31)
private fun maskedBlur(button: RenderEffect?, top: Float, progress: Float, radius: Float): RenderEffect {
    val mask = if (top > 0f) {
        val gradient = LinearGradient(0f, 0f, 0f, top, android.graphics.Color.argb(progress, 0f, 0f, 0f),
            android.graphics.Color.TRANSPARENT, Shader.TileMode.DECAL)
        val edge = RenderEffect.createShaderEffect(gradient)
        if (button == null) edge else RenderEffect.createBlendModeEffect(button, edge, BlendMode.SRC_OVER)
    } else requireNotNull(button)
    val blurred = RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.DECAL)
    val soft = RenderEffect.createBlendModeEffect(blurred, mask, BlendMode.DST_IN)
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

// Work in the original layer's top-left coordinate system. Keep each tap inside
// the viewport so neither edge can reflect text or repeat the first/last row.
private const val PANEL_SHADER = """
uniform shader page;
uniform float2 viewport;
uniform float edgeHeight;
uniform float2 center;
uniform float2 extent;
uniform float corner;
uniform float px;

// Four rotations keep the centre of the blur at the refracted position.
half4 ring(float2 p, float2 d, float2 span) {
    float2 r = float2(-d.y, d.x) * span;
    d *= span;
    return page.eval(p + d) + page.eval(p - d) + page.eval(p + r) + page.eval(p - r);
}

half4 main(float2 p) {
    // Layers can extend beyond the scroll clip. Keep lateral shadows intact.
    if (p.y < 0.0 || p.y >= viewport.y) return half4(0.0);
    if (p.x < 0.0 || p.x >= viewport.x) return page.eval(p);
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

    // Spread the bend over the whole radius. Max smoothstep slope is 1.5,
    // so the bend changes by at most 0.33px per pixel. The 7dp blur grows
    // over 22dp or more on a full-size lens. Even its outer taps move inward.
    float width = min(corner, radius);
    float bend = 0.22 * width * (1.0 - smoothstep(0.0, width, depth));
    float2 q = p + inward * bend;
    float spread = 0.25 * width * frost;
    if (spread < 0.5) return page.eval(q);
    float2 room = min(q, viewport - q) - 0.5;
    float2 span = clamp(room, float2(0.0), float2(spread));

    // Stagger the rings to soften both axes without copying whole rows or columns.
    half4 sum = page.eval(q);
    sum += ring(q, float2(0.17, 0.06), span);
    sum += ring(q, float2(-0.12, 0.31), span);
    sum += ring(q, float2(0.32, 0.30), span);
    sum += ring(q, float2(0.55, -0.10), span);
    sum += ring(q, float2(0.23, 0.67), span);
    sum += ring(q, float2(0.77, -0.55), span);
    return sum / 25.0;
}
"""
