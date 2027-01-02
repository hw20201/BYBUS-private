package com.example.limbuszhcn.update

import com.aurora.gplayapi.api.DeliveryApi
import com.aurora.gplayapi.model.App
import com.aurora.gplayapi.model.AppAssetPack
import com.aurora.gplayapi.model.AppFile
import com.aurora.gplayapi.model.AppFilePatch
import com.aurora.gplayapi.model.Delivery
import com.aurora.gplayapi.model.DeliveryEncryption
import com.aurora.gplayapi.model.InstalledApp
import com.aurora.gplayapi.model.PatchFormat
import com.aurora.gplayapi.model.Restriction
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class PlayDeliveryTest {
    private val installed = InstalledApp(PlayListing.PACKAGE, 514L, 3, 987654L)
    private val details = App(PlayListing.PACKAGE, versionCode = 517L, versionName = "1.122.1",
        restrictionCode = 1, isFree = true, offerType = 1, fileList = listOf(AppFile(size = 1)))
    private val response = Delivery(versionCode = 517L, files = listOf(
        AppFile(name = "base.apk", url = "https://play.googleapis.com/?secret=example", size = 34_609_016,
            patch = AppFilePatch(format = 3, maxSize = 20_120_579)),
        AppFile(name = "UnityDataAssetPack.apk", type = AppFile.Type.SPLIT, size = 1_456_216_432,
            patch = AppFilePatch(format = 2, maxSize = 10_236_852)),
        AppFile(name = "config.arm64_v8a.apk", type = AppFile.Type.SPLIT, size = 70_698_992,
            patch = AppFilePatch(format = 3, maxSize = 54_301_121))
    ))

    private var calls = 0
    private fun query(base: InstalledApp = installed, app: App = details, delivered: Delivery = response) =
        runBlocking {
            PlayDelivery.select(base, app, object : DeliveryApi {
                override suspend fun resolveDelivery(packageName: String, versionCode: Long, offerType: Int,
                    certificateHash: String?, splitModule: String?, installedVersionCode: Long?,
                    patchFormats: List<PatchFormat>, installedDerivedApkId: Int?, installedFrostingId: Long?): Delivery {
                    calls++
                    assertEquals(PlayListing.PACKAGE, packageName)
                    assertEquals(app.versionCode, versionCode)
                    assertEquals(1, offerType)
                    assertEquals(base.versionCode, installedVersionCode)
                    assertEquals(base.derivedApkId, installedDerivedApkId)
                    assertEquals(base.frostingId, installedFrostingId)
                    assertEquals(listOf(2, 3), patchFormats.map { it.value })
                    return delivered
                }
            })
        }

    @Test fun requestsGdiffForUnityAndBsdiffForCodeAndUsesOnlyResolvedFiles() {
        val result = query()
        assertEquals(1, calls)
        assertEquals(517L, result.code)
        assertEquals("1.122.1", result.version)
        assertEquals(response.files, result.files)
        assertEquals(84_658_552L, result.files.sumOf { requireNotNull(it.patch).maxSize })
        assertFalse(result.toString().contains("secret"))
    }

    @Test fun derivesEveryPatchIdentifierFromThePrivateCopyWithoutGuessingMissingValues() {
        query(base = installed.copy(versionCode = 511, derivedApkId = 7, frostingId = 888L))
        query(base = installed.copy(derivedApkId = null, frostingId = null))
        assertEquals(2, calls)
    }

    @Test fun nothingToDeliverForSameOrOlderBuild() {
        assertTrue(query(base = installed.copy(versionCode = 517)).files.isEmpty())
        assertTrue(query(base = installed.copy(versionCode = 520)).files.isEmpty())
        assertEquals(0, calls)
    }

    @Test fun rejectsUnrelatedRestrictedOrIncompleteListingsBeforeDelivery() {
        for (bad in listOf(details.copy(packageName = "other.package"), details.copy(isFree = false),
            details.copy(offerType = 0), details.copy(restriction = Restriction.UNAVAILABLE_COUNTRY),
            details.copy(restrictionCode = 0), details.copy(versionCode = 0L),
            details.copy(versionCode = Long.MAX_VALUE), details.copy(versionName = "invalid"),
            details.copy(assetPacks = listOf(AppAssetPack(name = "required"))))) {
            assertThrows(IllegalArgumentException::class.java) { query(app = bad) }
        }
        for (bad in listOf(installed.copy(versionCode = 0), installed.copy(versionCode = Long.MAX_VALUE),
            installed.copy(packageName = "other.package"))) {
            assertThrows(IllegalArgumentException::class.java) { query(base = bad) }
        }
        assertEquals(0, calls)
    }

    @Test fun rejectsInconsistentAndUnsupportedDeliveryResponses() {
        for (bad in listOf(response.copy(versionCode = 514), response.copy(versionCode = 0),
            response.copy(versionCode = 520), response.copy(files = emptyList()),
            response.copy(forwardLocked = true), response.copy(encryption = DeliveryEncryption()))) {
            assertThrows(IllegalArgumentException::class.java) { query(delivered = bad) }
        }
    }
}
