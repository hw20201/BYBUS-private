package com.example.limbuszhcn

internal object HomeStatus {
    const val Face = 32f
    const val Touch = 48f
    const val Margin = 8f
    const val Clearance = Touch + Margin
}

internal data class HomeLayout(
    val columns: Int,
    val sideBySide: Boolean,
    val horizontalPadding: Float,
    val verticalPadding: Float,
    val sectionGap: Float,
    val cardGap: Float,
    val headerHeight: Float,
    val contentWidth: Float,
    val bodyHeight: Float,
    val gridWidth: Float,
    val cardHeight: Float,
    val buttonSize: Float,
    val statusTextWidth: Float,
    val statusHeight: Float,
    val statusLines: Int,
    val featureFontSize: Float,
    val showSubtitle: Boolean
) {
    val rows: Int get() = 6 / columns
    val cardWidth: Float get() = (gridWidth - cardGap * (columns - 1)) / columns
    val gridHeight: Float get() = cardHeight * rows + cardGap * (rows - 1)
    val actionWidth: Float get() = buttonSize + 24f
    val actionHeight: Float get() = buttonSize + 6f + statusHeight
    val featureLineHeight: Float get() = featureFontSize + 2f
}

internal fun homeLayout(width: Float, height: Float, fontScale: Float): HomeLayout {
    val scale = fontScale.coerceAtLeast(.5f)
    val sideBySide = width > height && width >= 480f
    val horizontalPadding = if (width < 360f || sideBySide) 16f else 24f
    val verticalPadding = if (height < 440f) 8f else if (height < 560f) 10f else 16f
    val sectionGap = if (height < 440f) 8f else if (height < 560f) 10f else 16f
    val cardGap = if (height < 440f) 8f else if (height < 560f) 12f else 14f
    val contentWidth = (width - horizontalPadding * 2).coerceIn(1f, 760f)
    val showSubtitle = !sideBySide && height >= 560f && scale <= 1.5f
    val headerHeight = if (showSubtitle) (40f * scale).coerceAtLeast(52f) else (24f * scale).coerceAtLeast(32f)
    val bodyHeight = (height - verticalPadding * 2 - headerHeight - sectionGap).coerceAtLeast(1f)
    val statusLines = if (sideBySide) 3 else 1
    val statusHeight = 14f * scale * statusLines
    val desiredButtonSize = if (!sideBySide && height >= 600f) 136f else 112f
    val minimumButtonSize = (24f + 4f + 18f * scale + 16f).coerceAtLeast(96f)
    val sideButtonSize = minOf(desiredButtonSize, (bodyHeight - statusHeight - 6f).coerceAtLeast(1f))
    val statusSpace = (HomeStatus.Clearance - (width - contentWidth) / 2f).coerceAtLeast(0f)
    val statusTextWidth = (contentWidth - 2f * statusSpace).coerceAtLeast(1f)
    val gridWidth = if (sideBySide) (contentWidth - sideButtonSize - 24f - sectionGap - statusSpace).coerceAtLeast(1f) else contentWidth
    val columns = if (gridWidth >= if (sideBySide) 420f else 552f) 3 else 2
    val rows = 6 / columns
    val cardWidth = (gridWidth - cardGap * (columns - 1)) / columns
    val horizontalFeatureFontSize = minOf(14f, (cardWidth - 20f) / (5f * scale)).coerceAtLeast(10f)
    val minimumCardHeight = (20f + 4f + (horizontalFeatureFontSize + 2f) * scale + 8f).coerceAtLeast(56f)
    val desiredCardHeight = (cardWidth * .5f).coerceIn(56f, 88f).coerceAtLeast(minimumCardHeight)
    val maximumGridHeight = if (sideBySide) bodyHeight else bodyHeight - sectionGap - minimumButtonSize - statusHeight - 6f
    val cardHeight = minOf(desiredCardHeight, (maximumGridHeight - cardGap * (rows - 1)) / rows).coerceAtLeast(1f)
    // In short windows large text must fit the same compact capsule, rather than
    // increasing the grid height and pushing the launch button offscreen.
    val featureFontSize = minOf(horizontalFeatureFontSize, (cardHeight - 32f) / scale - 2f).coerceAtLeast(10f)
    val gridHeight = cardHeight * rows + cardGap * (rows - 1)
    val buttonSize = if (sideBySide) sideButtonSize else minOf(desiredButtonSize,
        (bodyHeight - sectionGap - gridHeight - statusHeight - 6f).coerceAtLeast(1f))
    return HomeLayout(columns, sideBySide, horizontalPadding, verticalPadding, sectionGap, cardGap,
        headerHeight, contentWidth, bodyHeight, gridWidth, cardHeight, buttonSize, statusTextWidth, statusHeight, statusLines,
        featureFontSize, showSubtitle)
}
