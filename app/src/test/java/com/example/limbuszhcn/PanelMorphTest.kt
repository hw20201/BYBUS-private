package com.example.limbuszhcn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PanelMorphTest {
    private val capsule = PanelMorphBounds(24f, 168f, 156f, 48f)
    private val panel = PanelMorphBounds(0f, 48f, 392f, 728f)

    @Test
    fun startsAtTheActualCapsuleBoundsAndRadius() {
        val frame = PanelMorph.frame(capsule, panel, 0f, 28f)
        assertEquals(capsule, frame.bounds)
        assertEquals(24f, frame.cornerRadius, .001f)
    }

    @Test
    fun finishesAtTheFullPanelBoundsAndRadius() {
        val frame = PanelMorph.frame(capsule, panel, 1f, 28f)
        assertEquals(panel, frame.bounds)
        assertEquals(28f, frame.cornerRadius, .001f)
    }

    @Test
    fun interpolatesPositionDimensionsAndShapeTogether() {
        val frame = PanelMorph.frame(capsule, panel, .5f, 28f)
        assertEquals(PanelMorphBounds(12f, 108f, 274f, 388f), frame.bounds)
        assertEquals(26f, frame.cornerRadius, .001f)
        assertTrue(frame.bounds.width > capsule.width && frame.bounds.width < panel.width)
        assertTrue(frame.bounds.height > capsule.height && frame.bounds.height < panel.height)
    }

    @Test
    fun rootCoordinatesAreConvertedToTheOverlayOrigin() {
        assertEquals(PanelMorphBounds(14f, 140f, 156f, 48f), capsule.relativeTo(10f, 28f))
    }

    @Test
    fun closingRetracesTheSameBoundsWithoutChangingTheSource() {
        val opening = (0..10).map { step -> PanelMorph.frame(capsule, panel, step / 10f, 28f) }
        val closing = (10 downTo 0).map { step -> PanelMorph.frame(capsule, panel, step / 10f, 28f) }
        assertEquals(opening, closing.reversed())
        assertEquals(capsule, closing.last().bounds)
    }

    @Test
    fun progressAndCornerRadiusStayWithinTheirBounds() {
        assertEquals(PanelMorph.frame(capsule, panel, 0f, 28f), PanelMorph.frame(capsule, panel, -1f, 28f))
        assertEquals(PanelMorph.frame(capsule, panel, 1f, 28f), PanelMorph.frame(capsule, panel, 2f, 28f))
        val smallPanel = PanelMorphBounds(0f, 0f, 30f, 20f)
        assertEquals(10f, PanelMorph.frame(capsule, smallPanel, 1f, 28f).cornerRadius, .001f)
    }

    @Test
    fun panelContentsAppearOnlyAfterTheCapsuleStartsExpanding() {
        assertEquals(0f, PanelMorph.contentAlpha(0f), .001f)
        assertEquals(0f, PanelMorph.contentAlpha(.2f), .001f)
        assertEquals(.5f, PanelMorph.contentAlpha(.5f), .001f)
        assertEquals(1f, PanelMorph.contentAlpha(.8f), .001f)
        assertEquals(1f, PanelMorph.contentAlpha(1f), .001f)
    }

    @Test
    fun realCapsuleContentsAreRestoredBeforeTheOverlayIsRemoved() {
        assertEquals(1f, PanelMorph.sourceContentAlpha(0f), .001f)
        assertEquals(1f, PanelMorph.sourceContentScale(0f), .001f)
        assertEquals(0f, PanelMorph.surfaceAlpha(0f), .001f)
        assertEquals(0f, PanelMorph.sourceContentAlpha(.32f), .001f)
        assertEquals(.88f, PanelMorph.sourceContentScale(.32f), .001f)
        assertEquals(1f, PanelMorph.surfaceAlpha(.32f), .001f)
        assertEquals(0f, PanelMorph.sourceContentAlpha(1f), .001f)
    }

    @Test
    fun capsuleAndPanelCrossfadeMonotonicallyFromTheSameProgress() {
        var priorSurfaceAlpha = 0f
        var priorSourceScale = 1f
        for (step in 0..100) {
            val progress = step / 100f
            val sourceAlpha = PanelMorph.sourceContentAlpha(progress)
            val sourceScale = PanelMorph.sourceContentScale(progress)
            val surfaceAlpha = PanelMorph.surfaceAlpha(progress)
            assertEquals(1f, sourceAlpha + surfaceAlpha, .001f)
            assertTrue(surfaceAlpha >= priorSurfaceAlpha)
            assertTrue(sourceScale <= priorSourceScale)
            priorSurfaceAlpha = surfaceAlpha
            priorSourceScale = sourceScale
        }
    }

    @Test
    fun sourceFadeSettlesGentlyAtBothEnds() {
        assertEquals(1f, PanelMorph.sourceContentAlpha(.001f), .0001f)
        assertEquals(0f, PanelMorph.sourceContentAlpha(.319f), .0001f)
        assertEquals(1f, PanelMorph.sourceContentScale(.001f), .0001f)
        assertEquals(.88f, PanelMorph.sourceContentScale(.319f), .0001f)
    }

    @Test
    fun sourceFadeAndScaleClampOutOfRangeProgress() {
        assertEquals(1f, PanelMorph.sourceContentAlpha(-1f), .001f)
        assertEquals(1f, PanelMorph.sourceContentScale(-1f), .001f)
        assertEquals(0f, PanelMorph.surfaceAlpha(-1f), .001f)
        assertEquals(0f, PanelMorph.sourceContentAlpha(2f), .001f)
        assertEquals(.88f, PanelMorph.sourceContentScale(2f), .001f)
        assertEquals(1f, PanelMorph.surfaceAlpha(2f), .001f)
    }
}
