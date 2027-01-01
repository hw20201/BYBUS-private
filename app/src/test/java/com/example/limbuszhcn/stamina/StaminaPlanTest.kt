package com.example.limbuszhcn.stamina

import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Test

class StaminaPlanTest {
    private val now = 1_800_000_000_000L
    private val enabled = StaminaPlan(enabled = true)

    @Test fun optInIsRequiredEvenForLateGameReports() {
        val off = StaminaPlan()
        assertNull(off.calibrate(1, 2, 25, now))
        assertEquals(off, off.observe(1, 2, now))
        assertFalse(off.canDeliver(0, now))
    }

    @Test fun firstPointMayTakeLessThanSixMinutes() {
        val plan = enabled.calibrate(118, 120, 90, now)!!
        assertTrue(plan.manual)
        assertEquals(now + 450_000, plan.dueAtMillis)
        assertEquals(now + 1_000, enabled.calibrate(0, 1, 1, now)?.dueAtMillis)
        assertEquals(now + 999 * 360_000L, enabled.calibrate(0, 999, null, now)?.dueAtMillis)
    }

    @Test fun badInputCannotReplaceThePendingReminder() {
        val plan = enabled.observe(118, 120, now)
        for ((value, max) in listOf(-1 to 10, 0 to 0, 0 to 1000, 1000 to 120)) {
            assertNull(plan.calibrate(value, max, null, now))
            assertEquals(plan, plan.observe(value, max, now))
        }
        assertNull(plan.calibrate(120, 120, null, now))
        assertNull(plan.calibrate(121, 120, null, now))
        assertNull(plan.calibrate(1, 2, 0, now))
        assertNull(plan.calibrate(1, 2, 361, now))
    }

    @Test fun newerGameSpendsAndRefillsReplaceTheTimeButRepeatsDoNot() {
        val plan = enabled.observe(118, 120, now)
        assertEquals(now + 720_000, plan.dueAtMillis)
        assertEquals(plan, plan.observe(118, 120, now + 10_000))
        val spent = plan.observe(98, 120, now + 20_000)
        assertEquals(now + 20_000 + 22 * 360_000L, spent.dueAtMillis)
        val refill = spent.observe(117, 120, now + 30_000)
        assertEquals(now + 30_000 + 3 * 360_000L, refill.dueAtMillis)
        assertFalse(refill.manual)
        assertNull(refill.observe(120, 120, now + 40_000).dueAtMillis)
        assertNull(refill.observe(140, 120, now + 40_000).dueAtMillis)
    }

    @Test fun manualTimeSurvivesDuplicateGameReadAndNaturalTick() {
        val manual = enabled.observe(118, 120, now).calibrate(118, 120, 90, now)!!
        assertEquals(manual, manual.observe(118, 120, now + 2_000))
        val tick = manual.observe(119, 120, now + 90_000)
        assertEquals(manual.dueAtMillis, tick.dueAtMillis)
        assertTrue(tick.manual)
        assertFalse(tick.observe(99, 120, now + 100_000).manual)
    }

    @Test fun cancelSurvivesRestartUntilANewSpendOrRefill() {
        val cancelled = enabled.observe(105, 120, now).cancel()
        assertTrue(cancelled.enabled)
        assertNull(cancelled.observe(105, 120, now + 2_000).dueAtMillis)
        val tick = cancelled.observe(106, 120, now + 60_000)
        assertNull(tick.dueAtMillis)
        assertNotNull(tick.observe(86, 120, now + 62_000).dueAtMillis)
        assertNotNull(tick.observe(115, 120, now + 62_000).dueAtMillis)
    }

    @Test fun alarmMustMatchBeDueAndStillBePending() {
        val old = enabled.calibrate(4, 5, 1, now)!!
        val updated = old.calibrate(4, 5, 2, now)!!
        val due = updated.dueAtMillis!!
        assertFalse(updated.canDeliver(old.dueAtMillis!!, due + 1))
        assertFalse(updated.canDeliver(due, due - 1))
        assertTrue(updated.canDeliver(due, due))
        assertTrue(updated.canDeliver(due, due + 60_000))
        assertFalse(updated.cancel().canDeliver(due, due + 1))
    }

    @Test fun privateFileRoundTripsReplacementCancelAndDisable() {
        val dir = Files.createTempDirectory("stamina")
        try {
            val store = StaminaStore(dir)
            assertEquals(StaminaPlan(), store.read())
            val game = enabled.observe(101, 120, now)
            val calibrated = game.calibrate(100, 120, 35, now)!!
            for (plan in listOf(game, calibrated, calibrated.cancel(), StaminaPlan())) {
                store.write(plan)
                assertEquals(plan, StaminaStore(dir).read())
            }
            store.write(game)
            Files.write(store.path, "{broken".toByteArray())
            assertEquals(StaminaPlan(), store.read())
        } finally {
            dir.toFile().deleteRecursively()
        }
    }
}
