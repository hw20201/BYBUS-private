package com.example.limbuszhcn.update

import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files

class GameUpdateRepositoryTest {
    private fun listing(version: String = "1.115.0", pkg: String = PlayListing.PACKAGE): String {
        val record = JSONArray()
        record.put(77, JSONArray().put(pkg))
        record.put(140, JSONArray().put(JSONArray().put(JSONArray().put(version))))
        val root = JSONArray().put(org.json.JSONObject.NULL).put(
            JSONArray().put(org.json.JSONObject.NULL).put(org.json.JSONObject.NULL).put(record))
        return """<script>AF_initDataCallback({key: 'ds:5', hash: '4', data:$root, sideChannel: {}});</script>"""
    }

    @Test fun comparesNumericVersionsRatherThanStringsOrVersionCodes() {
        assertTrue(GameVersion.compare("1.115.0", "1.114.0")!! > 0)
        assertTrue(GameVersion.compare("1.10.0", "1.9.0")!! > 0)
        assertEquals(0, GameVersion.compare("1.10", "1.10.0"))
        assertTrue(GameVersion.compare("1.114.0", "1.115.1")!! < 0)
        for (value in listOf(null, "471", "1.2.beta", "1.9999999.0", "1.-2.0", " 1.2.0"))
            assertNull(GameVersion.compare(value, "1.2.0"))
    }

    @Test fun parsesOnlyTheVerifiedPackageRecord() {
        assertEquals("1.115.0", PlayListing.version("review version 9.999.0" + listing()))
        for (html in listOf(listing(pkg = "other.game"), listing(version = "varies"),
                listing().replace("ds:5", "ds:8"), "<html>Review: 1.115.0</html>",
                listing().replace("</script>", ""))) {
            assertTrue(runCatching { PlayListing.version(html) }.isFailure)
        }
    }

    @Test fun failuresPreserveLastVerifiedVersionButNeverClaimSuccess() {
        val cache = Files.createTempDirectory("game-update-test").resolve("version.properties")
        var now = 1_000_000L
        var fail = false
        var requests = 0
        val repo = GameUpdateRepository(cache, {
            requests++
            if (fail) throw java.io.IOException("offline")
            listing()
        }, { now }, { now })
        val success = repo.refresh()
        assertEquals("1.115.0", success.latestVersion)
        assertNull(success.issue)
        val saved = Files.readAllBytes(cache)
        assertEquals(success, repo.refresh())
        assertEquals(1, requests) // Coalesces a launch with the just-finished status request.
        now += 20_000
        fail = true
        val failure = repo.refresh(force = true)
        assertEquals(success.latestVersion, failure.latestVersion)
        assertEquals(success.checkedAt, failure.checkedAt)
        assertNotNull(failure.issue)
        assertArrayEquals(saved, Files.readAllBytes(cache))
        assertTrue(failure.availableFor("1.114.0"))
        assertFalse(failure.availableFor("1.115.0")) // Re-read after Play update.
        assertFalse(failure.hasVerifiedUpdate("1.114.0", now))
        assertEquals(success, GameUpdateRepository(cache, clock = { now }).cached())
        fail = false
        val retried = repo.refresh(force = true)
        assertNull(retried.issue)
        assertTrue(retried.hasVerifiedUpdate("1.114.0", now))
        assertEquals(3, requests) // Manual retry must not reuse the failure's local cooldown.
    }

    @Test fun malformedNetworkAndCacheAreUnknownRatherThanLatest() {
        val cache = Files.createTempDirectory("game-update-test").resolve("version.properties")
        Files.write(cache, "schema=1\npackage=${PlayListing.PACKAGE}\nversion=1.115.0\ncheckedAt=9999999999".toByteArray())
        val repo = GameUpdateRepository(cache, { "invalid" }, { 1000L })
        assertNull(repo.cached().latestVersion)
        val result = repo.refresh()
        assertNotNull(result.issue)
        assertNull(result.latestVersion)
        assertFalse(result.availableFor("1.114.0"))
    }

