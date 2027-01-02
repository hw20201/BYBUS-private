package com.example.limbuszhcn

import androidx.compose.animation.core.spring
import androidx.compose.runtime.MonotonicFrameClock
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PanelMorphTest {
    private val capsule = PanelMorphBounds(24f, 168f, 156f, 48f)
    private val panel = PanelMorphBounds(0f, 48f, 392f, 728f)

    @Test fun smallBadgeCrossfadeIsContinuousAndDoesNotFlashThePageAtTheEndpoint() {
        val p = (0..100).map { PanelMorph.contentProgress(it / 100f, true) }
        assertEquals(0f, p.first(), 0f)
        assertEquals(1f, p.last(), 0f)
        assertTrue(p.zipWithNext().all { (a, b) -> b >= a && b - a < .02f })
        assertEquals(0f, PanelMorph.contentAlpha(p[30]), 0f)
        assertTrue(p.all { PanelMorph.contentAlpha(it) + PanelMorph.sourceContentAlpha(it) >= .3f })
        assertEquals(.3f, PanelMorph.contentProgress(.3f, false), 0f)
    }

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
        assertEquals(.5f, PanelMorph.contentAlpha(.32f), .001f)
        assertEquals(1f, PanelMorph.contentAlpha(.82f), .001f)
        assertEquals(1f, PanelMorph.contentAlpha(1f), .001f)
    }

    @Test
    fun capsuleLabelReturnsAtTheEndpoint() {
        assertEquals(1f, PanelMorph.sourceContentAlpha(0f), .001f)
        assertEquals(1f, PanelMorph.sourceContentScale(0f), .001f)
        assertEquals(0f, PanelMorph.sourceContentAlpha(.32f), .001f)
        assertEquals(.88f, PanelMorph.sourceContentScale(.32f), .001f)
        assertEquals(0f, PanelMorph.sourceContentAlpha(1f), .001f)
    }

    @Test
    fun contentsCrossfadeWithoutBlankFramesOrTwoProminentLabels() {
        var priorPanelAlpha = 0f
        var priorSourceAlpha = 1f
        var priorSourceScale = 1f
        for (step in 0..100) {
            val progress = step / 100f
            val sourceAlpha = PanelMorph.sourceContentAlpha(progress)
            val sourceScale = PanelMorph.sourceContentScale(progress)
            val panelAlpha = PanelMorph.contentAlpha(progress)
            assertTrue(sourceAlpha <= priorSourceAlpha)
            assertTrue(panelAlpha >= priorPanelAlpha)
            assertTrue("Empty shell at $progress", sourceAlpha + panelAlpha >= .3f)
            assertTrue("Competing labels at $progress", minOf(sourceAlpha, panelAlpha) <= .25f)
            assertTrue(sourceScale <= priorSourceScale)
            priorPanelAlpha = panelAlpha
            priorSourceAlpha = sourceAlpha
            priorSourceScale = sourceScale
        }
    }

    @Test
    fun earlyReturnDoesNotCarryEntryVelocityAwayFromTheCapsule() = runBlocking(MotionClock()) {
        val transition = PanelMorphTransition()
        transition.presentation.animateTo(1f, spring(stiffness = 520f)) {
            if (value > .1f && !transition.closing) {
                assertTrue(velocity > 0f)
                transition.returnToCapsule()
            }
        }
        assertTrue(transition.closing)
        assertEquals(0f, transition.exitVelocity, 0f)
    }

    @Test
    fun shortFlickCannotSendThePanelFurtherDownDuringRebound() {
        lateinit var drag: DetailPanelDrag
        val clock = MotionClock { assertTrue(drag.offset in 0f..8f) }
        runBlocking(clock) {
            drag = DetailPanelDrag(this, 600f)
            drag.drag(8f)
            drag.rebound(12000f)
        }
        assertEquals(0f, drag.offset, 0f)
    }

    private class MotionClock(private val beforeFrame: () -> Unit = {}) : MonotonicFrameClock {
        private var time = 0L
        override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R {
            beforeFrame()
            time += 16_000_000L
            return onFrame(time)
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
        assertEquals(0f, PanelMorph.sourceContentAlpha(2f), .001f)
        assertEquals(.88f, PanelMorph.sourceContentScale(2f), .001f)
    }

    @Test
    fun capsuleReliefHandsOverToPanelElevationWithoutGaps() {
        assertEquals(1f, PanelMorph.reliefAlpha(0f), .001f)
        assertEquals(0f, PanelMorph.reliefAlpha(1f), .001f)
        assertEquals(0f, PanelMorph.panelElevation(0f), .001f)
        assertEquals(1f, PanelMorph.panelElevation(1f), .001f)
        var priorRelief = 1f
        var priorElevation = 0f
        for (step in 0..100) {
            val p = step / 100f
            val relief = PanelMorph.reliefAlpha(p)
            val elevation = PanelMorph.panelElevation(p)
            assertTrue(relief <= priorRelief)
            assertTrue(elevation >= priorElevation)
            assertTrue(relief in 0f..1f && elevation in 0f..1f)
            // At every frame at least one of the two shadows is carrying the shell.
            assertTrue("Shadow gap at $p", relief > 0f || elevation > 0f)
            priorRelief = relief
            priorElevation = elevation
        }
    }

    @Test
    fun floatingHeaderFollowsFlowCatCurve() {
        val stops = floatingHeaderStops()
        assertEquals(10, stops.size)
        assertEquals(0f, stops.first().first, .0001f)
        assertEquals(1f, stops.first().second, .0001f)
        val flat = glassTopFlatHeight.value / glassTopHeight.value
        assertEquals(flat, stops[1].first, .0001f)
        assertEquals(1f, stops[1].second, .0001f)
        assertEquals(1f, stops.last().first, .0001f)
        assertEquals(0f, stops.last().second, .0001f)
        var prior = 1f
        for ((_, alpha) in stops) {
            assertTrue(alpha <= prior)
            prior = alpha
        }
        // Eight equal fade intervals after the flat lead-in, matching Prism UI.
        for (i in 2 until stops.size) {
            assertEquals(stops[i - 1].first + (1f - flat) / 8f, stops[i].first, .0001f)
        }
    }
}
