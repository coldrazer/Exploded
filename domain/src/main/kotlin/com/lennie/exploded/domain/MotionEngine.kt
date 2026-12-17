package com.lennie.exploded.domain

import kotlin.math.PI
import kotlin.math.sin

/**
 * Living mechanism (add-on 1): turns a model's [Motion] drivers into extra rotation and translation
 * on top of the explode/step pose. One input "cycle" is one turn of the driving part; ratios make
 * meshing gears, pistons and planets move consistently with each other.
 */
object MotionEngine {

    /** Input cycles per second at speed 1.0; slow enough to follow gear teeth. */
    const val CYCLES_PER_SECOND = 0.35f

    fun cyclesAt(elapsedSeconds: Float, speed: Float = 1f): Float =
        if (elapsedSeconds.isFinite() && speed.isFinite()) elapsedSeconds * CYCLES_PER_SECOND * speed else 0f

    /**
     * Applies every driver to [poses] at [cycles]. Orbits turn about their pivot in the assembled
     * frame and then carry the part's explode offset, so a planet still orbits when pulled apart.
     */
    fun apply(
        spec: SceneSpec,
        poses: List<PartPose>,
        cycles: Float,
        stopped: Set<String> = emptySet(),
    ): List<PartPose> {
        val motion = spec.motion ?: return poses
        if (!cycles.isFinite()) return poses
        val partsById = spec.parts.associateBy { it.id }
        val driversByPart = motion.drivers.groupBy { it.partId }
        return poses.map { pose ->
            if (pose.partId in stopped) return@map pose
            val drivers = driversByPart[pose.partId] ?: return@map pose
            val part = partsById[pose.partId] ?: return@map pose
            val assembled = Vec3.of(part.position)
            val offset = pose.position - assembled
            var position = assembled
            var rotation = pose.rotation
            var slide = Vec3.ZERO
            drivers.forEach { d ->
                val axis = Vec3.of(d.axis).normalized()
                if (axis == Vec3.ZERO) return@forEach
                val turns = d.ratio * cycles + d.phaseDeg / 360f
                when (d.kind) {
                    DriverKind.SPIN -> {
                        rotation = Quat4.axisAngle(axis, (2.0 * PI).toFloat() * turns) * rotation
                    }
                    DriverKind.ORBIT -> {
                        val pivot = d.pivot?.let { Vec3.of(it) } ?: return@forEach
                        val q = Quat4.axisAngle(axis, (2.0 * PI).toFloat() * turns)
                        position = pivot + q.rotate(position - pivot)
                        rotation = q * rotation
                    }
                    DriverKind.SWING -> {
                        val amp = Math.toRadians((d.amplitudeDeg ?: 0f).toDouble()).toFloat()
                        val q = Quat4.axisAngle(axis, amp * sin((2.0 * PI).toFloat() * turns))
                        val pivot = d.pivot?.let { Vec3.of(it) } ?: position
                        position = pivot + q.rotate(position - pivot)
                        rotation = q * rotation
                    }
                    DriverKind.SLIDE -> {
                        val amp = d.amplitude ?: 0f
                        slide += axis * (amp * sin((2.0 * PI).toFloat() * turns))
                    }
                }
            }
            pose.copy(position = position + offset + slide, rotation = rotation)
        }
    }

    fun drivenPartIds(spec: SceneSpec): Set<String> = spec.motion?.drivers?.map { it.partId }?.toSet().orEmpty()
}
