package com.example.limbuszhcn.update

import java.io.IOException
import java.nio.file.Paths
import java.util.concurrent.CancellationException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Test

class IndependentUpdateAuthorizationTest {
    private val target = GameDownloadTarget(true, 514, 514)
    private val part = PlayPart("base", "https://play.googleapis.com/test", 100L, "a".repeat(64), 100L)
    private val offer = GameOffer(517, "1.122.1", 100, true, GameMirror.AuroraPlay, play = PlayPlan(514, listOf(part)))
    private val files = listOf(Paths.get("generation-a/base.apk"), Paths.get("generation-a/UnityDataAssetPack.apk"))
    private val report = GameChannelCheck(offer, offer)

    @Test fun onlyAnInstalledCurrentIndependentCopyMayQueryPlay() {
        assertTrue(target.canCheckAurora)
        for (other in listOf(target.copy(independent = false), target.copy(installed = null),
            target.copy(imported = null), target.copy(installed = 511), target.copy(imported = 517),
            GameDownloadTarget(true, 0, 0), GameDownloadTarget(true, -1, -1))) {
            assertFalse(other.canCheckAurora)
            assertThrows(IllegalArgumentException::class.java) { AuroraGameCheck(other, files, report) }
        }
    }

    @Test fun playResultIsBoundToTheQueriedVersionAndItsExactImmutableFiles() {
        val probe = files.toMutableList()
        val check = AuroraGameCheck(target, probe, report)
        assertSame(offer, check.updateFor(target))
        assertNull(check.updateFor(GameDownloadTarget(true, 511, 511)))
        assertNull(check.updateFor(target.copy(independent = false)))
        probe[0] = Paths.get("generation-b/base.apk")
        check.requireSameFiles(files)
        assertFalse(check.sameFiles(null))
        for (other in listOf(probe, files.reversed(), files.dropLast(1))) {
            assertThrows(IllegalStateException::class.java) { check.requireSameFiles(other) }
        }
    }

    @Test fun aPlayCheckCannotFallBackToAnotherMirrorOrAFilelessBase() {
        val mirror = offer.copy(mirror = GameMirror.AndroidPot, play = null)
        assertThrows(IllegalArgumentException::class.java) { AuroraGameCheck(target, emptyList(), report) }
        assertThrows(IllegalArgumentException::class.java) { AuroraGameCheck(target, files, GameChannelCheck(mirror, offer)) }
        assertThrows(IllegalArgumentException::class.java) { AuroraGameCheck(target, files, GameChannelCheck(offer, mirror)) }
        for (code in listOf(511L, 514L)) {
            val current = AuroraGameCheck(target, files, GameChannelCheck(offer.copy(code = code, size = 0, play = null), null))
            assertEquals(code, current.latestCode)
            assertNull(current.updateFor(target))
        }
    }

    @Test fun onlyAConfirmedIdlePlayUpdateImportsOnceWithoutReview() {
        for (source in GameMirror.entries) for (idle in listOf(true, false, null)) {
            val selected = if (source == GameMirror.AuroraPlay) offer else offer.copy(mirror = source, play = null)
            val authorization = IndependentUpdateAuthorization(target, selected)
            assertEquals(source == GameMirror.AuroraPlay && idle == true,
                authorization.finish(target, offer.code, true, idle))
            assertFalse(authorization.cancel())
            assertThrows(IllegalStateException::class.java) { authorization.finish(target, offer.code, true, true) }
        }
    }

    @Test fun wrongTargetCodeOrDesktopRoutingInvalidatesTheClick() {
        for ((verified, code, independent) in listOf(Triple(null, offer.code, true),
            Triple(target.copy(installed = 511), offer.code, true), Triple(target, 514L, true),
            Triple(target, offer.code, false), Triple(target.copy(independent = false), offer.code, true))) {
            val authorization = IndependentUpdateAuthorization(target, offer)
            assertThrows(IllegalStateException::class.java) { authorization.finish(verified, code, independent, true) }
            assertThrows(IllegalStateException::class.java) { authorization.finish(target, offer.code, true, true) }
        }
    }

    @Test fun cancelledDownloadNeverHandsOffEvenAfterSuccessfulVerification() {
        val authorization = IndependentUpdateAuthorization(target, offer)
        assertTrue(authorization.cancel())
        assertTrue(authorization.cancelled())
        assertFalse(authorization.cancel())
        assertThrows(CancellationException::class.java) { authorization.finish(target, offer.code, true, true) }
    }

    @Test fun cancellationAndImportCannotBothWinTheSameClick() {
        val pool = Executors.newFixedThreadPool(2)
        try {
            repeat(100) {
                val authorization = IndependentUpdateAuthorization(target, offer)
                val gate = CountDownLatch(1)
                val cancel = pool.submit<Boolean> { gate.await(); authorization.cancel() }
                val handoff = pool.submit<Boolean> {
                    gate.await()
                    try { authorization.finish(target, offer.code, true, true) }
                    catch (_: CancellationException) { false }
                }
                gate.countDown()
                assertNotEquals(cancel.get(5, TimeUnit.SECONDS), handoff.get(5, TimeUnit.SECONDS))
                assertEquals(cancel.get(), authorization.cancelled())
            }
        } finally { pool.shutdownNow() }
    }

    @Test fun playErrorsNeverExposeSignedUrlsEvenDuringCancellationOrLowStorage() {
        val detail = "https://play.googleapis.com/download?token=private"
        val network = IOException(detail)
        val storage = IOException(detail, IOException("ENOSPC $detail"))
        val failures = listOf(auroraDownloadError(network, false), auroraDownloadError(storage, false),
            auroraDownloadError(network, true), auroraDownloadError(CancellationException(detail), false))
        failures.forEach {
            assertNull(it.cause)
            assertFalse(it.stackTraceToString().contains("token=private"))
        }
        assertTrue("重新检查" in failures[0].message.orEmpty())
        assertTrue("空间不足" in failures[1].message.orEmpty())
        assertTrue(failures.drop(2).all { it is CancellationException })
    }
}
