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
    fun step(delta: Int): TimeDial {
        val index = Math.floorMod(frame(position) + delta, FRAMES)
        return seek(index.toFloat() / FRAMES)
    }

    companion object {
        const val FRAMES = 240

        // Keep the displayed index and integer stepping in agreement at rounded boundaries.
        fun frame(t: Float) = (t * FRAMES + .00002f).toInt().coerceIn(0, FRAMES - 1)

        // The jet's high spool turns 5 times per 2 low spool turns. The truck has a 0.16 ratio.
        fun turns(scene: String) = when (scene) {
            "jet_engine" -> 2f
            "golden_gate" -> 6.25f
            else -> 1f
        }

        fun duration(scene: String) = when (scene) {
            "song" -> 240f / Afterglow.BPM
            "paper" -> 48f
            else -> turns(scene) / MotionEngine.CYCLES_PER_SECOND
        }
    }
    fun play(rate: Float, now: Long, seconds: Float) = copy(
        position = cycle(now, seconds),
        anchor = now,
        speed = rate.coerceIn(-1f, 1f),
    )
    fun capture(first: Boolean, t: Float) = if (first)copy(a = t) else copy(b = t)
}
