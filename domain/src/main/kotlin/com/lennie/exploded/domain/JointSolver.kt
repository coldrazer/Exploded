package com.lennie.exploded.domain

import kotlin.math.abs
import kotlin.math.min

/** Kinematic teaching joints. All clearances are measured in rig space. */
object JointSolver {
    data class Result(val position: Vec3, val rotation: Quat4, val cue: String? = null)

    fun guide(part: Part, seat: PartPose, start: PartPose, target: Vec3, rotation: Quat4, scale: Float): Result {
        val delta = target - seat.position
        val axis = Vec3.of(part.explodeAxis).normalized()
        val travel = delta dot axis
        val free = Result(target, rotation)
        if ((start.position - seat.position).length() * scale > .035f || axis == Vec3.ZERO) return free
        val distance = delta.length() * scale
        if (part.id == "cover" && distance < .16f) {
            val pivot = Vec3(-(part.params.size?.firstOrNull() ?: .3f) * .5f, 0f, 0f)
            val turn = Quat4.axisAngle(Vec3(0f, 1f, 0f), -distance * 9f)
            return Result(
                seat.position + pivot - turn.rotate(pivot),
                turn * seat.rotation,
                "Swing cover · pull farther to lift off",
            )
        }
        if (part.name.contains("thread", true) || part.name.contains("screw", true)) {
            if (distance < .13f) {
                val angle = distance * 95f
                return Result(
                    seat.position + axis * (angle * .003f),
                    Quat4.axisAngle(axis, angle) * seat.rotation,
                    "Unscrewing",
                )
            }
        }
        if (part.id == "memory" && distance < .054f) {
            return Result(
                seat.position,
                seat.rotation,
                "Pull farther to release clips",
            )
        }
        if (distance > .09f || part.explodeDistance <= 0f) return free
        val amount = if (abs(axis.z) > .8f) delta.length() else travel.coerceAtLeast(0f)
        return Result(seat.position + axis * amount, seat.rotation, "Sliding on assembly axis")
    }

    /** Sweep conservative contact cores. Already overlapping mating surfaces may separate. */
    fun limit(start: Vec3, end: Vec3, center: Vec3, clearance: Float): Float {
        val ray = end - start
        val offset = start - center
        val a = ray dot ray
        val b = offset dot ray
        val c = (offset dot offset) - clearance * clearance
        if (c < 0f || a < 1e-10f || b >= 0f) return 1f
        val discriminant = b * b - a * c
        if (discriminant <= 0f) return 1f
        return min(1f, ((-b - kotlin.math.sqrt(discriminant)) / a - .001f).coerceAtLeast(0f))
    }
}
