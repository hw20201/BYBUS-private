package com.example.limbuszhcn

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.limbuszhcn.ui.theme.LauncherColors as C

/**
 * Keep scrolling text inside the panel's straight edges, away from its rounded
 * outline. The gutters belong to the viewport, so they remain when the content
 * moves; [contentPadding] belongs to the scroll extent, so both ends remain
 * reachable. Avoid an enclosing clipToBounds: verticalScroll already clips the
 * main axis while allowing the cards' lateral shadows to draw.
 */
@Composable
internal fun PanelScrollRegion(
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
    viewportModifier: Modifier = Modifier,
    background: Color = C.Panel,
    contentPadding: PaddingValues = PaddingValues(top = 0.dp, bottom = 8.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    footerInset: Dp = 0.dp,
    glassFooter: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    BoxWithConstraints(modifier.padding(bottom = 8.dp)) {
        // Keep a reading area even with a wrapped progress message on short landscape windows.
        val floating = glassFooter != null && maxHeight >= 240.dp
        var viewport by remember { mutableStateOf(IntSize.Zero) }
        var measuredFooter by remember(floating) { mutableStateOf(IntSize.Zero) }
        val footerSpace = if (floating && measuredFooter.height > 0) with(LocalDensity.current) {
            measuredFooter.height.toDp() + glassBottomInset + 16.dp
        } else 0.dp
        val ramp = with(LocalDensity.current) { glassFadeInHeight.toPx() }
        // Stop invalidating composition once the top edge is fully visible.
        val topProgress by remember(scrollState, ramp) {
            derivedStateOf { (scrollState.value / ramp).coerceIn(0f, 1f) }
        }
        val effect = rememberPanelEffect(viewport, measuredFooter, topProgress)
        val effectModifier = if (effect != null) Modifier.graphicsLayer { renderEffect = effect } else Modifier
        Column(Modifier.fillMaxSize().then(viewportModifier).onSizeChanged { viewport = it }
            .drawWithCache {
                val top = minOf(glassTopHeight.toPx(), size.height * .2f)
                val header = if (top > 0f) floatingHeaderBrush(background, top) else null
                val bottom = minOf(12.dp.toPx(), size.height / 2f)
                val start = size.height - bottom
                val tail = Brush.verticalGradient(
                    listOf(background.copy(alpha = 0f), background), start, size.height)
                onDrawWithContent {
                    drawContent()
                    if (header != null && topProgress > 0f) {
                        drawRect(header, size = Size(size.width, top), alpha = topProgress)
                    }
                    if (bottom > 0f && scrollState.canScrollForward) {
                        val remaining = scrollState.maxValue - scrollState.value
                        drawRect(tail, topLeft = Offset(0f, start), size = Size(size.width, bottom),
                            alpha = (remaining / bottom).coerceIn(0f, 1f))
                    }
                }
            }.then(effectModifier).background(background)
            .verticalScroll(scrollState).padding(bottom = footerSpace).padding(contentPadding),
            verticalArrangement = verticalArrangement) {
            content()
            if (!floating && glassFooter != null) {
                Box(Modifier.padding(horizontal = footerInset).glassFinish()) { glassFooter() }
            }
        }
        if (floating) {
            Box(Modifier.align(Alignment.BottomCenter).padding(horizontal = footerInset)
                .padding(bottom = glassBottomInset).onSizeChanged { measuredFooter = it }
                .glassFinish()) { glassFooter() }
        }
    }
}

// FlowCat's Prism UI FloatingHeader keeps the first half flat, then samples
// Flutter Curves.easeInOut at eight intervals. This scroll viewport clips at
// the header edge, so the flat half is fully opaque to hide the clip line and
// the content dissolves into the header instead of turning into a blurred
// band. Draw it above the filtered layer so it stays crisp.
internal fun floatingHeaderStops(): List<Pair<Float, Float>> {
    val easing = CubicBezierEasing(.42f, 0f, .58f, 1f)
    val flat = glassTopFlatHeight.value / glassTopHeight.value
    return List(10) { index ->
        val t = (index - 1).coerceAtLeast(0) / 8f
        val position = if (index == 0) 0f else flat + (1f - flat) * t
        position to 1f - easing.transform(t)
    }
}

private fun floatingHeaderBrush(background: Color, height: Float): Brush {
    val stops = floatingHeaderStops()
        .map { (position, alpha) -> position to background.copy(alpha = alpha) }
        .toTypedArray()
    return Brush.verticalGradient(*stops, endY = height)
}
