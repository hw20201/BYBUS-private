package com.example.limbuszhcn.stamina

/** Called serially off the game thread. Only acknowledge a reading after the host accepts it. */
internal class StaminaSampling(
    private val enabled: () -> Boolean,
    private val read: (Boolean) -> Long,
    private val report: (Int, Int) -> Boolean
) {
    private var active = false
    private var acknowledged = 0L

    fun poll() {
        if (!runCatching { enabled() }.getOrDefault(false)) {
            stop()
            return
        }
        active = true
        val packed = runCatching { read(true) }.getOrDefault(0L)
        if (packed == 0L || packed == acknowledged) return
        val current = (packed ushr 32).toInt()
        val maximum = packed.toInt()
        if (current !in 0..999 || maximum !in 1..999) return
        if (runCatching { report(current, maximum) }.getOrDefault(false)) acknowledged = packed
    }

    fun pause() {
        // Flush the final render sample before withdrawing the native request.
        if (active) poll()
        stop()
    }

    private fun stop() {
        if (active) runCatching { read(false) }
        active = false
        acknowledged = 0L
    }
}
