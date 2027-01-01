package com.lennie.exploded.domain

import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** The engine drawings face +Z in the machine shop, +Y in a radial scene primitive. */
object RotorMeshes {
    fun layers(model: String, part: Part): Map<ColorToken, PartMesh> {
        val radius = ((part.params.radius ?: .07f) * 1000).roundToInt()
        val layers = if (model == "computer") {
            mapOf(ColorToken.PLASTIC to Desktop.rotor(radius))
        } else {
            val shop = Piece()
            shop.machine(part.id, radius, ((part.params.height ?: .02f) * 500).roundToInt())
            shop.layers.filterValues { it.vertices.isNotEmpty() }
        }
        fun rotate(p: Vec3) = Vec3(p.x, p.z, -p.y)
        for (mesh in layers.values) {
            mesh.vertices.replaceAll { rotate(it) * if (model == "computer") 1f else .001f }
            mesh.normals.replaceAll(::rotate)
        }
        return layers
    }

    private fun Piece.machine(id: String, r: Int, h: Int) {
        when (id) {
            "intake" -> {
                white.rim(160, 149, -27, 8, 96)
                layers.getOrPut(ColorToken.PLASTIC) { PartMesh() }.rim(161, 160, -15, -12, 96)
                steel.rim(161, 148, 8, 19, 96)
                repeat(10) { j ->
                    val a = TURN * j / 20
                    val b = TURN * (j + 1) / 20
                    steel.band(154.5f + 6.5f * cos(a), 19 + 7 * sin(a), 154.5f + 6.5f * cos(b), 19 + 7 * sin(b))
                }
                iron.rim(150, 148, -27, 8, 96)
            }
            "nacelle", "lower_cowl" -> cowl(id == "nacelle")
            "spinner" -> {
                fun point(t: Float, a: Float) = polar(39 * cos(t), a, -26 + 56 * sin(t))
                repeat(18) { i ->
                    val a = TURN * i / 72
                    val b = TURN * (i + 1) / 72
                    black.band(39 * cos(a), -26 + 56 * sin(a), 39 * cos(b), -26 + 56 * sin(b))
                }
                steel.rim(40, 34, -30, -26)
                repeat(72) { i ->
                    fun mark(j: Int) = point(.73f + j * .0116f, j * .135f + 2f) + axial * .6f
                    white.pipe(mark(i), mark(i + 1), 2.2, n = 6)
                }
            }
            "fan" -> {
                iron.rim(43, 14, -15, 15)
                steel.rim(41, 33, 12, 15)
                bolts(12, 28, 13, 2)
                iron.rim(43, 40, -14, -12, 96)
                repeat(20) { blade ->
                    fun edge(i: Int, side: Int): Vec3 {
                        val t = i / 12f
                        val sweep = .97f * t * t - .45f * t
                        return polar(
                            42 + 105 * t,
                            TURN * (blade + sweep + side * (.43f + .04f * t)) / 20,
                            side * (2 - t) + 2 * sin(t * TURN * .5f),
                        )
                    }
                    repeat(12) { i ->
                        val a = edge(i, -1)
                        val b = edge(i + 1, -1)
                        val c = edge(i + 1, 1)
                        val d = edge(i, 1)
                        black.quad(a, b, c, d)
                        black.quad(d, c, b, a)
                        steel.pipe(d, c, 1.5, n = 6)
                    }
                }
            }
            "fan_frame", "exhaust_frame" -> {
                val bore = if (id == "fan_frame") 35 else 27
                steel.rim(r, r - 5, -h, h)
                iron.rim(bore + 7, bore, -h, h)
                repeat(8) {
                    val angle = it * TURN / 8
                    steel.pipe(polar(bore + 3, angle), polar(r - 2, angle), 6, n = 10)
                    val p = polar(r, angle)
                    iron.slab(p.x, p.y, 0, 8, 18, 23, angle)
                }
                bolts(12, bore + 4, h, 1)
            }
            "outlet_guide", "lp_stator", "hp_stator", "nozzle_guide" -> {
                val hub = if (id == "outlet_guide") 88 else r * 3 / 5
                steel.rim(r, r - 4, -h, h)
                iron.rim(hub, hub - 4, -h, h)
                (if (r > 100) black else iron).blades(if (r > 100) 40 else 28, hub, r - 4, 0, -.62f)
                steel.rim(r + 2, r - 3, h - 2, h)
                iron.rim(r, r - 3, -h, -h + 2)
                bolts(12, r, h, 1)
            }
            "booster", "lp_compressor", "hp_compressor", "rear_rotor", "hp_turbine", "lp_turbine", "rear_turbine" -> {
                val count = if (id == "hp_compressor") 5 else 1
                val hub = r * 54 / 100
                iron.rim(hub, 19, -h, h)
                steel.rim(hub + 1, hub - 4, h - 3, h + 1)
                steel.rim(24, 18, -h, h + 2)
                repeat(count) { row ->
                    val z = (count - 1 - 2 * row) * h / count
                    val blade = if (row % 2 == 1 || id == "hp_turbine") iron else steel
                    blade.blades(28 + row * 2, hub, r - row * 2, z, if (count == 1) .85f else .43f)
                    gold.rim(hub + 1, hub, z - 1, z + 1)
                }
                bolts(10, hub - 8, h, 1)
            }
            "diffuser", "nozzle" -> {
                val end = if (id == "nozzle") 68 else r - 6
                iron.band(end, -h, r, h)
                steel.band(r - 4, h, end - 4, -h)
                steel.rim(r + 2, r - 5, h - 4, h)
                steel.rim(end + 1, end - 4, -h, -h + 3)
                bolts(16, r - 1, h, 2)
                repeat(12) {
                    val a = TURN * it / 12
                    steel.pipe(polar(end, a, -h), polar(r, a, h), 1, n = 6)
                }
            }
            "exhaust_cone" -> {
                iron.rim(52, 29, 57, 65)
                gold.rim(52, 46, 54, 57)
                steel.band(44, 27, 52, 54)
                iron.band(25, -24, 44, 27)
                steel.band(0, -65, 25, -24)
            }
            "combustor" -> {
                copper.rim(73, 69, -36, 36)
                gold.rim(46, 43, -36, 36)
                for (z in listOf(-39, 34)) steel.rim(77, 43, z, z + 5)
                for (row in -2..2) repeat(32) {
                    val a = TURN * (it + row * .5f) / 32
                    black.pipe(polar(72, a, row * 13), polar(73.6, a, row * 13), if (row == 0) 5 else 3, n = 8)
                }
                bolts(16, 68, 39, 2)
            }
            "manifold" -> {
                steel.rim(76, 71, -4, 4)
                repeat(16) {
                    val a = TURN * it / 16
                    gold.pipe(polar(74, a), polar(57, a), 3, n = 8)
                    copper.pipe(polar(57, a, -6), polar(57, a, 6), 5, 2, 10)
                }
            }
            "shaft", "hp_shaft" -> {
                steel.rim(r - 2, r - 5, -h, h)
                for (z in listOf(-h / 2, 0, h / 2)) {
                    iron.rim(r + 1, r - 2, z - 5, z + 5)
                    steel.rim(r + 3, r, z - 3, z + 3)
                }
                for (side in listOf(-1, 1)) {
                    val z = side * (h - 40)
                    iron.rim(r + 1, r - 2, z - 6, z + 6)
                    gold.rim(r + 2, r, z - 1, z + 1)
                    repeat(20) {
                        val a = TURN * it / 20
                        iron.pipe(polar(r - 2, a, side * h), polar(r - 2, a, side * (h - 33)), 1.3, n = 6)
                    }
                }
            }
            "bearing" -> {
                iron.rim(35, 30, -9, 9)
                steel.rim(18, 14, -9, 9)
                gold.rim(28, 20, -3, -1)
                repeat(12) { steel.bead(polar(24, it * TURN / 12), 6) }
            }
            "gearbox" -> {
                iron.slab(0, 0, 0, 53, 48, 56)
                for (x in listOf(-14, 14)) {
                    steel.pipe(v(x, 0, -37), v(x, 0, 29), 20)
                    iron.pipe(v(x, 0, 29), v(x, 0, 38), 12, 5)
                    repeat(14) {
                        val a = TURN * it / 14 + if (x < 0) .22f else 0f
                        val p = polar(12, a)
                        steel.slab(x + p.x, p.y, 35, 5, 3, 7, a)
                    }
                }
                bolts(8, 23, 28, 2)
            }
            "lines" -> {
                for (i in -1..2) {
                    val x = 9 * i
                    val points = listOf(
                        v(x - 26, 14, 105),
                        v(x - 26, 14, 67),
                        v(x, 0, 43),
                        v(x, 0, -48),
                        v(x + 15, 12, -68),
                        v(x + 15, 12, -105),
                    )
                    points.zipWithNext { a, b ->
                        steel.pipe(a, b, 2.5, n = 10)
                        iron.bead(a, 3, 8)
                    }
                    for (p in listOf(points.first(), points.last())) {
                        gold.pipe(p - axial * 5f, p + axial * 5f, 4, 2, 6)
                    }
                }
            }
            else -> error("Unknown engine component $id")
        }
    }

