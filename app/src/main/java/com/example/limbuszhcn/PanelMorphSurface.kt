package com.example.limbuszhcn

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import com.example.limbuszhcn.ui.theme.LauncherColors as C

/**
 * Animate the actual shell bounds. The page and capsule keep their own fixed
 * constraints, so only the outer layout changes size as the clock advances.
 */
@Composable
internal fun PanelMorphSurface(
    source: PanelMorphBounds,
    destination: PanelMorphBounds,
    transition: PanelMorphTransition,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current.density
    val homeColor = C.Background
    val panelColor = C.Panel
    val borderColor = C.Line
    val dark = homeColor.luminance() < .5f
    val sourceContent = transition.source
    val frame = { PanelMorph.frame(source, destination, transition.presentation.value, 28f * density) }
    // Offset and clip must wrap the input/semantics modifiers as well as the page.
    Layout(modifier = Modifier.absoluteOffset {
        val bounds = frame().bounds
        IntOffset(bounds.left.roundToInt(), bounds.top.roundToInt())
    }.drawWithCache {
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        val highlight = if (dark) Color(0xFF415047).copy(alpha = .65f) else Color.White.copy(alpha = .95f)
        val shade = if (dark) Color.Black.copy(alpha = .55f) else Color(0xFFABB9AE).copy(alpha = .65f)
        val launchHighlight = if (dark) Color(0xFF35463B) else Color(0xFFF5F8F4)
        onDrawWithContent {
            val progress = transition.presentation.value.coerceIn(0f, 1f)
            if (!transition.ownsSource) return@onDrawWithContent
            val width = size.width
            val height = size.height
            val radius = frame().cornerRadius
            val fill = lerp(homeColor, panelColor, progress)
            val blur = (10f + 6f * progress) * density
            val shadowOffset = (5f + 3f * progress) * density
            paint.color = fill.toArgb()
            drawIntoCanvas { canvas ->
                // Match the home's relief at p=0, then soften it into the panel shadow.
                if (progress < 1f) {
                    paint.setShadowLayer(blur, -shadowOffset, -shadowOffset,
                        highlight.copy(alpha = highlight.alpha * (1f - progress)).toArgb())
                    canvas.nativeCanvas.drawRoundRect(0f, 0f, width, height, radius, radius, paint)
                }
                paint.setShadowLayer(blur, shadowOffset, shadowOffset,
                    lerp(shade, Color.Black.copy(alpha = .2f), progress).toArgb())
                canvas.nativeCanvas.drawRoundRect(0f, 0f, width, height, radius, radius, paint)
                paint.clearShadowLayer()
                canvas.nativeCanvas.drawRoundRect(0f, 0f, width, height, radius, radius, paint)
            }
            if (sourceContent?.launchControl == true) {
                drawRoundRect(Brush.linearGradient(listOf(lerp(launchHighlight, panelColor, progress), fill),
                    end = Offset(width, height)), cornerRadius = CornerRadius(radius))
            }
            drawContent()
            val stroke = .5f * density
            drawRoundRect(borderColor.copy(alpha = .25f * progress),
                topLeft = Offset(stroke / 2f, stroke / 2f),
                size = Size((width - stroke).coerceAtLeast(0f), (height - stroke).coerceAtLeast(0f)),
                cornerRadius = CornerRadius((radius - stroke / 2f).coerceAtLeast(0f)), style = Stroke(stroke))
        }
    }.graphicsLayer {
        shape = RoundedCornerShape(frame().cornerRadius)
        clip = true
    }.then(modifier), content = {
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = PanelMorph.contentAlpha(transition.presentation.value) }) { content() }
        if (sourceContent != null) {
            HomeCapsuleContent(sourceContent, Modifier.fillMaxSize().graphicsLayer {
                alpha = PanelMorph.sourceContentAlpha(transition.presentation.value)
                scaleX = PanelMorph.sourceContentScale(transition.presentation.value)
                scaleY = scaleX
            }.clearAndSetSemantics { })
        }
    }) { measurables, constraints ->
        val width = destination.width.roundToInt().coerceIn(0, constraints.maxWidth)
        val height = destination.height.roundToInt().coerceIn(0, constraints.maxHeight)
        val page = measurables[0].measure(Constraints.fixed(width, height))
        val capsule = measurables.getOrNull(1)?.measure(Constraints.fixed(
            source.width.roundToInt().coerceAtLeast(0), source.height.roundToInt().coerceAtLeast(0)))
        val bounds = frame().bounds
        val shellWidth = bounds.width.roundToInt().coerceIn(constraints.minWidth, constraints.maxWidth)
        val shellHeight = bounds.height.roundToInt().coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(shellWidth, shellHeight) {
            page.place(0, 0)
            capsule?.place((shellWidth - capsule.width) / 2, (shellHeight - capsule.height) / 2)
        }
    }
}
