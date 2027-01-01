package com.lennie.exploded.domain

/** Part-local drawings in mm. +X is the intake end, +Z faces the glass. */
object Desktop {
    const val FOOT_Y = -.234f
    const val YAW = -.63f
    const val PITCH = .14f

    // Two rows in the default viewing plane, in metres. The whole layout turns with the rig.
    private val exhibit = run {
        val inverse = (Quat4.axisAngle(across, PITCH) * Quat4.axisAngle(up, YAW)).conjugate()
        mapOf(
            "tray" to v(-.384, .095, -.139),
            "board" to v(-.019, .16, -.1),
            "cpu" to v(.228, .19, -.113),
            "memory" to v(.317, .017, -.134),
            "ssd" to v(-.016, -.049, -.065),
            "fan" to v(.193, .012, -.088),
            "gpu" to v(.094, -.211, -.085),
            "psu" to v(-.37, -.262, -.148),
            "cover" to v(.449, .005, -.16),
        ).mapValues { inverse.rotate(it.value) }
    }

    fun arrange(spec: SceneSpec, poses: List<PartPose>): List<PartPose> = poses.mapIndexed { index, pose ->
        val target = exhibit[pose.partId] ?: return@mapIndexed pose
        val part = spec.parts[index]
        // Retain independent pulls on top of the slider position.
        val exploded = Vec3.of(part.position) + Vec3.of(part.explodeAxis).normalized() * part.explodeDistance
        pose.copy(position = pose.position + (target - exploded) * pose.explodeFraction)
    }

    fun present(poses: List<PartPose>, spread: Float): List<PartPose> {
        if (spread == 0f) return poses
        return poses.map { pose ->
            val yaw = when (pose.partId) {
                "fan" -> -.94f
                "cover" -> -1.075f
                "gpu" -> .34f
                else -> return@map pose
            }
            pose.copy(rotation = Quat4.axisAngle(up, yaw * spread) * pose.rotation)
        }
    }

    fun exhibitScale(spread: Float) = 2.08f + (1.6f - 2.08f) * spread

    // Use the moving case halves rather than the slider target so the camera follows reassembly.
    fun displayScale(spec: SceneSpec, poses: List<PartPose>): Float {
        val spread = poses.maxOfOrNull { pose ->
            if (pose.partId != "tray" && pose.partId != "cover") return@maxOfOrNull 0f
            val part = spec.parts.first { it.id == pose.partId }
            (pose.position - Vec3.of(part.position)).length() / part.explodeDistance
        } ?: return 1f
        val magnification = 2.08f
        return magnification / (1f + (magnification - 1f) * spread.coerceIn(0f, 1f))
    }

    fun layers(id: String): Map<ColorToken, PartMesh> = Piece().run {
        when (id) {
            "tray" -> chassis()
            "cover" -> panel()
            "board" -> motherboard()
            "cpu" -> cooler()
            "gpu" -> graphics()
            "memory" -> memory()
            "ssd" -> drive()
            "psu" -> supply()
        }
        layers.values.forEach { m -> m.vertices.replaceAll { it * .001f } }
        layers.filterValues { it.vertices.isNotEmpty() }
    }

    data class Fan(val position: Vec3, val radiusMm: Int, val basis: Quat4)

    fun fans(id: String): List<Fan> = when (id) {
        "tray" -> listOf(-.136f, .136f).map { Fan(v(.175, it, 0), 61, Quat4.fromEulerDegrees(0f, 90f, 0f)) } +
            Fan(v(-.17, .097, .025), 51, Quat4.fromEulerDegrees(0f, 90f, 0f))
        "gpu" -> listOf(-.102f, 0f, .102f).map { Fan(v(it, 0, .015), 46, Quat4.IDENTITY) }
        else -> emptyList()
    }

