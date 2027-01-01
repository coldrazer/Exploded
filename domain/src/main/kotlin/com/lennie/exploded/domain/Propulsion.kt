package com.lennie.exploded.domain

import kotlin.math.sqrt

internal fun DetailMeshes.hardware() {
    when (kind) {
        "Rolling bearing" -> {
            note = "The inner race drives the cage more slowly. The outer race stays fixed."
            piece(0) {
                steel.rim(38, 24, -20, 20)
                iron.rim(34, 28, 20, 21)
                bolts(6, 31, 21, 2)
                spin = 8f
            }
            piece(1) {
                repeat(12) { steel.bead(polar(51, it * TURN / 12), 13) }
                for (z in listOf(-11, 9)) gold.rim(57, 45, z, z + 2)
                repeat(12) {
                    val p = polar(51, (it + .5f) * TURN / 12)
                    gold.pipe(p - axial * 11f, p + axial * 11f, 3, n = 8)
                }
                spin = 3f
            }
            piece(2) {
                iron.rim(81, 64, -20, 20)
                steel.rim(80, 70, 20, 21)
            }
        }
        "Bolted joint" -> {
            direction = axial * -1f
            note = "Watch the nut advance along the thread, seat against the washer stack and back off."
            piece(0) {
                steel.rim(36, 0, 50, 76, 6)
                iron.rim(41, 15, 44, 50)
                iron.rim(17, 0, 76, 77, 6)
            }
            piece(1) {
                steel.rim(15, 0, -80, 50)
                copper.wind(15, -79, -3, 12, 2)
                iron.rim(48, 16, 0, 44)
            }
            piece(2) {
                gold.rim(33, 17, -27, -4, 6)
                steel.rim(38, 17, -4, 0)
                lift = v(0, 0, -38)
            }
        }
        else -> {
            piece(0) {
                iron.slab(0, 0, -12, 180, 124, 24)
                repeat(9) { steel.slab(0, it * 13 - 52, 0, 164, 1, 1) }
            }
            piece(1) {
                copper.slab(0, 0, 3, 180, 124, 6)
                repeat(13) { gold.slab(it * 13 - 78, 0, 6, 2, 120, 1) }
            }
            piece(2) {
                white.slab(0, 0, 9, 180, 124, 6)
                glass.slab(0, 0, 13, 180, 124, 2)
            }
            trace(
                "Follow heat across the bonded interfaces. Thickness is exaggerated.",
                v(-91, 0, -14),
                v(-91, 0, 3),
                v(-91, 0, 15),
            )
        }
    }
}

