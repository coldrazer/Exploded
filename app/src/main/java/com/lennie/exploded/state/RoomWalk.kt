package com.lennie.exploded.state

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sign
import kotlin.math.sin

/** Virtual eye position in metres relative to the inspection area. Head tracking remains additive. */
data class RoomWalk(
    val x: Float = 0f,
    val z: Float = 2.65f,
    val yaw: Float = 0f,
    val room: Backdrop = Backdrop.LAB,
    val started: Long? = null,
) {
    val touring get() = started != null
    val clear get() = when (room) {
        Backdrop.LIBRARY ->
            x * x + z * z in 3.1f..17.64f &&
                !(abs(abs(x) - 1.135f) < .65f && abs(abs(z) - 1.135f) < .65f)
        Backdrop.RECORDING ->
            abs(x) < 4.08f && z in -3.94f..4.2f &&
                (abs(x) > 2.14f || abs(z) > 1.08f) &&
                !(abs(x) > 2.2f && z < -3.29f) &&
                !(abs(x) < 3.2f && z > 2.88f)
        Backdrop.BAY ->
            abs(x) < 4.74f && abs(z) < 3.92f &&
                (abs(x) > 1.69f || abs(z) > .93f) &&
                !(abs(x) > 3.09f && z * x.sign > -.38f && z * x.sign < 3.65f) &&
                (x - 3.18f) * (x - 3.18f) + (z + 2.45f) * (z + 2.45f) > .36f
        Backdrop.ELECTRONICS ->
            x in -2.78f..3.3f && z in -3.69f..3.73f &&
                (abs(x) > 1.8f || abs(z) > 1.02f) &&
                !(abs(x) > 2.45f && z < -1.84f)
        Backdrop.HANGAR ->
            x * x + z * z in 1.44f..49f &&
                !(x in -4.24f..-2.3f && z in -2.12f..-.80f) &&
                !(x > 2.22f && z < -2.95f)
        Backdrop.LAB -> x * x + z * z in 1.44f..12.25f && !(abs(x) > 1.81f && z in -1.16f..0.22f)
        else -> false
    }

    fun step(forward: Float, sideways: Float): RoomWalk {
        val next = copy(
            x = x + sideways * cos(yaw) + forward * sin(yaw),
            z = z + sideways * sin(yaw) - forward * cos(yaw),
        )
        return if (next.clear) next else this
    }

    fun turn(direction: Int) = copy(yaw = yaw + direction * (PI / 8).toFloat())

    fun sample(now: Long): RoomWalk {
        val elapsed = now - (started ?: return this)
        val angle = ((elapsed % PERIOD).toDouble() / PERIOD * 2 * PI).toFloat()
        // Spend more of the studio lap facing the illuminated controls than the backs of the racks.
        val phase = if (room == Backdrop.RECORDING) angle - .34f * sin(angle) else angle
        val width = when (room) {
            Backdrop.HANGAR -> 2.5f - .35f * sin(phase * 2f)
            Backdrop.RECORDING -> 3.02f
            Backdrop.LIBRARY -> 2.88f
            Backdrop.BAY -> 2.58f
            Backdrop.ELECTRONICS -> 2.44f
            else -> 1.77f
        }
        val px = width * sin(phase)
        val pz = 2.65f * cos(phase)
        val glance = when (room) {
            Backdrop.HANGAR -> .32f * (-sin(phase)).coerceAtLeast(0f)
            Backdrop.LIBRARY -> .74f * (.5f - .5f * cos(phase))
            Backdrop.RECORDING -> -.69f * (.5f - .5f * cos(phase))
            else -> 0f
        }
        return RoomWalk(px, pz, -atan2(px, pz) + glance, room)
    }

    companion object {
        const val PERIOD = 18_000_000_000L
    }
}
