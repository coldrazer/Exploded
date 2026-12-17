package com.lennie.exploded.domain

import kotlin.math.floor

/** Playback anchors are immutable. Elapsed time, never frame count, advances the dial. */
data class TimeDial(
    val scene: String,
    val position: Float,
    val anchor: Long,
    val speed: Float = 0f,
    val a: Float? = null,
    val b: Float? = null,
) {
    fun cycle(now: Long, seconds: Float): Float {
        val t = position + (now - anchor).coerceAtLeast(0L) / 1e9 * speed / seconds.coerceAtLeast(.001f)
        return (t - floor(t)).toFloat().coerceAtMost(.99999994f)
    }
    fun seek(t: Float) = copy(position = t - floor(t), speed = 0f)
    fun step(delta: Int) = seek(position + delta / 240f)
    fun play(rate: Float, now: Long, seconds: Float) = copy(
        position = cycle(now, seconds),
        anchor = now,
        speed = rate.coerceIn(-1f, 1f),
    )
    fun capture(first: Boolean, t: Float) = if (first)copy(a = t) else copy(b = t)
}
