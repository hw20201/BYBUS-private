package com.example.limbuszhcn.update

import java.nio.file.Path
import java.util.concurrent.CancellationException

internal val GameDownloadTarget.canCheckAurora: Boolean
    get() = independent && installed != null && installed > 0 && installed == imported

/** A manual query is tied to one installed generation, even if its replacement has the same version. */
internal class AuroraGameCheck(
    private val target: GameDownloadTarget,
    paths: List<Path>,
    private val result: GameChannelCheck
) {
    private val paths = paths.toList()
    val latestCode: Long get() = result.latest.code

    init {
        require(target.canCheckAurora && paths.isNotEmpty())
        require(result.latest.mirror == GameMirror.AuroraPlay && result.offers.all { it.mirror == GameMirror.AuroraPlay })
    }

    fun updateFor(current: GameDownloadTarget): GameOffer? =
        if (current == target) result.updateFor(current, null) else null

    fun sameFiles(current: List<Path>?): Boolean = current == paths

    fun requireSameFiles(current: List<Path>) {
        check(sameFiles(current)) { "独立副本已变化，请重新检查 Google Play" }
    }
}

/** Rebuild a safe exception without attaching URLs or session details from the cause chain. */
internal fun auroraDownloadError(error: Exception, cancelled: Boolean): Exception {
    if (cancelled || error is CancellationException) return CancellationException("下载已取消，原有游戏未改动")
    val noSpace = generateSequence<Throwable>(error) { it.cause }.take(8).any {
        val message = it.message.orEmpty()
        "空间不足" in message || "ENOSPC" in message || "No space left on device" in message
    }
    return IllegalStateException(if (noSpace) "剩余空间不足以下载并校验游戏，请腾出空间后重试。"
        else "Google Play 下载或校验失败。请重新检查，原副本未改动。")
}

/** One click authorizes at most one verified import. Cancellation and handoff cannot both win. */
internal class IndependentUpdateAuthorization(private val target: GameDownloadTarget, private val offer: GameOffer) {
    private enum class Phase { Downloading, Cancelled, Finished }
    @Volatile private var phase = Phase.Downloading

    fun cancelled() = phase == Phase.Cancelled

    @Synchronized fun cancel(): Boolean {
        if (phase != Phase.Downloading) return false
        phase = Phase.Cancelled
        return true
    }

    /** Called after verification, under the same operation lock as the import. False requires review. */
    @Synchronized fun finish(verifiedTarget: GameDownloadTarget?, verifiedCode: Long, independent: Boolean,
        idle: Boolean?): Boolean {
        if (cancelled()) throw CancellationException("下载已取消，原有游戏未改动")
        check(phase == Phase.Downloading) { "本次下载已结束" }
        phase = Phase.Finished
        check(independent && target == verifiedTarget && target.accepts(offer) && offer.code == verifiedCode) {
            "游戏版本或来源已变化，请重新检查"
        }
        return offer.mirror == GameMirror.AuroraPlay && target.canCheckAurora && idle == true
    }
}
