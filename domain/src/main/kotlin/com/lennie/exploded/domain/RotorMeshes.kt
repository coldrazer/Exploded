package com.lennie.exploded.domain

import kotlin.math.roundToInt

/** Extra finishes and swept airfoils for the two featured rotating machines. */
object RotorMeshes {
    fun layers(model: String, part: Part): Map<ColorToken, PartMesh> {
        val p = Piece()
        val radius = ((part.params.radius ?: .07f) * 1000).roundToInt()
        val half = (((part.params.height ?: part.params.thickness) ?: .08f) * 500).roundToInt()
        var base = false
        with(p) {
            when (part.id) {
                "combustor" -> {
                    iron.rim(72, 67, -36, 36)
                    copper.rim(48, 44, -35, 35)
                    for (z in listOf(-38, 32)) gold.rim(74, 44, z, z + 6)
                    for (z in listOf(-23, 0, 23)) repeat(32) { i ->
                        val a = TURN * (i + z * .01f) / 32
                        black.pipe(polar(71, a, z), polar(73, a, z), 4, n = 8)
                    }
                    repeat(16) { i ->
                        val a = TURN * i / 16
                        steel.pipe(polar(58, a, 38), polar(58, a, 42), 7, 3, 12)
                    }
                }
                "nacelle" -> {
                    base = true
                    steel.rim(111, 103, 200, 210)
                    iron.rim(112, 104, -210, -202)
                    for (z in listOf(-199, -94, 94, 196)) steel.rim(113, 109, z, z + 3)
                    repeat(12) { i ->
                        val a = TURN * i / 12
                        iron.pipe(polar(110, a, -202), polar(110, a, 200), 1, n = 6)
                        gold.pipe(polar(111, a, 154), polar(114, a, 154), 2, n = 8)
                    }
                }
                "shaft" -> {
                    base = true
                    for (z in listOf(-170, -92, 95, 166)) gold.rim(17, 12, z - 4, z + 4)
                    repeat(12) { i ->
                        val a = TURN * i / 12
                        iron.pipe(polar(8, a, -190), polar(8, a, -140), 1, n = 6)
                    }
                }
                "spinner", "exhaust_cone" -> {
                    base = true
                    iron.rim(radius + 1, radius - 4, -half, -half + 3)
                    if (part.id == "spinner") {
                        repeat(38) { i ->
                            val t = i / 38f
                            white.bead(polar(radius * (1 - t) * .82, i * TURN / 32, half * (1.64 * t - .64)), 1.45, 6)
                        }
                    } else {
                        copper.rim(radius - 5, radius - 10, -half + 6, -half + 10)
                    }
                }
                else -> {
                    val count = when (part.id) {
                        "lp_compressor" -> 3
                        "hp_compressor" -> 5
                        "lp_turbine" -> 2
                        else -> 1
                    }
                    val hub = if (part.id == "fan") radius * 35 / 100 else radius * 55 / 100
                    val bore = if (model == "computer") 0 else minOf(13, hub - 5)
                    iron.rim(hub, bore, -half, half)
                    for (z in listOf(-half, half - 2)) gold.rim(hub - 1, hub - 4, z, z + 2)
                    repeat(count) { row ->
                        val mid = (count - 1 - 2 * row) * half / count
                        val mesh = if (row % 2 == 0) steel else iron
                        val start = mesh.vertices.size
                        val n = if (model == "computer") 9 else part.params.teeth ?: (22 + row * 4)
                        mesh.blades(n, hub, radius - row * 2, mid)
                        val depth = half.toFloat() / count / 14
                        for (j in start until mesh.vertices.size) {
                            val pt = mesh.vertices[j]
                            mesh.vertices[j] = pt.copy(z = mid + (pt.z - mid) * depth)
                            val normal = mesh.normals[j]
                            mesh.normals[j] = normal.copy(z = normal.z / depth).normalized()
                        }
                        copper.rim(hub + 1, hub, mid - 2, mid + 2)
                    }
                    bolts(12, hub - 6, half, 2)
                }
            }
        }
        // Scene primitives use the local Y axis, the machine shop uses Z.
        fun rotate(p: Vec3) = Vec3(p.x, p.z, -p.y)
        p.layers.values.forEach { mesh ->
            mesh.vertices.replaceAll { rotate(it) * .001f }
            mesh.normals.replaceAll(::rotate)
        }
        if (base) p.layers[part.colorToken] = PartMesh.build(model, part)
        return p.layers.filterValues { it.vertices.isNotEmpty() }
    }
}
