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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.limbuszhcn.ui.theme.LauncherColors as C
import kotlin.math.roundToInt

internal val glassTopHeight = 56.dp
internal val glassRadius = 28.dp
internal val glassBottomInset = 8.dp
// The top fade reaches full strength before content reaches the viewport clip.
internal val glassFadeInHeight = 8.dp
// The first slice of the top fade is fully opaque so the viewport clip never shows.
internal val glassTopFlatHeight = 8.dp
private val glassBlurRadius = 8.dp

/**
 * The floating action bar's glass face, following FlowCat's Prism UI pill
 * glass (LiquidGlassStyle.pill): a translucent tinted face, a bright upper
 * rim and a soft lower highlight. The backdrop behind it is blurred and
 * refracted by [rememberPanelEffect]; the label stays outside the filter.
 *
 * The drop shadow is drawn only outside the rounded outline. The platform
 * elevation shadow is visible under a translucent face as a dark inner band
 * with a rectangular hole, so it cannot be used here.
 */
@Composable
internal fun Modifier.glassFinish(): Modifier {
    val surface = C.Panel
    val dark = surface.luminance() < .5f
    val shape = RoundedCornerShape(glassRadius)
    val opaque = Build.VERSION.SDK_INT < 31
    val tint = when {
        opaque -> surface.copy(alpha = .94f)
        dark -> Color(0xFF344038).copy(alpha = .48f)
        else -> Color(0xFFF4F4F4).copy(alpha = .576f)
    }
    val face = Brush.verticalGradient(listOf(
        Color.White.copy(alpha = if (opaque) .30f else if (dark) .12f else .45f),
        tint, tint,
        Color.White.copy(alpha = if (opaque) .20f else if (dark) .08f else .22f)))
    val rim = Brush.verticalGradient(listOf(
        Color.White.copy(alpha = if (dark) .62f else .98f),
        Color.White.copy(alpha = if (dark) .20f else .46f),
        Color.White.copy(alpha = if (dark) .42f else .80f)))
    val shadowColor = if (dark) Color.Black.copy(alpha = .45f) else Color.Black.copy(alpha = .16f)
    return drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val path = Path().apply { addOutline(outline) }
        val corner = glassRadius.toPx()
        val blur = 14.dp.toPx()
        val offsetY = 5.dp.toPx()
        val stroke = 1.dp.toPx()
        val paint = Paint().apply { isAntiAlias = true; color = surface.toArgb() }
        onDrawWithContent {
            clipPath(path, ClipOp.Difference) {
                drawIntoCanvas { canvas ->
                    paint.setShadowLayer(blur, 0f, offsetY, shadowColor.toArgb())
                    canvas.nativeCanvas.drawRoundRect(0f, 0f, size.width, size.height, corner, corner, paint)
                    paint.clearShadowLayer()
                }
            }
            drawOutline(outline, face)
            drawOutline(outline, rim, style = Stroke(stroke))
            drawContent()
        }
    }
}

/**
 * The input is the visible scroll layer, never the full document or a window
 * screenshot. The engine blurs that layer under two masks: the floating action
 * bar's rounded outline and a gradient over the top fade. A runtime shader
 * then refracts the action bar's glass.
 */
@Composable
internal fun rememberPanelEffect(viewport: IntSize, footer: IntSize,
    topProgress: Float): androidx.compose.ui.graphics.RenderEffect? {
    val density = LocalDensity.current
    if (Build.VERSION.SDK_INT < 31) return null
    if (viewport.width == 0 || viewport.height == 0) return null
    val progress = topProgress.coerceIn(0f, 1f)
    val hasFooter = footer.width > 0 && footer.height > 0
    if (!hasFooter && progress <= 0f) return null
    val inset = with(density) { glassBottomInset.roundToPx() }
    val radius = with(density) { glassRadius.toPx() }
    val blur = with(density) { glassBlurRadius.toPx() }
    val top = with(density) { glassTopHeight.toPx() }
    val frosted = remember(viewport, footer, progress, blur, top, density) {
        maskedBlur(viewport, footer, inset, radius, blur, top, progress)
    }
    if (Build.VERSION.SDK_INT < 33 || !hasFooter) return frosted.asComposeRenderEffect()
    val shader = remember { PanelLens() }
    return remember(viewport, footer, frosted, density) {
        val lens = shader.effect(viewport, footer, inset, radius)
        RenderEffect.createChainEffect(lens, frosted).asComposeRenderEffect()
    }
}

