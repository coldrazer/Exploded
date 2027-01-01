package com.lennie.exploded.domain

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/** The suspended spans. Drawing dimensions are in millimetres in the tabletop model. */
object SuspensionBridge {
    const val YAW = .54f
    const val PITCH = .24f
    private val sides = listOf(-1, 1)

    // Both halves share a teaching station, but move about their own centres.
    fun pivot(id: String) = when (id) {
        "towers", "saddles", "piers" -> .275f
        "anchors" -> .421f
        else -> 0f
    }

    fun spacing(id: String) = if (id == "anchors") .156f else .465f

    private val heights = mapOf(
        "saddles" to .31f, "cables" to .255f, "towers" to .037f,
        "hangers" to .088f, "truck" to -.032f, "deck" to -.096f,
        "truss" to -.167f, "piers" to -.275f, "anchors" to -.292f,
    )

    fun arrange(spec: SceneSpec, poses: List<PartPose>): List<PartPose> = poses.mapIndexed { index, pose ->
        val part = spec.parts[index]
        val target = Vec3(0f, heights.getValue(part.id), 0f)
        val exploded = Vec3.of(part.position) + Vec3.of(part.explodeAxis).normalized() * part.explodeDistance
        pose.copy(position = pose.position + (target - exploded) * pose.explodeFraction)
    }

    fun scale(id: String, spread: Float): Vec3 {
        val end = when (id) {
            "towers" -> v(1.12, 1.28, 1.05)
            "deck", "truss" -> v(.78, 1, 1)
            "hangers" -> v(.78, .66, 1)
            "cables" -> v(.78, .65, 1)
            "truck" -> v(1.45, 1.45, 1.45)
            "anchors" -> v(.88, .85, .88)
            "piers" -> v(.92, .86, .86)
            else -> v(1, 1, 1)
        }
        return Vec3.lerp(v(1, 1, 1), end, spread)
    }

    private fun height(x: Float): Float {
        val t = abs(x) / 275f
        return if (t <= 1) 17 + 193 * t * t else 210 - (abs(x) - 275) * 1.55f
    }

    fun layers(id: String, side: Int = 0): Map<ColorToken, PartMesh> = Piece().run {
        when (id) {
            "deck" -> roadway()
            "truck" -> vehicle(0, 0, 1f, true)
            "truss" -> lattice()
            "cables", "hangers" -> suspension(id == "cables")
            else -> for (s in sides) {
                if (side != 0 && side != s) continue
                val x = if (side == 0) s * if (id == "anchors") 421 else 275 else 0
                when (id) {
                    "towers" -> tower(x)
                    "saddles" -> saddle(x)
                    "piers" -> pier(x)
                    "anchors" -> anchorage(x, s)
                }
            }
        }
        layers.values.forEach { mesh -> mesh.vertices.replaceAll { it * .001f } }
        layers.filterValues { it.indices.isNotEmpty() }
    }

    private fun Piece.vehicle(x: Int, z: Int, size: Float, truck: Boolean) {
        val y = if (truck) 0f else 6 + 19 * size
        val paint = if (truck || x % 2 == 0) white else if (x % 3 == 0) hot else steel
        if (truck) {
            white.slab(-8, 2, 0, 34, 23, 22)
            gold.slab(-8, -8, 0, 35, 2, 23)
            white.slab(17, -3, 0, 14, 16, 21)
            black.slab(18, 0, 0, 13, 7, 22)
            for (s in sides) white.slab(24, -7, s * 7, 2, 3, 4)
        } else {
            paint.slab(x, y - 10 * size, z, 48 * size, 12 * size, 22 * size)
            black.slab(x, y, z, 26 * size, 9 * size, 21 * size)
            paint.slab(x, y + 5 * size, z, 24 * size, 2 * size, 21 * size)
        }
        for (wheel in if (truck) listOf(-17, -6, 17) else listOf(-15, 15)) {
            val p = v(x + wheel * size, y - 14 * size, z)
            black.pipe(p - axial * (12 * size), p + axial * (12 * size), 5 * size, n = 10)
            if (truck) steel.pipe(p - axial * 13f, p + axial * 13f, 2, n = 10)
        }
    }

    private fun Piece.roadway() {
        iron.slab(0, 0, 0, 840, 12, 88)
        for (i in -2..2) repeat(36) {
            white.slab((it - 17.5f) * 23, 6.4, i * 12, 12, .8, 1)
        }
        for (s in sides) {
            steel.slab(0, 7, s * 39, 840, 3, 7)
            copper.slab(0, 7, s * 43, 840, 7, 3)
            hot.slab(0, 15, s * 43, 840, 2, 2)
            repeat(85) { copper.slab(it * 10 - 420, 12, s * 43, 1.2, 8, 2) }
            repeat(14) { i ->
                val x = i * 58 - 377
                copper.slab(x, 21, s * 40, 1.6, 27, 1.6)
                copper.slab(x, 34, s * 37, 2, 2, 8)
                white.slab(x, 33, s * 34, 3, 2, 5)
            }
        }
        for (x in listOf(-368, -223, -135, -65, 89, 180, 239, 355)) {
            vehicle(x, if (x % 2 == 0) -26 else 26, .39f, false)
        }
    }

