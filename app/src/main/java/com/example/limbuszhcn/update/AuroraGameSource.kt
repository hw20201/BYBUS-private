package com.example.limbuszhcn.update

import android.content.Context
import com.aurora.gplayapi.model.AppFile
import com.aurora.gplayapi.model.CompressionFormat
import com.aurora.gplayapi.model.PatchFormat
import java.net.URL
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.security.MessageDigest
import java.util.concurrent.CancellationException
import java.util.zip.GZIPInputStream

// Identity equality is intentional. An old click must never select a refreshed set of URLs.
internal class PlayPlan(val from: Long, val files: List<PlayPart>)
internal class PlayPart(val split: String, val address: String, val size: Long, val sha256: String,
    val downloadBytes: Long, val patch: PlayPatchBase? = null, val gzip: Boolean = false)
internal class PlayPatchBase(val path: Path, val digest: String, val format: Int)

/** Only a manual check of the active, sealed independent snapshot can produce a Play plan. */
internal object AuroraGameSource {
    private val splits = listOf("base", "UnityDataAssetPack", "config.arm64_v8a")
    private val formats = setOf(PatchFormat.GZIPPED_GDIFF.value, PatchFormat.GZIPPED_BSDIFF.value)
    private val sha256 = Regex("[a-f0-9]{64}")
    private val sha1 = Regex("[a-f0-9]{40}")

    fun allowed(url: URL): Boolean {
        if (url.protocol != "https" || url.port !in setOf(-1, 443) || url.ref != null || url.userInfo != null) return false
        val host = runCatching { url.toURI().host?.lowercase() }.getOrNull() ?: return false
        return host == "play.googleapis.com" || host.endsWith(".gvt1.com")
    }

    fun check(context: Context, target: GameDownloadTarget, paths: List<Path>): GameChannelCheck {
        require(target.canCheckAurora && paths.size in 1..GameApkSet.MAX_APKS)
        return plan(target, paths, PlayDelivery.resolve(context, target.current, paths.first()))
    }

    fun plan(target: GameDownloadTarget, paths: List<Path>, delivery: PlayDeliveryResult): GameChannelCheck {
        require(target.canCheckAurora && paths.size in 1..GameApkSet.MAX_APKS && paths.distinct().size == paths.size)
        require(delivery.code in 1L..Int.MAX_VALUE && GameVersion.valid(delivery.version))
        if (delivery.code <= target.current) {
            return GameChannelCheck(GameOffer(delivery.code, delivery.version, 0, true, GameMirror.AuroraPlay), null)
        }
        require(delivery.files.size == splits.size &&
            delivery.files.map { it.name }.toSet() == splits.map { "$it.apk" }.toSet())
        // Resolved files normally have no version (0). Reject explicit disagreements
        // before downloading, even though the APK manifests are checked again later.
        require(delivery.files.all { it.versionCode == 0L || it.versionCode == delivery.code })
        // Snapshot filenames are private generation IDs, not the Play split names.
        // Match the actual bytes. SHA-1 is only a base selector when Play omits SHA-256.
        val hashes = mutableMapOf<Pair<Path, Int>, String>()
        val candidates = paths.toMutableList()
        val parts = splits.map { split ->
            val file = delivery.files.single { it.name == "$split.apk" }
            require(file.type == (if (split == "base") AppFile.Type.BASE else AppFile.Type.SPLIT))
            require(file.size in 1..GamePackageFiles.MAX_BYTES && sha256.matches(file.sha256))
            val compressed = listOfNotNull(file.compression, file.alternateCompression)
                .filter { it.format == CompressionFormat.GZIP.value && it.size in 1 until file.size &&
                    it.chunks.isEmpty() && validAddress(it.url) }.minByOrNull { it.size }
            val fullSize = compressed?.size ?: file.size
            val patch = file.patch?.takeIf {
                it.format in formats && it.baseVersionCode == target.current &&
                    it.maxSize in 1 until fullSize && validAddress(it.url) &&
                    (if (it.baseSha256.isNotEmpty()) sha256.matches(it.baseSha256) else sha1.matches(it.baseSha1))
            }
            val base = patch?.let {
                val digest = it.baseSha256.ifEmpty { it.baseSha1 }
                candidates.firstOrNull { path ->
                    (path == paths.first()) == (split == "base") &&
                        hashes.getOrPut(path to digest.length) { hash(path, digest.length) { false } } == digest
                }?.also { path -> candidates.remove(path) }?.let { path -> PlayPatchBase(path, digest, it.format) }
            }
            if (patch != null && base != null) {
                PlayPart(split, patch.url, file.size, file.sha256, patch.maxSize, base)
            } else {
                val address = compressed?.url ?: file.url
                require(validAddress(address))
                PlayPart(split, address, file.size, file.sha256, fullSize, gzip = compressed != null)
            }
        }
        val size = parts.sumOf { it.size }
        require(size in 1..GamePackageFiles.MAX_BYTES)
        val offer = GameOffer(delivery.code, delivery.version, size, true, GameMirror.AuroraPlay,
            play = PlayPlan(target.current, parts))
        return GameChannelCheck(offer, offer)
    }