    /** One shared rotor per diameter, instanced around its own local Z axis. */
    fun rotor(radius: Int): PartMesh = Piece().run {
        val hub = radius / 3
        iron.blades(9, hub, radius, 0, .68f)
        iron.rim(hub, 0, -9, 9, 28)
        iron.rim(hub - 2, 0, 9, 10, 28)
        iron.vertices.replaceAll { it * .001f }
        iron
    }

    private val sides = listOf(-1, 1)

    private fun Piece.screw(x: Int, y: Int, z: Int) {
        steel.pipe(v(x, y, z), v(x, y, z + 2), 3, n = 10)
        black.pipe(v(x, y, z + 2), v(x, y, z + 2.5), 1.6, n = 6)
    }

    private fun Piece.panel() {
        glass.slab(0, 0, 0, 360, 420, 4)
        for (s in sides) {
            black.slab(184 * s, 0, 0, 12, 440, 6)
            black.slab(0, 214 * s, 0, 356, 12, 6)
            for (t in sides) screw(183 * s, 211 * t, 3)
        }
    }

    private fun Piece.chassis() {
        iron.slab(0, 0, -100, 380, 440, 10)
        // Exterior cable cover, louvres and rear I/O visible from behind the workbench.
        black.slab(0, 0, -106, 362, 421, 2)
        iron.slab(0, 0, -108, 357, 416, 2)
        for (side in sides) {
            for (k in 0..18) {
                black.slab(120 * side, 144 - k * 6, -110, 64, 3, 2)
            }
            for (y in sides) steel.pipe(v(169 * side, 196 * y, -109), v(169 * side, 196 * y, -112), 3, n = 10)
        }
        black.slab(0, -144, -110, 292, 74, 2)
        repeat(36) { iron.slab(it * 8 - 140, -144, -112, 4, 68, 2) }
        black.slab(-192, 59, -64, 4, 180, 48)
        repeat(5) {
            steel.slab(-195, 119 - it * 26, -64, 3, 16, 34)
            black.slab(-197, 119 - it * 26, -64, 2, 9, 27)
        }
        repeat(7) { black.slab(-191, -107 + it * 17, 23, 3, 11, 119) }
        black.slab(-191, -167, 0, 3, 69, 162)
        repeat(17) { iron.slab(-193, -167, it * 6 - 69, 2, 56, 3) }
        steel.slab(-193, -167, 53, 4, 36, 38)
        black.slab(-196, -167, 53, 3, 26, 29)
        black.slab(0, 0, -94, 360, 412, 3)
        iron.slab(-186, 0, 0, 8, 420, 200)
        black.pipe(v(-182, 97, 25), v(-158, 97, 25), 58, 52, 36)
        repeat(15) { black.slab(-190, 97, it * 7 - 24, 2, 93, 3) }
        for (s in sides) {
            iron.slab(0, s * 214, 0, 380, 12, 210)
            iron.slab(s * 184, 0, 99, 12, 416, 12)
            iron.slab(182, 0, s * 85, 16, 416, 28)
            for (t in sides) black.slab(s * 152, -227, t * 74, 42, 14, 36)
        }
        // Recessed roof radiator, end tanks and cooling fins.
        black.slab(0, 192, 0, 306, 31, 143)
        repeat(58) { iron.slab(it * 5 - 142, 193, 72, 2, 24, 3) }
        repeat(23) { black.slab(0, 220, it * 6 - 66, 290, 1, 4) }
        for (x in listOf(-72, 72)) {
            iron.pipe(v(x, 166, 0), v(x, 177, 0), 68, n = 36)
            hot.pipe(v(x, 164, 0), v(x, 166, 0), 65, 62, 36)
        }
        // Intake bezels and a see-through grille.
        for (y in listOf(-136, 0, 136)) {
            black.pipe(v(163, y, 0), v(186, y, 0), 68, 62, 40)
            hot.pipe(v(188, y, 0), v(190.5, y, 0), 65, 61, 48)
        }
        repeat(53) { black.slab(189, it * 8 - 208, 0, 2, 1.5, 144) }
        repeat(19) { black.slab(188, 0, it * 8 - 72, 2, 416, 1.5) }
        hot.pipe(v(171, 220, 64), v(171, 222, 64), 10, 8)
        black.pipe(v(171, 220, 64), v(171, 222, 64), 8)
        for (z in listOf(22, -8)) {
            steel.slab(171, 221, z, 9, 2, 19)
            black.slab(171, 222, z, 6, 2, 16)
        }
        repeat(7) { black.slab(-182, -100 + 18 * it, 18, 4, 13, 130) }
        for (y in listOf(-48, 76)) black.slab(138, y, -90, 30, 85, 8)
        for (x in listOf(-151, 101)) for (y in listOf(-95, 160)) {
            gold.pipe(v(x, y, -93), v(x, y, -84), 4, n = 6)
        }
    }

