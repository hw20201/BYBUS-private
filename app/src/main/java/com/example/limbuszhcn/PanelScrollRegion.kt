package com.example.limbuszhcn

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
    contentPadding: PaddingValues = PaddingValues(vertical = 8.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    content: @Composable ColumnScope.() -> Unit
) {
    Box(modifier.padding(vertical = 8.dp)) {
        Column(Modifier.fillMaxSize().then(viewportModifier).drawWithContent {
            drawContent()
            // Fade only an edge with more content beyond it. At either endpoint
            // the first/last line and the complete card outline stay opaque.
            val edge = minOf(12.dp.toPx(), size.height / 2f)
            if (edge > 0f && scrollState.canScrollBackward) {
                drawRect(Brush.verticalGradient(
                    listOf(background, background.copy(alpha = 0f)), 0f, edge),
                    size = Size(size.width, edge))
            }
            if (edge > 0f && scrollState.canScrollForward) {
                val start = size.height - edge
                drawRect(Brush.verticalGradient(
                    listOf(background.copy(alpha = 0f), background), start, size.height),
                    topLeft = Offset(0f, start), size = Size(size.width, edge))
            }
        }.verticalScroll(scrollState).padding(contentPadding),
            verticalArrangement = verticalArrangement, content = content)
    }
}
