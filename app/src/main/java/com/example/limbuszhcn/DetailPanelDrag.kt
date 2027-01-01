package com.example.limbuszhcn

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal object DetailPanelDragPolicy {
    /** Move the top edge past the viewport, including the gap below a centered panel. */
    fun travel(viewportHeight: Float, panelHeight: Float, centered: Boolean): Float =
        if (centered) (viewportHeight.coerceAtLeast(panelHeight) + panelHeight) / 2f else panelHeight

    fun scrimFraction(offset: Float, travel: Float): Float =
        if (travel <= 0f) 1f else (1f - offset / travel).coerceIn(0f, 1f)

    fun offset(current: Float, delta: Float, height: Float): Float =
        (current + delta).coerceIn(0f, height.coerceAtLeast(0f))

    /** Distances and velocity are in dp, independent of display density. */
    fun dismiss(distance: Float, height: Float, velocity: Float): Boolean {
        if (velocity < -200f) return false
        return distance >= (height * .2f).coerceIn(64f, 112f) ||
            (distance >= 24f && velocity >= 1000f)
    }
}

@Stable
internal class DetailPanelDrag(private val scope: CoroutineScope, private val travel: Float) {
    var offset by mutableFloatStateOf(0f)
        private set
    private var animation: Job? = null
    val scrimFraction: Float get() = DetailPanelDragPolicy.scrimFraction(offset, travel)

    fun stop() { animation?.cancel(); animation = null }
    fun reset() { stop(); offset = 0f }

    fun drag(delta: Float): Float {
        stop()
        val before = offset
        offset = DetailPanelDragPolicy.offset(before, delta, travel)
        return offset - before
    }

    fun rebound(velocity: Float) {
        stop()
        if (offset == 0f) return
        animation = scope.launch {
            // A short downward flick must not travel farther after release.
            animate(offset, 0f, initialVelocity = velocity.coerceAtMost(0f), animationSpec = spring(stiffness = 600f)) { value, _ ->
                offset = value.coerceIn(0f, offset)
            }
        }
    }

    /** Carry the release velocity down to the window edge without reversing into the capsule. */
    suspend fun slideOut(velocity: Float) {
        stop()
        animate(offset, travel, initialVelocity = velocity.coerceAtLeast(0f),
            animationSpec = spring(stiffness = 520f, visibilityThreshold = 1f)) { value, _ ->
            offset = value.coerceIn(offset, travel)
        }
    }
}