    private fun PartMesh.band(r: Number, z: Number, end: Number, back: Number) {
        repeat(96) {
            val a = TURN * it / 96
            val b = TURN * (it + 1) / 96
            quad(polar(r, a, z), polar(r, b, z), polar(end, b, back), polar(end, a, back))
        }
    }

    private fun Piece.cowl(upper: Boolean) {
        // The near quadrant stays open so the moving compressor and hot section remain visible.
        val center = across * if (upper) 80f else -80f
        val start = if (upper) -.34f else TURN / 4
        val sweep = TURN / 4 + .34f
        if (upper) {
            for (side in listOf(-1, 1)) {
                val x = side * 5
                val route = listOf(
                    v(x + 24, -68, 150),
                    v(x, -68, 58),
                    v(x + 2 * side, -70, 35),
                    v(x + 2 * side, -70, -30),
                    v(x, -66, -55),
                    v(x + 15, -66, -108),
                )
                route.zipWithNext { a, b ->
                    iron.pipe(a, b, 3, n = 10)
                    steel.bead(a, 4, 8)
                }
            }
        }
        val profile = listOf(211 to 160, 130 to 157, 35 to 145, -35 to 125, -145 to 112, -211 to 97)
        profile.zipWithNext { (z, r), (next, end) ->
            fun p(i: Int, back: Boolean, inset: Int) =
                polar((if (back) end else r) - inset, start + sweep * i / 40, if (back) next else z) - center
            repeat(40) { i ->
                white.quad(p(i, true, 0), p(i + 1, true, 0), p(i + 1, false, 0), p(i, false, 0))
                iron.quad(p(i, false, 7), p(i + 1, false, 7), p(i + 1, true, 7), p(i, true, 7))
                steel.pipe(p(i, false, 0), p(i + 1, false, 0), .8, n = 5)
                steel.pipe(p(i, true, 4), p(i + 1, true, 4), 4, n = 6)
            }
            for (j in listOf(0, 40)) {
                hot.pipe(p(j, false, 3), p(j, true, 3), 4, n = 8)
                steel.bead(p(j, false, 4), 5)
            }
        }
    }
}
