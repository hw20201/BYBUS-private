package com.example.limbuszhcn

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
    val update: Boolean = false,
    val badgeSize: Float = 0f,
    val failed: Boolean = false,
    val ready: Boolean = false
)

/** One clock and one visible shell own the complete trip between capsule and panel. */
@Stable
internal class PanelMorphTransition {
    val presentation = Animatable(0f)
    var source by mutableStateOf<PanelMorphSource?>(null)
    var ownsSource by mutableStateOf(false)

    // The first close wins, including when a cancelled drag delivers onDragStopped.
    private enum class Exit { Capsule, Slide }
    private var exit by mutableStateOf<Exit?>(null)
    val closing get() = exit != null
    val sliding get() = exit == Exit.Slide
    var exitVelocity by mutableFloatStateOf(0f)
        private set

    fun returnToCapsule() {
        if (closing) return
        // A back press during entry must not keep expanding the panel.
        exitVelocity = presentation.velocity.coerceAtMost(0f)
        exit = Exit.Capsule
    }

    fun slideDown(velocityPxPerSecond: Float) {
        if (closing) return
        exitVelocity = velocityPxPerSecond
        exit = Exit.Slide
    }
}
