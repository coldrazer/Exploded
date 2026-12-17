package com.lennie.exploded.domain

import kotlin.math.abs
import kotlin.math.sin

private fun Piece.bundle(split: Boolean = false) {
    // Hexagonal close packing, four shells around one central strand.
    for (i in -4..4) for (j in -4..4) if (abs(i + j) <= 4) {
        val p = v(12 * i + 6 * j, 10.392 * j, 0)
        val end = if (split) Vec3.ZERO + p * 1.75f else p
        steel.pipe(p - axial * 72f, end + axial * 65f, 5.95, n = 10)
        gold.pipe(end + axial * 65f, end + axial * 66f, 4.9, n = 8)
        iron.pipe(end + axial * 66f, end + axial * 67f, 2.1, n = 6)
    }
}
private fun Piece.clamp() {
    iron.rim(72, 59, -29, 29)
    for (z in listOf(-31, 25)) copper.rim(77, 59, z, z + 6)
    for (s in listOf(-1, 1)) {
        copper.slab(s * 79, 0, 0, 22, 21, 55)
        for (z in listOf(-17, 0, 17)) {
            steel.pipe(v(s * 80, -16, z), v(s * 80, 16, z), 4, n = 8)
            gold.pipe(v(s * 80, 11, z), v(s * 80, 18, z), 7, n = 6)
        }
    }
}
private fun Piece.girder(y: Int) {
    for (s in listOf(-1, 1)) copper.slab(0, y + s * 23, 0, 200, 6, 72)
    iron.slab(0, y, 0, 198, 40, 7)
    repeat(7) { copper.slab(it * 30 - 90, y, 0, 4, 40, 65) }
}
private fun Piece.fasteners(y: Int) {
    for (x in listOf(-75, -25, 25, 75)) for (z in listOf(-24, 24)) {
        steel.pipe(v(x, y - 6, z), v(x, y + 30, z), 3, n = 10)
        gold.pipe(v(x, y + 30, z), v(x, y + 35, z), 6, n = 6)
        iron.pipe(v(x, y - 10, z), v(x, y - 6, z), 5, n = 6)
    }
}
internal fun DetailMeshes.structure() {
    direction = up * -1f
    spacing = 96f
    trace(
        "Follow the load across the bearing faces to the support below.",
        v(0, 84, 39),
        v(0, 0, 39),
        v(0, -76, 39),
    )
    when (kind) {
        "golden_gate_cables" -> {
            direction = axial
            spacing = 258f
            piece(0) { bundle() }
            piece(1) {
                iron.rim(55, 54, -60, 60)
                steel.wind(56.9, -58, 58, 24, 2.1)
            }
            piece(2) { clamp() }
            trace(
                "The band grips the wrapped bundle. Suspender force enters the cable through friction.",
                v(0, -80, 0),
                v(0, -55, 0),
                v(0, -43, 35),
                v(0, -42, 92),
            )
        }
        "Parallel strand", "Splayed strand" -> {
            direction = axial
            spacing = 210f
            piece(0) {
                steel.pipe(v(0, 0, -88), v(0, 0, 120), 6)
                gold.rim(6.5, 6, -88, 120)
            }
            piece(1) {
                for (i in -4..4) for (j in -4..4) if (abs(i + j) <= 4 && (i != 0 || j != 0)) {
                    val p = v(13 * i + 6.5 * j, 11.26 * j, 0)
                    steel.pipe(p - axial * 84f, p + axial * (60f - 5 * abs(i + j)), 6.4, n = 10)
                }
            }
            piece(2) {
                iron.rim(61, 59, -64, 26)
                copper.rim(64, 59, 26, 33)
                copper.rim(64, 59, -71, -64)
            }
            trace(
                "The highlighted wire shares the longitudinal pull with parallel neighbors.",
                v(0, 0, -111),
                v(0, 0, 0),
                v(0, 0, 138),
            )
        }
        "Wire rope" -> {
            direction = axial
            spacing = 210f
            repeat(2) { i ->
                piece(i) {
                    repeat(7) { j ->
                        if ((i == 0) == (j != 0)) (if (j == 0) gold else steel).wind(38, -80, 80, 1, 16, TURN * j / 7)
                    }
                }
            }
            piece(2) { iron.rim(21, 0, -98, 98) }
            trace(
                "Follow a helical strand around the central rope core.",
                *Array(30) { polar(56, TURN * it / 29, -80 + 160 * it / 29) },
            )
        }
        "Cable wrapping", "Galvanized wire", "Zinc coating" -> {
            direction = axial
            spacing = 210f
            when (kind) {
                "Cable wrapping" -> {
                    piece(0) { steel.wind(50, -75, 75, 18, 4) }
                    piece(1) { copper.rim(58, 54, -75, 75) }
                    piece(2) {
                        iron.rim(61, 58, -6, 6)
                        gold.slab(0, 60, 0, 25, 8, 13)
                    }
                    trace(
                        "A close helix limits open paths for moisture along the cable.",
                        *Array(36) { polar(62, it * TURN / 18, -70 + it * 4) },
                    )
                }
                "Galvanized wire" -> {
                    piece(0) {
                        iron.rim(42, 0, -100, 100)
                        steel.rim(36, 0, 100, 101)
                    }
                    piece(1) { steel.rim(47, 42, -76, 76) }
                    piece(2) { copper.rim(49, 47, -58, 58) }
                    trace(
                        "Tension travels along the steel core. Zinc covers the outside.",
                        v(0, 0, -115),
                        v(0, 0, 0),
                        v(0, 0, 115),
                    )
                }
                else -> {
                    piece(0) { for (s in listOf(-1, 1)) steel.slab(s * 50, 0, 12, 82, 130, 10) }
                    piece(1) { repeat(15) { hot.bead(v(7 * sin(it * 3f), it * 8 - 55, 10), 3, n = 6) } }
                    piece(2) { iron.slab(0, 0, -5, 182, 130, 24) }
                    trace(
                        "At a wet scratch, zinc supplies electrons through the metal to exposed steel.",
                        v(-42, 0, 18),
                        v(-12, 0, 4),
                        v(0, 0, 13),
                    )
                }
            }
        }
        "Cable band" -> {
            direction = axial
            spacing = 210f
            piece(0) {
                iron.rim(73, 55, -31, 31)
                for (s in listOf(-1, 1)) copper.slab(s * 79, 0, 0, 25, 32, 56)
            }
            piece(1) {
                for (s in listOf(-1, 1)) for (z in listOf(-15, 15)) {
                    steel.pipe(v(s * 80, -27, z), v(s * 80, 28, z), 5, n = 8)
                    gold.pipe(v(s * 80, 16, z), v(s * 80, 25, z), 9, n = 6)
                }
            }
            piece(2) { for (z in listOf(-11, 6)) gold.rim(80, 73, z, z + 5) }
            trace(
                "The two lips locate the rope. Side bolts maintain pressure on the cable.",
                v(80, 40, 15),
                v(80, 0, 15),
                v(60, 0, 15),
            )
        }
        "golden_gate_hangers" -> {
            piece(0) {
                for (x in listOf(-66, 66)) {
                    steel.pipe(v(x, -87, 0), v(x, 43, 0), 6)
                    repeat(6) {
                        val p = polar(5, it * TURN / 6)
                        iron.pipe(v(x + p.x, -87, p.y), v(x + p.x, 43, p.y), 1.5, n = 6)
                    }
                }
            }
            piece(1) {
                iron.rim(60, 48, -19, 19)
                copper.rim(71, 60, -25, -9)
                copper.rim(71, 60, 9, 25)
                layers.values.forEach { m -> m.vertices.replaceAll { it + up * 43f } }
                repeat(
                    18,
                ) {
                    steel.pipe(
                        polar(66, TURN * it / 36) + up * 43f,
                        polar(66, TURN * (it + 1) / 36) + up * 43f,
                        6,
                        n = 10,
                    )
                }
                offset = v(0, 150, 0)
            }
            pieces[0].offset = Vec3.ZERO
            piece(2) {
                copper.slab(0, -88, 0, 162, 16, 36)
                for (x in listOf(-66, 66)) gold.pipe(v(x, -103, 0), v(x, -77, 0), 10, n = 6)
            }
            trace(
                "The deck pulls down on the rope. The rope seats over the band.",
                v(-66, -104, 9),
                v(-66, 43, 9),
                v(-42, 92, 9),
                v(0, 109, 9),
            )
        }
        "golden_gate_saddles" -> {
            piece(0) { bundle() }
            piece(1) {
                for (s in listOf(-1, 1)) copper.slab(s * 59, -20, 0, 11, 68, 156)
                iron.slab(0, -59, 0, 129, 10, 156)
            }
            piece(2) {
                steel.slab(0, -72, 0, 169, 16, 176)
                for (s in listOf(-1, 1)) repeat(6) {
                    val p = v(s * 75, -64, it * 30 - 75)
                    iron.pipe(p, p + up * 6f, 5, n = 6)
                }
            }
        }
        "golden_gate_towers" -> {
            piece(0) {
                for (s in listOf(-1, 1)) {
                    copper.slab(s * 68, 0, 0, 29, 184, 54)
                    repeat(3) { gold.slab(s * 68 - 11 + it * 11, 0, 28, 2, 182, 3) }
                }
            }
            piece(1) {
                for (y in listOf(-37, 37)) {
                    iron.slab(0, y, 0, 107, 19, 36)
                    for (s in listOf(-1, 1)) copper.slab(0, y + s * 10, 0, 107, 3, 46)
                }
                offset = v(0, 0, 124)
            }
            pieces[0].offset = Vec3.ZERO
            piece(2) {
                for (s in listOf(-1, 1)) {
                    steel.slab(s * 68, -99, 0, 53, 14, 75)
                    iron.slab(s * 68, -109, 0, 61, 6, 85)
                }
            }
            trace(
                "Compression travels down the tower legs into the bearing plates.",
                v(-68, 98, 32),
                v(-68, 0, 32),
                v(-68, -110, 32),
            )
        }
        "golden_gate_piers" -> {
            piece(0) {
                iron.slab(0, 60, 0, 146, 18, 97)
                fasteners(55)
            }
            piece(1) {
                white.slab(0, 0, 0, 136, 102, 94)
                repeat(6) { steel.slab(0, it * 15 - 37, 0, 137, 1, 95) }
            }
            piece(2) {
                steel.slab(0, -66, 0, 200, 30, 134)
                iron.slab(0, -84, 0, 218, 6, 147)
            }
        }
        "golden_gate_anchors" -> {
            direction = axial
            spacing = 210f
            spacing = 195f
            piece(0) { bundle(true) }
            piece(1) {
                iron.slab(0, 0, 76, 208, 194, 18)
                bolts(12, 90, 85)
            }
            piece(2) {
                white.slab(0, 0, 110, 218, 206, 50)
                steel.slab(0, 0, 139, 230, 214, 8)
            }
            trace(
                "The strands fan out, transferring cable tension into the anchorage.",
                v(0, 58, -80),
                v(0, 94, 76),
                v(0, 110, 129),
            )
        }
        "golden_gate_deck", "golden_gate_truss", "golden_gate_truck" -> {
            piece(0) {
                when (kind) {
                    "golden_gate_deck" -> {
                        iron.slab(0, 34, 0, 216, 16, 92)
                        black.slab(0, 46, 0, 216, 8, 92)
                        repeat(7) { white.slab(it * 30 - 90, 51, 0, 16, 2, 3) }
                    }
                    "golden_gate_truck" -> {
                        black.rim(44, 27, -18, 18)
                        steel.rim(27, 8, -16, 16)
                        bolts(8, 17, 16)
                        layers.values.forEach { m -> m.vertices.replaceAll { it + v(0, -21, 57) } }
                        lift = Vec3.ZERO
                        spin = 1f
                        pivot = v(0, -21, 57)
                        offset = v(0, 0, 105)
                    }
                    else -> {
                        girder(0)
                        repeat(2) {
                            val s = 2 * it - 1
                            copper.slab(s * 44, 56, 0, 112, 12, 18, s * .70f)
                        }
                    }
                }
            }
            piece(1) {
                if (kind == "golden_gate_truss") {
                    iron.slab(0, 12, 39, 120, 78, 6)
                    offset = v(0, 0, 102)
                } else {
                    girder(0)
                }
            }
            piece(2) {
                if (kind == "golden_gate_truss") {
                    bolts(9, 32, 42)
                    offset = v(0, 0, 200)
                } else {
                    fasteners(17)
                    offset = v(0, 105, 0)
                }
            }
            if (kind == "golden_gate_truss") pieces[0].offset = Vec3.ZERO
            if (kind == "golden_gate_deck") pieces[0].offset = v(0, 54, 0)
        }
        "Wheel assembly" -> {
            direction = axial
            spacing = 210f
            piece(0) {
                black.rim(88, 58, -25, 25)
                repeat(42) {
                    val a = TURN * it / 42
                    val p = polar(89, a)
                    iron.slab(p.x, p.y, 0, 3, 6, 49, a)
                }
                spin = 1f
            }
            piece(1) {
                steel.rim(58, 50, -24, 24)
                iron.rim(29, 17, -15, 15)
                bolts(6, 23, 15, 2)
                repeat(6) {
                    val a = TURN * it / 6
                    val p = polar(38, a)
                    steel.slab(p.x, p.y, 0, 27, 10, 10, a)
                }
                spin = 1f
            }
            piece(2) { gold.rim(17, 8, -18, 18) }
            note = "The rim and tread turn around a supported axle."
            route = emptyList()
        }
        "Cross beam", "Floor beam", "Chord", "Chassis rail" -> {
            spacing = 55f
            piece(0) { copper.slab(0, 39, 0, 200, 8, 75) }
            piece(1) {
                iron.slab(0, 0, 0, 200, 70, 8)
                repeat(5) { copper.slab(it * 40 - 80, 0, 0, 4, 70, 70) }
            }
            piece(2) { copper.slab(0, -39, 0, 200, 8, 75) }
            piece(3) {
                fasteners(13)
                offset = v(0, 105, 0)
            }
            pieces[0].offset = v(0, 48, 0)
            pieces[1].offset = Vec3.ZERO
            pieces[2].offset = v(0, -48, 0)
        }
        "Concrete mass", "Footing" -> {
            direction = axial
            spacing = 210f
            piece(0) {
                val random = kotlin.random.Random(6)
                repeat(46) {
                    iron.bead(
                        v(random.nextInt(-79, 80), random.nextInt(-53, 54), random.nextInt(-18, 19)),
                        random.nextInt(6, 14),
                        7,
                    )
                }
            }
            piece(1) { glass.slab(0, 0, 0, 186, 136, 66) }
            piece(2) { steel.slab(0, -72, 0, 192, 8, 76) }
        }
        "Lower connection", "Bearing plate", "Anchor plate" -> {
            piece(0) { steel.slab(0, 4, 0, 197, 22, 75) }
            piece(1) {
                fasteners(-15)
                offset = v(0, 120, 0)
            }
            pieces[0].offset = Vec3.ZERO
            piece(2) { iron.slab(0, -16, 0, 200, 18, 80) }
        }
        else -> {
            piece(0) {
                copper.slab(0, 14, 0, 180, 6, 119)
                fasteners(-13)
            }
            piece(1) { steel.slab(0, 0, 0, 180, 22, 119) }
            piece(2) { iron.slab(0, -13, 0, 180, 4, 119) }
        }
    }
}