private fun Piece.disk() {
    iron.rim(46, 14, -15, 15)
    steel.rim(44, 33, 15, 18)
    gold.rim(23, 14, 15, 19)
    bolts(12, 38, 18, 2)
}
private fun Piece.stator() {
    iron.blades(25, 48, 91, 0, -1f)
    steel.rim(95, 91, -13, 13)
    copper.rim(96, 95, -3, 3)
}
internal fun DetailMeshes.propulsion() {
    airflow = true
    trace(
        "Air follows the bright stream. Rotor rows turn while guide vanes hold their angle.",
        v(0, 65, -90),
        v(0, 54, 0),
        v(22, 56, 90),
    )
    when (kind) {
        "jet_engine_fan", "jet_engine_hp_turbine" -> {
            piece(0) {
                steel.blades(20, 51, 101, 0)
                spin = 1f
            }
            piece(1) {
                iron.rim(51, 46, -13, 13)
                repeat(20) {
                    val a = TURN * it / 20
                    val p = polar(49, a)
                    gold.slab(p.x, p.y, 0, 6, 11, 29, a)
                }
                spin = 1f
            }
            piece(2) {
                disk()
                spin = 1f
            }
            note = "The blade roots transmit torque at the rim. The disk and blades turn together."
        }
        "jet_engine_booster", "jet_engine_rear_rotor", "jet_engine_lp_compressor" -> {
            piece(0) {
                disk()
                spin = 1f
            }
            piece(1) {
                stator()
                offset = v(0, 0, -180)
            }
            piece(2) {
                steel.blades(22, 46, 89, 29)
                iron.rim(49, 38, 15, 42)
                spin = 1f
            }
            pieces[0].offset = Vec3.ZERO
        }
        "jet_engine_hp_compressor", "jet_engine_rear_turbine", "jet_engine_lp_turbine" -> {
            piece(0) { stator() }
            piece(1) {
                disk()
                steel.blades(24, 46, 88, 0)
                spin = 1f
                offset = Vec3.ZERO
            }
            piece(2) {
                if (kind == "jet_engine_hp_compressor") {
                    repeat(6) { iron.rim(96, 90, it * 4 + 15, it * 4 + 17) }
                } else {
                    steel.rim(14, 8, -10, 80)
                    gold.rim(20, 14, 18, 32)
                    spin = 1f
                }
            }
            // Stator sits ahead of the rotor row.
            pieces[0].layers.values.forEach { mesh -> mesh.vertices.replaceAll { it - axial * 30f } }
        }
        "jet_engine_hp_shaft", "jet_engine_gearbox", "jet_engine_bearing", "jet_engine_shaft", "Torque coupling" -> {
            piece(0) {
                repeat(18) {
                    val a = it * TURN / 18
                    val p = polar(33, a)
                    gold.slab(p.x, p.y, -46, 7, 6, 43, a)
                }
                iron.rim(31, 28, -69, -23)
                spin = 1f
            }
            piece(1) {
                steel.rim(28, 18, -70, 70)
                iron.rim(35, 28, -23, -19)
                spin = 1f
            }
            piece(2) {
                iron.rim(47, 28, 14, 51)
                steel.rim(52, 30, 51, 55)
                bolts(10, 41, 55)
            }
            trace(
                "Torque passes from splines into the tube. The outer support stays stationary.",
                v(37, 0, -70),
                v(28, 0, -2),
                v(28, 0, 72),
            )
        }
        "Blade section" -> {
            direction = across
            val cuts = listOf(0, 10, 48, 64)
            repeat(3) { j ->
                piece(j) {
                    fun edge(k: Int, side: Int, z: Int): Vec3 {
                        val t = k / 64f
                        val h = 2 + 88 * sqrt(t) * (1 - t)
                        return v(t * 210 - 105, 140 * t * (1 - t) - 14 + side * h, z)
                    }
                    val mat = listOf(steel, iron, gold)[j]
                    for (i in cuts[j] until cuts[j + 1]) {
                        fun a(s: Int, z: Int) = edge(i, s, z)
                        fun b(s: Int, z: Int) = edge(i + 1, s, z)
                        mat.quad(a(-1, 30), b(-1, 30), b(1, 30), a(1, 30))
                        mat.quad(a(1, -30), b(1, -30), b(-1, -30), a(-1, -30))
                        mat.quad(a(1, 30), b(1, 30), b(1, -30), a(1, -30))
                        mat.quad(a(-1, -30), b(-1, -30), b(-1, 30), a(-1, 30))
                        if (i == cuts[j]) mat.quad(a(-1, -30), a(-1, 30), a(1, 30), a(1, -30))
                        if (i == cuts[j + 1] - 1) mat.quad(b(-1, 30), b(-1, -30), b(1, -30), b(1, 30))
                        if (j == 1) gold.pipe((a(1, 31) + a(-1, 31)) * .5f, (b(1, 31) + b(-1, 31)) * .5f, 1, n = 6)
                    }
                }
            }
            spacing = 75f
            trace(
                "The bright stream turns around the curved suction surface.",
                v(-120, 6, 8),
                v(-75, 45, 8),
                v(-35, 65, 8),
                v(10, 63, 8),
                v(72, 26, 8),
                v(127, -18, 8),
            )
        }
        "Blade attachment" -> {
            direction = up * -1f
            piece(0) {
                steel.slab(0, 39, 0, 112, 12, 85)
                iron.slab(0, 59, 0, 20, 28, 70, .12f)
            }
            piece(1) { iron.slab(0, 16, 0, 36, 34, 72) }
            piece(2) {
                repeat(4) {
                    steel.slab(0, -8 - 16 * it, 0, 85 - it * 10, 11, 72)
                    gold.slab(0, -15 - 16 * it, 0, 62 - it * 9, 5, 72)
                }
            }
            trace(
                "Centrifugal load pulls on the platform and spreads across the root flanks.",
                v(0, 55, 44),
                v(0, 0, 40),
                v(23, -61, 40),
            )
        }
        "Rotor disk" -> {
            piece(0) {
                steel.rim(30, 17, -26, 26)
                bolts(10, 23, 26, 2)
                spin = 1f
            }
            piece(1) {
                iron.rim(75, 30, -10, 10)
                steel.rim(73, 67, 10, 14)
                spin = 1f
            }
            piece(2) {
                steel.rim(85, 75, -17, 17)
                repeat(24) {
                    val a = it * TURN / 24
                    val p = polar(89, a)
                    gold.slab(p.x, p.y, 0, 10, 12, 32, a)
                }
                spin = 1f
            }
            route = emptyList()
            note = "The hub drives the web and rim at the same angular speed."
        }
        "jet_engine_fan_frame",
        "jet_engine_exhaust_frame",
        "jet_engine_outlet_guide",
        "jet_engine_lp_stator",
        "jet_engine_hp_stator",
        "jet_engine_nozzle_guide",
        "Support struts",
        "Stator cascade",
        -> {
            piece(0) {
                iron.blades(if (kind == "Support struts") 8 else 26, 27, 81, 0, -1f)
                steel.rim(27, 20, -13, 13)
            }
            piece(1) { steel.rim(95, 81, -15, 15) }
            piece(2) { bolts(16, 88, 15) }
            note = "The fixed vanes redirect air as it passes through the shroud."
        }
        "jet_engine_spinner",
        "Streamlined shell",
        "jet_engine_diffuser",
        "jet_engine_nozzle",
        "jet_engine_exhaust_cone",
        -> {
            piece(0) {
                repeat(24) { i ->
                    val r = 9 + i * 2.9
                    steel.rim(r, r - 4, -78 + i * 4, -74 + i * 4)
                }
                iron.bead(v(0, 0, -78), 9)
            }
            piece(1) {
                iron.rim(80, 55, 18, 24)
                if (kind == "Streamlined shell") {
                    repeat(8) { gold.pipe(v(0, 0, -70), polar(64, it * TURN / 8, 18), 3, n = 8) }
                } else {
                    bolts(16, 67, 24)
                }
            }
            piece(2) {
                copper.rim(74, 52, 29, 36)
                iron.rim(55, 25, 36, 50)
            }
            if (kind == "jet_engine_spinner") {
                pieces.forEach { it.spin = 1f }
            }
            trace(
                "The contoured shell guides the passing stream around the centerline.",
                v(0, 20, -100),
                v(0, 62, -34),
                v(0, 92, 20),
                v(0, 92, 80),
            )
        }
        "jet_engine_lines" -> {
            piece(0) {
                steel.rim(24, 16, -90, -30)
                iron.rim(33, 16, -50, -30, 6)
            }
            piece(1) { gold.rim(28, 16, -30, -20) }
            piece(2) {
                steel.rim(24, 16, -20, 90)
                iron.rim(33, 16, -20, 0, 6)
            }
            trace("A union clamps the seal between two tubes.", v(0, 0, -90), v(0, 0, 90))
        }
        "jet_engine_manifold", "jet_engine_combustor", "Fuel injector", "Flame stabilizer" -> {
            piece(0) {
                steel.rim(27, 10, -93, -35)
                gold.blades(12, 12, 25, -47)
                iron.rim(36, 27, -80, -71)
            }
            piece(1) {
                copper.rim(46, 28, -35, -10)
                gold.blades(14, 11, 28, -22)
                bolts(14, 38, -10, 2)
            }
            piece(2) {
                if (kind == "Fuel injector") {
                    repeat(12) { j -> repeat(8) { i -> hot.bead(polar(5 + i * 6, TURN * j / 12, i * 10), 1.9, n = 6) } }
                } else {
                    iron.rim(53, 46, -21, 54)
                    repeat(3) { i ->
                        steel.rim(58, 53, i * 22 - 11, i * 22 - 4)
                        repeat(14) { j ->
                            val a = j * TURN / 14
                            black.pipe(polar(53, a, i * 22), polar(54, a, i * 22), 4, n = 8)
                        }
                    }
                }
            }
            trace(
                "Follow the feed through the swirler and into the mixing zone.",
                v(0, 0, -115),
                v(0, 0, -42),
                v(-12, 6, -10),
                v(32, 22, 70),
            )
        }
        "Blade cooling", "Liner cooling" -> {
            direction = axial
            piece(0) {
                iron.slab(0, 0, -15, 138, 164, 10)
                repeat(5) { i ->
                    copper.pipe(v(i * 24 - 48, -70, -4), v(i * 24 - 48, 70, -4), 6, 4, 16)
                    if (i < 4) {
                        val y = if (i % 2 == 0) 70 else -70
                        copper.pipe(v(i * 24 - 48, y, -4), v(i * 24 - 24, y, -4), 6, n = 12)
                    }
                }
            }
            piece(1) {
                steel.slab(0, 0, 5, 138, 164, 6)
                repeat(12) { i ->
                    repeat(5) { j ->
                        val p = v(j * 24 - 48, i * 12 - 65, 8)
                        black.pipe(p, p + axial, 3, n = 8)
                    }
                }
            }
            piece(2) { glass.slab(0, 0, 10, 138, 164, 3) }
            trace(
                "Bleed air travels through internal channels and leaves as a protective film.",
                v(-48, -68, -4),
                v(-48, 68, -4),
                v(-24, 68, -4),
                v(-24, -65, -4),
                v(0, -65, 12),
                v(0, 85, 15),
            )
        }
        "Labyrinth seal" -> {
            piece(0) {
                repeat(6) { steel.rim(64, 46, it * 16 - 45, it * 16 - 42) }
                spin = 1f
            }
            piece(1) {
                iron.rim(46, 33, -56, 55)
                spin = 1f
            }
            piece(2) {
                glass.rim(76, 69, -55, 55)
                copper.rim(80, 69, 55, 60)
            }
            airflow = false
            trace(
                "Leakage squeezes through each tip clearance and expands between teeth.",
                *Array(13) { v(if (it % 2 == 0) 66 else 52, 0, it * 8 - 44) },
            )
        }
        "Acoustic liner", "jet_engine_intake", "jet_engine_lower_cowl", "jet_engine_nacelle" -> {
            piece(0) {
                iron.slab(0, 0, -14, 170, 134, 4)
                repeat(14) { i ->
                    repeat(11) { j ->
                        val p = v(i * 12 - 78, j * 12 - 60, -16)
                        black.pipe(p, p - axial, 3, n = 6)
                    }
                }
            }
            piece(1) {
                repeat(11) { i ->
                    repeat(7) { j ->
                        val p = v(i * 15 - 75, j * 17 - 54 + (i % 2) * 8, -12)
                        gold.pipe(p, p + axial * 24f, 10, 8, 6)
                    }
                }
            }
            piece(2) {
                steel.slab(0, 0, 14, 170, 134, 4)
                if (kind == "jet_engine_nacelle") bolts(8, 58, 16)
            }
            trace(
                "Pressure oscillations enter the perforations and reflect inside the cells.",
                v(0, 0, -38),
                v(0, 0, 10),
                v(0, 0, -38),
            )
        }
        "Thermal barrier" -> hardware()
        else -> error("Missing engine assembly $kind")
    }
}
