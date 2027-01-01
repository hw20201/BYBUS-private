package com.example.limbuszhcn

internal data class PanelMorphBounds(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float
) {
    fun relativeTo(originLeft: Float, originTop: Float): PanelMorphBounds =
        copy(left = left - originLeft, top = top - originTop)
}

internal data class PanelMorphFrame(val bounds: PanelMorphBounds, val cornerRadius: Float)

internal object PanelMorph {
    fun frame(
        source: PanelMorphBounds,
        destination: PanelMorphBounds,
        progress: Float,
        panelCornerRadius: Float
    ): PanelMorphFrame {
        val fraction = progress.coerceIn(0f, 1f)
        fun interpolate(start: Float, end: Float): Float = start + (end - start) * fraction
        val sourceRadius = minOf(source.width, source.height).coerceAtLeast(0f) / 2f
        val targetRadius = panelCornerRadius.coerceIn(0f, minOf(destination.width, destination.height).coerceAtLeast(0f) / 2f)
        return PanelMorphFrame(
            PanelMorphBounds(
                interpolate(source.left, destination.left),
                interpolate(source.top, destination.top),
                interpolate(source.width, destination.width),
                interpolate(source.height, destination.height)
            ),
            interpolate(sourceRadius, targetRadius)
        )
    }

    fun contentAlpha(progress: Float): Float = ((progress - .2f) / .6f).coerceIn(0f, 1f)

    /** Ease to the real capsule before removing the overlay, with no endpoint swap. */
    fun sourceContentAlpha(progress: Float): Float {
        val fraction = (progress / .32f).coerceIn(0f, 1f)
        return 1f - fraction * fraction * (3f - 2f * fraction)
    }

    fun sourceContentScale(progress: Float): Float = .88f + .12f * sourceContentAlpha(progress)
    fun surfaceAlpha(progress: Float): Float = 1f - sourceContentAlpha(progress)
}