@RequiresApi(31)
private fun maskedBlur(view: IntSize, footer: IntSize, inset: Int, radius: Float, blur: Float,
    top: Float, progress: Float): RenderEffect {
    val footerMask = if (footer.width > 0 && footer.height > 0) {
        val bitmap = Bitmap.createBitmap(footer.width, footer.height, Bitmap.Config.ALPHA_8)
        Canvas(bitmap).drawRoundRect(0f, 0f, footer.width.toFloat(), footer.height.toFloat(),
            radius, radius, Paint(Paint.ANTI_ALIAS_FLAG))
        val left = (view.width - footer.width) / 2
        val bottom = view.height - inset
        RenderEffect.createBitmapEffect(bitmap, null, Rect(left, bottom - footer.height, left + footer.width, bottom))
    } else null
    val topMask = if (top > 0f && progress > 0f) {
        val gradient = LinearGradient(0f, 0f, 0f, top,
            android.graphics.Color.argb((progress * 255f).roundToInt(), 0, 0, 0),
            android.graphics.Color.TRANSPARENT, Shader.TileMode.DECAL)
        RenderEffect.createShaderEffect(gradient)
    } else null
    val mask = when {
        footerMask == null -> requireNotNull(topMask)
        topMask == null -> footerMask
        else -> RenderEffect.createBlendModeEffect(footerMask, topMask, BlendMode.SRC_OVER)
    }
    val blurred = RenderEffect.createBlurEffect(blur, blur, Shader.TileMode.DECAL)
    val soft = RenderEffect.createBlendModeEffect(blurred, mask, BlendMode.DST_IN)
    return RenderEffect.createBlendModeEffect(RenderEffect.createOffsetEffect(0f, 0f), soft, BlendMode.SRC_OVER)
}

@RequiresApi(33)
private class PanelLens {
    private val shader = RuntimeShader(PANEL_SHADER)

    fun effect(view: IntSize, footer: IntSize, inset: Int, radius: Float): RenderEffect {
        shader.setFloatUniform("viewport", view.width.toFloat(), view.height.toFloat())
        shader.setFloatUniform("center", view.width * .5f, view.height - inset - footer.height * .5f)
        shader.setFloatUniform("extent", footer.width * .5f, footer.height * .5f)
        shader.setFloatUniform("corner", radius)
        return RenderEffect.createRuntimeShaderEffect(shader, "page")
    }
}

// Work in the original layer's top-left coordinate system. The backdrop has
// already been blurred inside the bar's rounded outline; this bends it toward
// the interior like a thick lens and keeps the pill's colour lively.
private const val PANEL_SHADER = """
uniform shader page;
uniform float2 viewport;
uniform float2 center;
uniform float2 extent;
uniform float corner;

half4 main(float2 p) {
    // Layers can extend beyond the scroll clip. Keep lateral shadows intact.
    if (p.y < 0.0 || p.y >= viewport.y) return half4(0.0);
    if (p.x < 0.0 || p.x >= viewport.x) return page.eval(p);
    float2 v = p - center;
    if (abs(v.y) >= extent.y || abs(v.x) >= extent.x) return page.eval(p);
    float radius = min(corner, min(extent.x, extent.y));
    float2 axis = extent - radius;
    float2 ray = v - clamp(v, -axis, axis);
    float dist = length(ray);
    float depth = radius - dist;
    if (depth <= 0.0) return page.eval(p);
    float2 inward = -ray / max(dist, 0.001);
    // Spread the bend over the whole radius so the edge never duplicates a row.
    float width = min(corner, radius);
    float bend = 0.30 * width * (1.0 - smoothstep(0.0, width, depth));
    float2 q = clamp(p + inward * bend, float2(0.5), viewport - 0.5);
    half4 glass = page.eval(q);
    half luma = dot(glass.rgb, half3(0.2126, 0.7152, 0.0722));
    glass.rgb = mix(half3(luma), glass.rgb, 1.35);
    return glass;
}
"""
