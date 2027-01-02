package com.example.limbuszhcn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeLayoutTest {
    @Test fun smallPortraitKeepsSixShortCardsAndBottomActionVisible() {
        val layout = homeLayout(320f, 480f, 1f)
        assertFits(320f, 480f, layout)
        assertFalse(layout.sideBySide)
        assertEquals(2, layout.columns)
        assertTrue(layout.cardHeight <= layout.cardWidth * .6f)
        assertTrue(layout.buttonSize >= 96f)
    }

    @Test fun standardPortraitKeepsTheVersionAndLargeLaunchButton() {
        val layout = homeLayout(360f, 640f, 1f)
        assertFits(360f, 640f, layout)
        assertTrue(layout.showSubtitle)
        assertTrue(layout.buttonSize >= 128f)
        assertTrue(layout.cardHeight <= layout.cardWidth * .6f)
    }

    @Test fun shortLandscapePlacesAllFeaturesBesideTheLaunchAction() {
        val layout = homeLayout(640f, 320f, 1f)
        assertFits(640f, 320f, layout)
        assertTrue(layout.sideBySide)
        assertEquals(3, layout.columns)
        assertEquals(2, layout.rows)
        assertTrue(layout.buttonSize >= 96f)
    }

    @Test fun doubleFontScalePreservesFeatureLabelsAndActionWithinEachViewport() {
        for ((width, height) in listOf(320f to 400f, 360f to 400f, 320f to 480f, 360f to 640f, 640f to 320f)) {
            val layout = homeLayout(width, height, 2f)
            assertFits(width, height, layout)
            assertTrue(layout.featureFontSize * 2f * 5f + 16f <= layout.cardWidth + .01f)
            assertTrue(layout.cardHeight >= 20f + 4f + layout.featureLineHeight * 2f + 8f)
            assertTrue(layout.buttonSize >= 24f + 4f + 18f * 2f + 16f)
            assertTrue(layout.headerHeight >= 24f * 2f)
        }
    }

    @Test fun independentStatusTargetDoesNotCoverLaunchOrItsText() {
        assertTrue(HomeStatus.Face < 36f && HomeStatus.Touch >= 48f)
        for ((width, height) in listOf(280f to 480f, 320f to 400f, 360f to 640f, 412f to 850f,
            480f to 320f, 640f to 320f, 900f to 430f, 1280f to 720f)) {
            for (scale in listOf(1f, 1.3f, 2f)) {
                val layout = homeLayout(width, height, scale)
                val textRight = if (layout.sideBySide)
                    (width - layout.contentWidth) / 2f + layout.gridWidth + layout.sectionGap + layout.actionWidth
                else (width + layout.statusTextWidth) / 2f
                assertTrue(textRight <= width - HomeStatus.Clearance + .01f)
                if (!layout.sideBySide) assertTrue(layout.statusTextWidth >= layout.buttonSize)
            }
        }
    }

    private fun assertFits(width: Float, height: Float, layout: HomeLayout) {
        assertEquals(6, layout.rows * layout.columns)
        assertTrue(layout.cardWidth > 0f && layout.cardHeight >= 48f)
        assertTrue(layout.contentWidth + 2f * layout.horizontalPadding <= width + .01f)
        assertTrue(layout.bodyHeight + layout.headerHeight + layout.sectionGap + 2f * layout.verticalPadding <= height + .01f)
        if (layout.sideBySide) {
            assertTrue(layout.gridWidth + layout.sectionGap + layout.actionWidth <= layout.contentWidth + .01f)
            assertTrue(layout.gridHeight <= layout.bodyHeight + .01f)
            assertTrue(layout.actionHeight <= layout.bodyHeight + .01f)
        } else {
            assertTrue(layout.gridHeight + layout.sectionGap + layout.actionHeight <= layout.bodyHeight + .01f)
        }
        assertTrue(layout.buttonSize <= layout.actionWidth)
    }
}