    @Test fun cancellationIsNotSilentlyReportedAsNetworkFailure() {
        val cache = Files.createTempDirectory("game-update-test").resolve("version.properties")
        val repo = GameUpdateRepository(cache, { throw java.util.concurrent.CancellationException() })
        assertTrue(runCatching { repo.refresh() }.exceptionOrNull() is java.util.concurrent.CancellationException)
    }

    @Test fun primaryActionRequiresAFreshVerifiedGameUpdate() {
        val now = 2_000_000L
        fun catalog(channel: GameUpdateState) = GameUpdateCatalog(mapOf(GameUpdateSource.GooglePlay to channel))
        val verified = GameUpdateState("1.115.0", now)
        assertTrue(catalog(verified).hasVerifiedUpdate("1.114.0", now))
        assertTrue(catalog(verified.copy(loading = true)).hasVerifiedUpdate("1.114.0", now))
        assertFalse(catalog(verified).hasVerifiedUpdate("1.115.0", now))
        assertFalse(catalog(verified).hasVerifiedUpdate("1.116.0", now))
        assertFalse(catalog(verified).hasVerifiedUpdate(null, now))
        assertFalse(catalog(verified).hasVerifiedUpdate("471", now))
        assertFalse(catalog(verified.copy(issue = "offline")).hasVerifiedUpdate("1.114.0", now))
        assertTrue(catalog(verified).hasVerifiedUpdate("1.114.0", now + GameUpdateState.FRESHNESS_MS - 1))
        assertFalse(catalog(verified).hasVerifiedUpdate("1.114.0", now + GameUpdateState.FRESHNESS_MS))
        assertFalse(catalog(verified.copy(checkedAt = now + 1)).hasVerifiedUpdate("1.114.0", now))
        assertFalse(catalog(verified.copy(checkedAt = 0)).hasVerifiedUpdate("1.114.0", now))
    }

    @Test fun restoredVerifiedCacheStopsChangingThePrimaryActionAtItsExpiry() {
        val cache = Files.createTempDirectory("game-primary-cache-test").resolve("version.properties")
        var now = 2_000_000L
        GameUpdateRepository(cache, { listing() }, { now }).refresh()
        val restored = GameUpdateRepository(cache, clock = { now }).cached()
        assertTrue(restored.hasVerifiedUpdate("1.114.0", now))
        now += GameUpdateState.FRESHNESS_MS
        assertFalse(restored.hasVerifiedUpdate("1.114.0", now))
        assertFalse(GameUpdateRepository(cache, clock = { now }).cached().hasVerifiedUpdate("1.114.0", now))
    }

    @Test fun automaticChecksRefreshAfterCooldownWithoutRepeatingForegroundRequests() {
        val cache = Files.createTempDirectory("game-auto-update-test").resolve("version.properties")
        var now = 2_000_000L
        var requests = 0
        var version = "1.114.0"
        val repo = GameUpdateRepository(cache, {
            requests++
            listing(version)
        }, { now }, { now })
        assertFalse(GameUpdateCatalog(mapOf(GameUpdateSource.GooglePlay to repo.refresh())).hasVerifiedUpdate("1.114.0", now))
        version = "1.115.0"
        now += 60_000
        repo.refresh()
        assertEquals(1, requests)
        now += GameUpdateState.FRESHNESS_MS
        assertTrue(GameUpdateCatalog(mapOf(GameUpdateSource.GooglePlay to repo.refresh())).hasVerifiedUpdate("1.114.0", now))
        assertEquals(2, requests)
    }

    @Test fun installerAttributionDoesNotInventGooglePlayForUnknownOrLocalInstalls() {
        assertEquals("来源未知", GameStores.describe(null, null).label)
        assertEquals("本地安装", GameStores.describe("com.android.shell", "Shell").label)
        assertFalse(GameStores.describe("io.github.gravere.bybus", "BYBUS").canOpen)
        assertEquals("Google Play", GameStores.describe("com.android.vending", null).label)
        assertEquals("其他安装来源", GameStores.describe("new.store", null).label)
        assertEquals("New Store", GameStores.describe("new.store", "New Store").label)
    }
}
