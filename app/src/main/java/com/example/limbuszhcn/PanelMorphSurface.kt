package com.example.limbuszhcn

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.roundToInt
import com.example.limbuszhcn.ui.theme.LauncherColors as C

/** Counter the shell's independent X/Y scales so the visible corners stay circular. */
private data class ShellShape(val radius: CornerRadius) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density) =
        Outline.Rounded(RoundRect(0f, 0f, size.width, size.height, radius))
}

/**
 * The shell, page and capsule are measured once at their final sizes. The outer
 * layer moves and clips both drawing and hit testing. Its children undo the
 * scale around their centers, keeping type and line breaks stable.
 */
@Composable
internal fun PanelMorphSurface(
    source: PanelMorphBounds,
    destination: PanelMorphBounds,
    transition: PanelMorphTransition,
    modifier: Modifier = Modifier,
    dragOffset: () -> Float = { 0f },
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current.density
    val homeColor = C.Background
    val panelColor = C.Panel
    val dark = homeColor.luminance() < .5f
    val borderColor = C.Line
    val launchHighlight = if (dark) Color(0xFF35463B) else Color(0xFFF5F8F4)
    val sourceContent = transition.source
    val fromBadge = sourceContent != null && sourceContent.badgeSize > 0f
    val initialFill = if (sourceContent != null && fromBadge) sourceContent.badgeColor() else homeColor
    val frame = { PanelMorph.frame(source, destination, transition.presentation.value, 28f * density) }
    val width = destination.width.roundToInt().coerceAtLeast(1)
    val height = destination.height.roundToInt().coerceAtLeast(1)
    fun Modifier.centeredLayer(capsule: Boolean) = graphicsLayer {
        val bounds = frame().bounds
        val p = PanelMorph.contentProgress(transition.presentation.value, fromBadge)
        val zoom = if (capsule) PanelMorph.sourceContentScale(p) else 1f
        scaleX = zoom * width / bounds.width.coerceAtLeast(1f)
        scaleY = zoom * height / bounds.height.coerceAtLeast(1f)
        alpha = if (capsule) PanelMorph.sourceContentAlpha(p) else PanelMorph.contentAlpha(p)
    }
    Layout(modifier = Modifier.drawWithContent {
        // The relief lives outside the scaled, clipped shell so its blur stays
        // circular; it matches the home capsule exactly at the endpoint.
        val p = transition.presentation.value.coerceIn(0f, 1f)
        if (transition.ownsSource) {
            val relief = PanelMorph.reliefAlpha(p)
            if (relief > 0f) {
                val current = frame()
                val bounds = current.bounds
                drawSoftRelief(Rect(bounds.left, bounds.top + dragOffset(),
                    bounds.left + bounds.width, bounds.top + bounds.height + dragOffset()),
                    current.cornerRadius, homeColor, dark, relief)
            }
        }
        drawContent()
    }.graphicsLayer {
        val current = frame()
        val bounds = current.bounds
        scaleX = bounds.width.coerceAtLeast(1f) / width
        scaleY = bounds.height.coerceAtLeast(1f) / height
        translationX = bounds.left + (bounds.width - size.width) / 2f
        translationY = bounds.top + (bounds.height - size.height) / 2f + dragOffset()
        shape = ShellShape(CornerRadius(current.cornerRadius / scaleX, current.cornerRadius / scaleY))
        clip = true
        alpha = if (transition.ownsSource) 1f else 0f
        shadowElevation = 6f * density * PanelMorph.panelElevation(transition.presentation.value)
    }.then(modifier).drawWithContent {
        val p = transition.presentation.value.coerceIn(0f, 1f)
        val fill = lerp(initialFill, panelColor, p)
        if (sourceContent?.launchControl == true && p < 1f) {
            drawRect(Brush.linearGradient(listOf(lerp(launchHighlight, panelColor, p), fill)))
        } else drawRect(fill)
        drawContent()
        if (p > 0f) {
            val current = frame()
            val radius = current.cornerRadius
            val stroke = .5f * density
            drawRoundRect(borderColor.copy(alpha = .25f * p), Offset(stroke / 2f, stroke / 2f),
                Size((size.width - stroke).coerceAtLeast(0f), (size.height - stroke).coerceAtLeast(0f)),
                CornerRadius(radius * width / current.bounds.width.coerceAtLeast(1f),
                    radius * height / current.bounds.height.coerceAtLeast(1f)), style = Stroke(stroke))
        }
    }, content = {
        // While leaving, move the clipped input layer beyond the shell. Undo
        // only its drawing translation, so even nested scrollables and buttons
        // cannot intercept a new down event intended for the home screen.
        Box(Modifier.fillMaxSize().centeredLayer(false).drawWithContent {
            if (transition.closing) translate(left = -2f * size.width) { this@drawWithContent.drawContent() }
            else drawContent()
        }.graphicsLayer {
            translationX = if (transition.closing) 2f * size.width else 0f
            clip = transition.closing
        }) { content() }
        if (sourceContent != null) {
            HomeCapsuleContent(sourceContent, Modifier.fillMaxSize().centeredLayer(true).clearAndSetSemantics { })
        }
    }) { measurables, constraints ->
        val page = measurables[0].measure(Constraints.fixed(
            width.coerceIn(constraints.minWidth, constraints.maxWidth),
            height.coerceIn(constraints.minHeight, constraints.maxHeight)))
        val capsule = measurables.getOrNull(1)?.measure(Constraints.fixed(
            source.width.roundToInt().coerceAtLeast(0), source.height.roundToInt().coerceAtLeast(0)))
        layout(page.width, page.height) {
            page.place(0, 0)
            capsule?.place((page.width - capsule.width) / 2, (page.height - capsule.height) / 2)
        }
    }
}
