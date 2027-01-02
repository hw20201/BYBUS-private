package com.example.limbuszhcn.update

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.aurora.gplayapi.PlayClient
import com.aurora.gplayapi.api.DeliveryApi
import com.aurora.gplayapi.apk.ApkFrosting
import com.aurora.gplayapi.device.DeviceRegistry
import com.aurora.gplayapi.engine.OkHttpEngine
import com.aurora.gplayapi.model.App
import com.aurora.gplayapi.model.AppFile
import com.aurora.gplayapi.model.InstalledApp
import com.aurora.gplayapi.model.ItemFields
import com.aurora.gplayapi.model.PatchFormat
import com.aurora.gplayapi.model.Restriction
import com.aurora.gplayapi.session.DefaultPlaySessions
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import java.io.IOException
import java.nio.file.Path
import java.util.Locale
import java.util.concurrent.CancellationException
import java.util.concurrent.TimeUnit

/** Resolved URLs are short-lived capabilities. Keep this result in memory only. */
internal class PlayDeliveryResult(val code: Long, val version: String, val files: List<AppFile>) {
    override fun toString() = "PlayDeliveryResult(code=$code, files=${files.size})"
}

/** One manual check. The only installed package described to Play is the selected private copy. */
internal object PlayDelivery {
    private const val DERIVED_ID = "com.android.vending.derived.apk.id"
    // The default (BSDIFF only) silently turns the Unity pack into a whole-file delivery.
    private val formats = listOf(PatchFormat.GZIPPED_GDIFF, PatchFormat.GZIPPED_BSDIFF)

    @Suppress("DEPRECATION")
    fun resolve(context: Context, installedCode: Long, base: Path): PlayDeliveryResult {
        val archive = requireNotNull(context.packageManager.getPackageArchiveInfo(
            base.toString(), PackageManager.GET_META_DATA))
        val code = if (Build.VERSION.SDK_INT >= 28) archive.longVersionCode else archive.versionCode.toLong()
        require(archive.packageName == PlayListing.PACKAGE && code == installedCode && code in 1L..Int.MAX_VALUE)
        val derived = archive.applicationInfo?.metaData?.getInt(DERIVED_ID, 0)?.takeIf { it > 0 }
        return lookup(InstalledApp(PlayListing.PACKAGE, code, derived, ApkFrosting.frostingId(base.toFile())))
    }

    private fun lookup(installed: InstalledApp): PlayDeliveryResult {
        val http = OkHttpClient.Builder()
            .followRedirects(false)
            .callTimeout(25, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val request = chain.request()
                val url = request.url
                require(url.isHttps && url.host == "play.googleapis.com" && url.port == 443)
                val response = chain.proceed(request)
                try {
                    // OkHttpEngine materializes the entire decoded protobuf in memory.
                    if (response.body.source().request(PlayListing.MAX_BYTES + 1L)) throw IOException()
                    response
                } catch (error: Exception) {
                    response.close()
                    throw error
                }
            }.build()
        try {
            val engine = OkHttpEngine(http)
            val sessions = DefaultPlaySessions(engine, device = DeviceRegistry.default,
                locale = Locale.getDefault(), authenticated = null)
            val client = PlayClient(engine, sessions)
            return runBlocking {
                withTimeout(60_000) {
                    val app = client.apps.details(PlayListing.PACKAGE, ItemFields.UPDATE, installed)
                    select(installed, app, client.delivery)
                }
            }
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            throw CancellationException()
        } catch (_: Exception) {
            // Never propagate a signed URL, response body or session token via a nested cause.
            throw IOException("Google Play · Aurora 检查失败，请稍后重试。")
        } finally {
            http.dispatcher.executorService.shutdown()
            http.connectionPool.evictAll()
        }
    }

    internal suspend fun select(installed: InstalledApp, app: App, api: DeliveryApi): PlayDeliveryResult {
        require(installed.versionCode in 1L..Int.MAX_VALUE && installed.packageName == PlayListing.PACKAGE)
        require(app.packageName == PlayListing.PACKAGE)
        require(app.isFree && app.offerType == 1 && app.restriction == Restriction.AVAILABLE &&
            app.restrictionCode == Restriction.AVAILABLE.value)
        require(app.versionCode in 1L..Int.MAX_VALUE && GameVersion.valid(app.versionName))
        if (app.versionCode <= installed.versionCode) return PlayDeliveryResult(app.versionCode, app.versionName, emptyList())
        require(app.assetPacks.isEmpty())
        val delivery = api.resolveDelivery(PlayListing.PACKAGE, app.versionCode, app.offerType,
            installedVersionCode = installed.versionCode, patchFormats = formats,
            installedDerivedApkId = installed.derivedApkId, installedFrostingId = installed.frostingId)
        require(delivery.versionCode == app.versionCode && !delivery.forwardLocked && delivery.encryption == null)
        require(delivery.files.isNotEmpty())
        return PlayDeliveryResult(app.versionCode, app.versionName, delivery.files)
    }
}