    private fun validAddress(address: String) = runCatching { allowed(URL(address)) }.getOrDefault(false)

    private fun active(cancelled: () -> Boolean) {
        if (Thread.currentThread().isInterrupted || cancelled()) throw CancellationException("下载已取消")
    }

    private fun hash(path: Path, length: Int, cancelled: () -> Boolean): String {
        require(Files.size(path) in 1..GamePackageFiles.MAX_BYTES)
        val digest = MessageDigest.getInstance(if (length == 64) "SHA-256" else "SHA-1")
        Files.newInputStream(path).use { input ->
            val buffer = ByteArray(128 * 1024)
            while (true) {
                active(cancelled)
                val count = input.read(buffer)
                if (count == -1) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().toLowerHex()
    }

    /** The exact quoted plan is binding. Never retry a bad patch as a larger, unapproved transfer. */
    fun download(offer: GameOffer, staging: Path, cancelled: () -> Boolean,
        progress: (Int, Int) -> Unit, stage: (String) -> Unit): List<Path> {
        val plan = requireNotNull(offer.play)
        require(offer.mirror == GameMirror.AuroraPlay && plan.from in 1 until offer.code)
        require(plan.files.map { it.split } == splits && offer.size == plan.files.sumOf { it.size })
        IndependentChannel.requireSpace(staging, offer.size)
        stage("核对 Google Play 更新文件")
        for (part in plan.files) {
            active(cancelled)
            require(part.size in 1..GamePackageFiles.MAX_BYTES && part.downloadBytes in 1..part.size &&
                validAddress(part.address) && sha256.matches(part.sha256))
            part.patch?.let {
                require(!part.gzip && it.format in formats && hash(it.path, it.digest.length, cancelled) == it.digest)
            }
        }
        val total = ((offer.downloadBytes + 1048575) / 1048576).toInt()
        var transferred = 0L
        progress(0, total)
        return plan.files.mapIndexed { index, part ->
            val output = staging.resolve("part-$index.apk")
            val rebuild = part.patch != null || part.gzip
            val payload = if (rebuild) staging.resolve("play-$index.tmp") else output
            IndependentChannel.transfer(payload, part.downloadBytes, if (rebuild) null else part.sha256,
                cancelled, { part.address }, play = true) { bytes ->
                progress(((transferred + bytes) / 1048576).toInt(), total)
            }
            transferred += part.downloadBytes
            if (transferred == offer.downloadBytes) progress(total, total)
            if (rebuild) {
                active(cancelled)
                stage("还原并校验分包 ${index + 1}/${plan.files.size}")
                val patch = part.patch
                if (patch != null) PlayPatch.apply(patch.path, payload, output, part.size, patch.format, cancelled)
                else inflate(payload, output, part.size, cancelled)
                Files.delete(payload)
                check(hash(output, 64, cancelled) == part.sha256)
            }
            check(Files.size(output) == part.size)
            output
        }
    }

    private fun inflate(payload: Path, output: Path, size: Long, cancelled: () -> Boolean) {
        Files.newInputStream(payload).use { raw ->
            GZIPInputStream(raw, 65536).use { input ->
                Files.newOutputStream(output, StandardOpenOption.CREATE_NEW).use { out ->
                    val buffer = ByteArray(128 * 1024)
                    var left = size
                    while (true) {
                        active(cancelled)
                        val count = input.read(buffer)
                        if (count == -1) break
                        require(count <= left)
                        out.write(buffer, 0, count)
                        left -= count
                    }
                    require(left == 0L)
                }
            }
        }
    }
}
