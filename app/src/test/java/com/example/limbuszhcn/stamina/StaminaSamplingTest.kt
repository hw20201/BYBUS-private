package com.example.limbuszhcn.stamina

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StaminaSamplingTest {
    private var enabled = false
    private var value = packed(0, 120)
    private var accept = true
    private val requests = mutableListOf<Boolean>()
    private val reports = mutableListOf<Pair<Int, Int>>()
    private val samples = StaminaSampling(
        enabled = { enabled },
        read = { requests += it; value },
        report = { current, max -> reports += current to max; accept }
    )

    @Test fun offNeverReadsAndOptingOutClearsTheNativeRequest() {
        samples.poll()
        samples.pause()
        assertTrue(requests.isEmpty())
        enabled = true
        samples.poll()
        enabled = false
        value = packed(100, 120)
        samples.poll()
        samples.poll()
        samples.pause()
        assertEquals(listOf(true, false), requests)
        assertEquals(listOf(0 to 120), reports)
    }

    @Test fun unavailableAndMalformedValuesNeverReplaceTheLastReading() {
        enabled = true
        samples.poll()
        for (invalid in listOf(0L, packed(-1, 120), packed(1000, 120), packed(10, 0), packed(10, 1000))) {
            value = invalid
            samples.poll()
        }
        value = packed(0, 120)
        samples.poll()
        value = packed(150, 120)
        samples.poll()
        assertEquals(listOf(0 to 120, 150 to 120), reports)
    }

    @Test fun retriesRejectedReportsThenOnlyForwardsChangesUntilPause() {
        enabled = true
        accept = false
        samples.poll()
        accept = true
        samples.poll()
        samples.poll()
        value = packed(0, 121)
        samples.poll()
        value = packed(1, 121)
        samples.pause()
        assertEquals(false, requests.last())
        assertEquals(listOf(0 to 120, 0 to 120, 0 to 121, 1 to 121), reports)
        samples.poll()
        assertEquals(5, reports.size)
    }

    @Test fun missingNativeLibraryOrHostDoesNotBreakLaterPolls() {
        var reads = 0
        var attempts = 0
        val sampling = StaminaSampling(
            enabled = { true },
            read = { if (++reads == 1) throw UnsatisfiedLinkError() else packed(100, 120) },
            report = { _, _ -> if (++attempts == 1) error("host unavailable") else true }
        )
        repeat(4) { sampling.poll() }
        assertEquals(4, reads)
        assertEquals(2, attempts)
    }

    private fun packed(current: Int, maximum: Int) = (current.toLong() shl 32) or maximum.toLong()
}
