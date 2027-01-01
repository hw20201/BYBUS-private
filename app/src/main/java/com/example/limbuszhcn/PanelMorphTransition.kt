package com.example.limbuszhcn

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** A source is rendered inside the moving shell; the home copy stays hidden until arrival. */
internal data class PanelMorphSource(
    val title: String,
    val glyph: Glyph,
    val fontSize: Float,
    val lineHeight: Float,
    val launchControl: Boolean = false,
    val busy: Boolean = false,
    val update: Boolean = false
)

/** One clock and one visible shell own the complete trip between capsule and panel. */
@Stable
internal class PanelMorphTransition {
    val presentation = Animatable(0f)
    var source by mutableStateOf<PanelMorphSource?>(null)
    var ownsSource by mutableStateOf(false)
}