    private fun Piece.motherboard() {
        black.slab(0, 0, 0, 280, 290, 14)
        for (x in sides) for (y in sides) screw(126 * x, 128 * y, 7)
        repeat(18) { i ->
            val x = -115 + i * 12
            iron.slab(x, -77, 7.5, 1, 110, 1)
            iron.slab(x + 5, -17, 7.5, 1, 14, 1, -.785f)
            gold.slab(x, -130, 8, 3, 3, 2)
        }
        repeat(3) { i ->
            val y = -35 - i * 36
            black.slab(-21, y, 13, 178, 11, 11)
            iron.slab(-21, y, 19, 172, 3, 2)
            steel.slab(70, y, 14, 8, 13, 12)
        }
        for (x in listOf(55, 69, 83, 97)) {
            iron.slab(x, 62, 11, 8, 135, 8)
            for (y in listOf(-9, 133)) steel.slab(x, y, 13, 8, 7, 12)
        }
        iron.slab(-15, 62, 9, 85, 85, 4)
        steel.slab(-115, 71, 23, 39, 116, 32)
        steel.slab(-15, 120, 18, 107, 18, 22)
        repeat(7) { iron.slab(-115, 29 + it * 14, 40, 40, 4, 3, -.46f) }
        repeat(9) { i ->
            val y = 13 + i * 12
            iron.slab(-86, y, 14, 13, 10, 14)
            steel.pipe(v(-70, y, 7), v(-70, y, 21), 5, n = 10)
            black.slab(119, y, 11, 14, 9, 8)
        }
        repeat(8) { i ->
            black.slab(107, -25 - 14 * i, 14, 33, 10, 13)
            gold.slab(107, -25 - 14 * i, 21, 23, 2, 2)
        }
        black.slab(128, 56, 21, 14, 54, 22)
        repeat(10) { i ->
            val y = 36 + 4 * i
            hose(v(128, y, 31), v(133, y, 65), v(163, y, 57), v(163, y, -22), 1.85f)
        }
    }

    // Parallel sections along a cubic curve keep the hose continuous at bends.
    private fun Piece.hose(a: Vec3, b: Vec3, c: Vec3, d: Vec3, radius: Float) {
        var side = up
        var last = emptyList<Vec3>()
        for (i in 0..16) {
            val t = i / 16f
            val u = 1f - t
            val p = a * (u * u * u) + b * (3 * u * u * t) + c * (3 * u * t * t) + d * (t * t * t)
            val tangent = ((b - a) * (u * u) + (c - b) * (2 * u * t) + (d - c) * (t * t)).normalized()
            if (i == 0 && kotlin.math.abs(side dot tangent) > .9f) side = across
            val normal = (tangent cross side).normalized()
            side = normal cross tangent
            val ring = List(9) { j ->
                val q = polar(radius, TURN * j / 8)
                p + side * q.x + normal * q.y
            }
            if (i > 0) repeat(8) { j -> black.quad(last[j], last[j + 1], ring[j + 1], ring[j]) }
            last = ring
        }
    }

