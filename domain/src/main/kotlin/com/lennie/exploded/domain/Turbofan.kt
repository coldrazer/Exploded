package com.lennie.exploded.domain

/** The generated explode vectors describe a flat tray. Turn it toward the viewer at the home angle. */
object Turbofan {
    const val YAW = .68f
    const val PITCH = .12f
    private val inverse = (Quat4.axisAngle(across, PITCH) * Quat4.axisAngle(up, YAW)).conjugate()

    fun arrange(spec: SceneSpec, poses: List<PartPose>): List<PartPose> {
        val center = PoseEngine.fit(spec, 1f).center
        return poses.mapIndexed { i, pose ->
            val part = spec.parts[i]
            val tray = Vec3.of(part.position) + Vec3.of(part.explodeAxis).normalized() * part.explodeDistance
            val target = center + inverse.rotate(v(tray.x * .924f, tray.y + .01f, -.13f))
            pose.copy(position = pose.position + (target - tray) * pose.explodeFraction)
        }
    }

    fun present(poses: List<PartPose>, spread: Float) = poses.map { pose ->
        val yaw = when (pose.partId) {
            "shaft", "hp_shaft", "nacelle", "lower_cowl", "lines" -> -.60f
            "exhaust_cone" -> -1.26f
            "nozzle", "hp_compressor", "combustor" -> -.23f
            else -> .42f
        }
        pose.copy(rotation = Quat4.axisAngle(up, yaw * spread) * pose.rotation)
    }

    fun scale(id: String, spread: Float): Float {
        val factor = when (id) {
            "intake", "fan", "fan_frame", "outlet_guide" -> .44f
            "spinner", "gearbox" -> 1.45f
            "nacelle", "lower_cowl" -> .30f
            "shaft" -> .35f
            "hp_shaft", "lines" -> .62f
            "bearing" -> 1.75f
            "exhaust_cone" -> .87f
            "rear_rotor", "hp_stator", "hp_compressor", "diffuser" -> .90f
            else -> .76f
        }
        return 1f + (factor - 1f) * spread
    }
}
