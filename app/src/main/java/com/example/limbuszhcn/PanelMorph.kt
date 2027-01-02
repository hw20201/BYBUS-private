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

    // A small icon needs more space before the full page can appear behind it.
    // Use the same clock in either direction, including a back press during entry.
    fun contentProgress(progress: Float, fromBadge: Boolean): Float {
        val p = progress.coerceIn(0f, 1f)
        return if (fromBadge) p * p * (2f - p) else p
    }

    // Overlap the low-opacity tails so a reversal never shows an empty shell.
    fun contentAlpha(progress: Float): Float = smoothStep(.20f, .44f, progress)

    /** The icon and title travel inside the shell instead of appearing at the fixed home position. */
    fun sourceContentAlpha(progress: Float): Float = 1f - smoothStep(.08f, .32f, progress)

    fun sourceContentScale(progress: Float): Float = .88f + .12f * sourceContentAlpha(progress)

    /**
     * The capsule's soft relief is visible at the capsule endpoint and fades
     * as the shell grows; the panel's elevation shadow fades in afterwards.
     * Both ends therefore hand over without a shadow appearing or vanishing.
     */
    fun reliefAlpha(progress: Float): Float = 1f - smoothStep(.10f, .55f, progress)

    fun panelElevation(progress: Float): Float = smoothStep(.30f, 1f, progress)

    private fun smoothStep(start: Float, end: Float, value: Float): Float {
        val fraction = ((value - start) / (end - start)).coerceIn(0f, 1f)
        return fraction * fraction * (3f - 2f * fraction)
    }
}