    private fun Piece.lattice() {
        for (s in sides) {
            val z = s * 44
            sides.forEach { copper.slab(0, it * 14, z, 840, 4, 5) }
            repeat(42) {
                val x = it * 20 - 420
                val y = if (it % 2 == 0) 14f else -14f
                hot.slab(x + 10, 0, z, hypot(20f, 28f), 3, 4, atan2(-2 * y, 20f))
                if (it % 2 == 0) copper.slab(x, 0, z, 3, 29, 4)
            }
        }
        repeat(22) { copper.slab(it * 40 - 420, 12, 0, 4, 5, 88) }
    }

    private fun Piece.suspension(cables: Boolean) {
        for (s in sides) {
            val z = s * 49
            for ((start, end, count) in listOf(Triple(-421, -275, 12), Triple(-275, 275, 44), Triple(275, 421, 12))) {
                repeat(count) { i ->
                    val x = start + (end - start) * i.toFloat() / count
                    val u = start + (end - start) * (i + 1f) / count
                    val y = height(x)
                    if (cables) {
                        val a = v(x, y - 100, z)
                        val b = v(u, height(u) - 100, z)
                        val tangent = (b - a).normalized()
                        hot.pipe(a, b, 3.6, n = 12)
                        copper.pipe(a - tangent * 1.6f, a + tangent * 1.6f, 4.8, n = 8)
                    } else if (abs(x) != 275f) {
                        copper.pipe(v(x, -108, z), v(x, y - 84, z), 1.15, n = 6)
                        hot.slab(x, -106, z, 3, 6, 4)
                    }
                }
            }
        }
    }

    private fun Piece.tower(x: Int) {
        for (d in sides) {
            val z = d * 59
            repeat(4) { tier ->
                val y = tier * 90 - 135
                val w = 34 - 3 * tier
                copper.slab(x, y, z, w, 90, 25 - tier)
                for (rib in -1..1) {
                    hot.slab(x + rib * (w / 2 - 2), y, z + d * (13 - tier * .5), 2, 90, 2)
                    for (s in sides) hot.slab(x + s * w * .5, y, z + rib * 8, 2, 90, 2)
                }
                hot.slab(x, y + 43, z, w + 2, 4, 27 - tier)
            }
            copper.slab(x, -162, z, 39, 36, 36)
            hot.slab(x, 174, z, 32, 9, 30)
        }
        // Leave the traffic opening clear between the lower and upper portals.
        for (y in listOf(-117, -101, -4, 52, 108, 164)) {
            copper.slab(x, y, 0, 19, 17, 102)
            for (s in sides) {
                hot.slab(x, y + s * 8, 0, 23, 3, 102)
                copper.slab(x, y - 11, s * 42, 21, 10, 12)
            }
            repeat(13) { hot.slab(x, y, it * 7 - 42, 21, 14, 1.6) }
        }
    }

    private fun Piece.saddle(x: Int) {
        for (d in sides) {
            val z = d * 49
            copper.slab(x, 0, z, 36, 5, 24)
            hot.pipe(v(x, 2, z - 9), v(x, 2, z + 9), 11, 5, 18)
            for (s in sides) gold.slab(x + s * 14, 4, z, 3, 4, 18)
        }
    }

    private fun Piece.pier(x: Int) {
        fun oval(r: Int, y: Int, h: Int, mesh: PartMesh) {
            val first = mesh.vertices.size
            mesh.pipe(v(x, y, 0), v(x, y + h, 0), r, n = 40)
            for (i in first until mesh.vertices.size) {
                val a = mesh.vertices[i]
                val n = mesh.normals[i]
                mesh.vertices[i] = a.copy(z = a.z * 2.1f)
                mesh.normals[i] = n.copy(z = n.z / 2.1f).normalized()
            }
        }
        oval(44, -50, 88, steel)
        oval(46, 38, 7, white)
        oval(46, -50, 9, iron)
        for (d in sides) copper.slab(x, 48, d * 59, 44, 8, 42)
    }

    private fun Piece.anchorage(x: Int, side: Int) {
        val origin = v(x, 0, 0)
        // Battered concrete faces with projecting caps and inset vertical ribs.
        val bottom = listOf(v(-44, -49, 82), v(44, -49, 82), v(44, -49, -82), v(-44, -49, -82))
        val top = bottom.map { v(it.x * .61f, 43, it.z * .81f) }
        for (i in bottom.indices) {
            val j = (i + 1) % 4
            steel.quad(origin + bottom[i], origin + bottom[j], origin + top[j], origin + top[i])
            for (k in 0..4) {
                val t = k / 5f
                white.pipe(
                    origin + Vec3.lerp(bottom[i], bottom[j], t),
                    origin + Vec3.lerp(top[i], top[j], t),
                    1.4,
                    n = 6,
                )
            }
        }
        white.slab(x, -49, 0, 91, 5, 168)
        white.slab(x, 43, 0, 57, 4, 138)
        for (d in sides) {
            val z = d * 49
            copper.slab(x, 48, z, 30, 9, 24)
            hot.pipe(v(x, 51, z - 9), v(x, 51, z + 9), 10, 4, 16)
            for (i in -1..1) copper.pipe(v(x, 52, z + i * 5), v(x - side * 9, 66, z + i * 2), 1.5, n = 6)
        }
    }
}