    private fun Piece.cooler() {
        iron.slab(0, 0, -24, 78, 78, 9)
        copper.rim(34, 0, -20, -15)
        black.rim(39, 0, -15, 24)
        steel.rim(38, 36, 24, 26)
        hot.rim(36, 31, 24, 27)
        iron.rim(32, 0, 24, 28)
        for (s in sides) {
            for (t in sides) screw(34 * s, 34 * t, -20)
            val y = 10 * s
            iron.pipe(v(34, y, 12), v(49, y, 12), 9, n = 12)
            hose(v(49, y, 12), v(120, y, 16), v(169 - y, 8, 88), v(169 - y, 82, 88), 7f)
            steel.pipe(v(169 - y, 73, 88), v(169 - y, 82, 88), 8, n = 12)
        }
    }

    private fun Piece.memory() {
        for (s in sides) {
            val x = s * 14
            black.slab(x, 0, 0, 11, 134, 40)
            iron.slab(x, 0, 16, 13, 132, 9)
            hot.slab(x, 0, 21, 6, 124, 3)
            gold.slab(x, 0, -21, 3, 124, 3)
            repeat(8) { iron.slab(x, it * 16 - 56, -3, 13, 13, 20) }
        }
    }

    private fun Piece.drive() {
        black.slab(0, 0, -4, 95, 24, 4)
        repeat(4) { iron.slab(it * 19 - 31, 0, 0, 16, 18, 4) }
        steel.slab(-3, 0, 4, 81, 19, 4)
        repeat(4) { black.slab(7 + it * 7, 0, 6, 2, 17, 1, -.5f) }
        screw(43, 0, -2)
    }

    private fun Piece.graphics() {
        black.slab(0, 0, -29, 316, 114, 10)
        repeat(76) { steel.slab(it * 4 - 150, 0, -14, 1.6, 109, 21) }
        black.slab(0, 0, -3, 310, 110, 4)
        for (s in sides) {
            iron.slab(0, s * 53, 14, 312, 8, 34)
            iron.slab(s * 154, 0, 14, 8, 101, 34)
            for (x in listOf(-51, 51)) {
                iron.slab(x, 0, 14, 5, 103, 32)
                for (t in sides) steel.slab(x + 12 * t, s * 44, 31, 26, 4, 2, .55f * s * t)
            }
            for (y in sides) screw(151 * s, 51 * y, 31)
        }
        for (x in listOf(-102, 0, 102)) {
            iron.pipe(v(x, 0, 0), v(x, 0, 30), 51, 47, 40)
            steel.pipe(v(x, 0, 30), v(x, 0, 31), 50, 47.5, 40)
        }
        iron.slab(133, -63, -5, 9, 13, 10)
        repeat(2) { i ->
            val x = 61 + i * 29
            black.slab(x, 60, -14, 25, 10, 16)
            repeat(6) { j ->
                val lane = x + j * 4 - 10
                hose(v(lane, 65, -14), v(lane, 104, -14), v(lane, 103, -75), v(lane, 49, -75), 1.85f)
            }
        }
        // Flexible PCIe riser behind the vertically mounted card.
        black.slab(-35, 8, -57, 117, 5, 48)
        black.slab(-35, 28, -81, 117, 43, 5)
        repeat(34) { gold.slab(-84 + it * 3, 50, -87, 2, 3, 11) }
    }

    private fun Piece.supply() {
        black.slab(0, 0, -3, 340, 84, 173)
        iron.slab(0, 0, 86, 342, 86, 7)
        repeat(40) { black.slab(it * 8 - 156, 0, 90, 3, 45, 2, -.28f) }
        repeat(35) { iron.slab(it * 9 - 153, 42, 0, 5, 2, 139) }
        for (s in sides) for (t in sides) screw(s * 162, t * 34, 90)
    }
}
