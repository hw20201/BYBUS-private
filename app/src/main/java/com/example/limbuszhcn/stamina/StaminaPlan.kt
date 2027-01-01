package com.example.limbuszhcn.stamina

private const val POINT_MILLIS = 360_000L

/** The last counters are retained after a cancellation so a replay cannot re-arm it. */
internal data class StaminaPlan(
    val enabled: Boolean = false,
    val current: Int? = null,
    val maximum: Int? = null,
    val observedAtMillis: Long = 0,
    val dueAtMillis: Long? = null,
    val manual: Boolean = false
) {
    init {
        require((current == null) == (maximum == null))
        if (current != null) {
            require(enabled && current in 0..999 && maximum!! in 1..999)
            require(observedAtMillis >= 0)
        }
        if (dueAtMillis != null) {
            require(current != null && current < maximum!! && dueAtMillis > 0)
        }
        require(!manual || dueAtMillis != null)
    }

    fun calibrate(value: Int, max: Int, nextSeconds: Int?, now: Long): StaminaPlan? {
        if (!enabled || max !in 1..999 || value !in 0 until max) return null
        val first = nextSeconds ?: 360
        if (first !in 1..360) return null
        val due = now + (max - value - 1) * POINT_MILLIS + first * 1000L
        return StaminaPlan(true, value, max, now, due, manual = true)
    }

    fun observe(value: Int, max: Int, now: Long): StaminaPlan {
        if (!enabled || max !in 1..999 || value !in 0..999) return this
        if (maximum == max && current == value) return this
        if (value >= max) return StaminaPlan(true, value, max, now)

        val estimate = now + (max - value) * POINT_MILLIS
        // The first natural point may be only seconds away. Subsequent points
        // need six minutes each, including across a suspended game or restart.
        if (current != null && maximum == max && value > current &&
            value - current <= 1 + (now - observedAtMillis).coerceAtLeast(0) / POINT_MILLIS) {
            val due = if (manual || dueAtMillis == null) dueAtMillis else minOf(estimate, dueAtMillis)
            return copy(current = value, observedAtMillis = now, dueAtMillis = due)
        }
        return StaminaPlan(true, value, max, now, estimate)
    }

    fun cancel() = copy(dueAtMillis = null, manual = false)

    fun canDeliver(due: Long, now: Long) = enabled && dueAtMillis == due && now >= due
}
