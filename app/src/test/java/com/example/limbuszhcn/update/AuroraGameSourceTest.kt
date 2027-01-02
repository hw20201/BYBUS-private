package com.example.limbuszhcn.update

import com.aurora.gplayapi.model.AppFile
import com.aurora.gplayapi.model.AppFileCompression
import com.aurora.gplayapi.model.AppFilePatch
import com.aurora.gplayapi.model.CompressionFormat
import java.net.URL
import java.nio.file.Files
import java.security.MessageDigest
import java.util.concurrent.CancellationException
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AuroraGameSourceTest {
    @get:Rule val folder = TemporaryFolder()
    private val target = GameDownloadTarget(true, 514, 514)
    private val names = listOf("base", "UnityDataAssetPack", "config.arm64_v8a")
    private val paths by lazy {
        names.map { Files.write(folder.newFile().toPath(), it.toByteArray()) }
    }
    private val files by lazy {
        names.mapIndexed { i, name ->
            val bytes = name.toByteArray()
            val sha1 = MessageDigest.getInstance("SHA-1").digest(bytes).toLowerHex()
            val sha256 = MessageDigest.getInstance("SHA-256").digest(bytes).toLowerHex()
            AppFile(name = "$name.apk", url = "https://play.googleapis.com/full/$i", size = 100,
                type = if (i == 0) AppFile.Type.BASE else AppFile.Type.SPLIT, sha256 = "a".repeat(64),
                compression = AppFileCompression(CompressionFormat.GZIP.value, 70, "https://cdn.gvt1.com/gzip/$i"),
                patch = AppFilePatch(baseVersionCode = 514, baseSha1 = sha1,
                    baseSha256 = if (i == 2) sha256 else "", url = "https://cdn.gvt1.com/diff/$i",
                    format = if (i == 1) 2 else 3, maxSize = 10))
        }
    }

    private fun plan(parts: List<AppFile>) = AuroraGameSource.plan(target, listOf(paths[0], paths[2], paths[1]),
        PlayDeliveryResult(517, "1.122.1", parts))

    @Test fun identifiesEachBaseByContentAndKeepsPlayOutOfAutomaticMirrorSelection() {
        val result = plan(files.reversed())
        val offer = requireNotNull(result.updateFor(target, null))
        assertEquals(paths, offer.play!!.files.map { it.patch!!.path })
        assertEquals(30L, offer.downloadBytes)
        assertTrue(offer.incremental)
        assertFalse(offer.toString().contains("gvt1.com"))
        assertNull(result.updateFor(target, plan(files).latest))
        assertNull(result.updateFor(target.copy(independent = false), null))
        assertNull(result.updateFor(GameDownloadTarget(true, 511, 511), null))
        val full = GameOffer(516, "1.122.0", 300, true)
        assertEquals(listOf(full), IndependentChannel.choose(514, GameChannelCheck(full, full), result).offers)
    }

    @Test fun quotesOnlyApplicablePatchesAndTheCheapestSupportedWholeFilesBeforeDownload() {
        val wrongBase = files[2].copy(patch = files[2].patch!!.copy(baseSha256 = "0".repeat(64)))
        val noDataPatch = files[1].copy(compression = null, patch = files[1].patch!!.copy(baseVersionCode = 511))
        val mixed = plan(listOf(files[0], noDataPatch, wrongBase)).latest
        assertEquals(180L, mixed.downloadBytes)
        assertTrue(mixed.incremental)
        assertEquals(listOf(false, false, true), mixed.play!!.files.map { it.gzip })
        assertEquals(listOf(paths.first(), null, null), mixed.play.files.map { it.patch?.path })
        val full = plan(files.map { it.copy(patch = it.patch!!.copy(maxSize = 80)) }).latest
        assertEquals(210L, full.downloadBytes)
        assertFalse(full.incremental)
    }

    @Test fun rejectsMixedVersionsUnexpectedSplitsAndUnusableDeliveryFiles() {
        val base = files.first()
        for (invalid in listOf(base.copy(versionCode = 518), base.copy(name = files[1].name),
            base.copy(type = AppFile.Type.SPLIT), base.copy(size = 0), base.copy(sha256 = ""),
            base.copy(url = "https://androidpot.net/x", patch = null, compression = null))) {
            assertThrows(IllegalArgumentException::class.java) { plan(listOf(invalid) + files.drop(1)) }
        }
        assertThrows(IllegalArgumentException::class.java) { plan(files.dropLast(1)) }
        assertThrows(IllegalArgumentException::class.java) { plan(files + base) }
    }

    @Test fun limitsPlayDownloadsToHttpsOnDeliveryHosts() {
        assertTrue(AuroraGameSource.allowed(URL("https://play.googleapis.com/file")))
        assertTrue(AuroraGameSource.allowed(URL("https://r1.example.gvt1.com:443/file")))
        for (url in listOf("http://play.googleapis.com", "https://user@play.googleapis.com",
            "https://play.googleapis.com:8080", "https://cdn.gvt1.com/#fragment",
            "https://cdn.gvt1.com.example.org", "https://othergvt1.com", "https://androidpot.net")) {
            assertFalse(url, AuroraGameSource.allowed(URL(url)))
        }
    }

    @Test fun cancellationOrChangedLastBaseStopsBeforeAnyTransferAndPreservesTheActiveFiles() {
        val offer = plan(files).latest
        val stage = folder.newFolder()
        fun prepare(cancel: Boolean) = AuroraGameSource.download(offer, stage.toPath(), { cancel },
            { _, _ -> fail("Unexpected transfer") }, {})
        assertThrows(CancellationException::class.java) { prepare(true) }
        assertEquals(names, paths.map { it.toFile().readText() })
        Files.write(paths[2], "new-generation".toByteArray())
        assertThrows(IllegalArgumentException::class.java) { prepare(false) }
        assertEquals(names.take(2) + "new-generation", paths.map { it.toFile().readText() })
        assertTrue(stage.list()!!.isEmpty())
    }
}
