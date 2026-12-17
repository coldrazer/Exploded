package com.lennie.exploded.domain

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** One indexed mesh per rotating component, with hard edges between machined faces. */
class PartMesh {
    val vertices = mutableListOf<Vec3>()
    val normals = mutableListOf<Vec3>()
    val indices = mutableListOf<Int>()

    private fun triangle(a: Vec3, b: Vec3, c: Vec3) {
        val n = ((b - a) cross (c - a)).normalized()
        if (n == Vec3.ZERO) return
        val start = vertices.size
        vertices.add(a)
        vertices.add(b)
        vertices.add(c)
        repeat(3) {
            normals.add(n)
            indices.add(start + it)
        }
    }

    internal fun quad(a: Vec3, b: Vec3, c: Vec3, d: Vec3) {
        triangle(a, b, c)
        triangle(c, d, a)
    }

    private fun point(r: Float, y: Float, angle: Float) = Vec3(r * cos(angle), y, r * sin(angle))

    // A closed cross section in radius/height order, starting at the inside bottom.
    private fun turn(vararg profile: Pair<Float, Float>) {
        repeat(48) { i ->
            val a = TAU * i / 48
            val b = TAU * (i + 1) / 48
            for (j in profile.indices) {
                val (r, y) = profile[j]
                val (s, z) = profile[(j + 1) % profile.size]
                quad(point(r, y, a), point(s, z, a), point(s, z, b), point(r, y, b))
            }
        }
    }

    /** A closed tooth or vane between two rings. Twist is specified at the tip. */
    private fun vanes(
        count: Int,
        hub: Float,
        tip: Float,
        half: Float,
        swept: Boolean,
        offset: Float = 0f,
        phase: Float = 0f,
    ) {
        val pitch = TAU / count
        repeat(count) { i ->
            fun ring(r: Float, outer: Boolean): List<Vec3> {
                val a = pitch * (i + phase + if (swept && outer) 0.58f else 0f)
                val w = pitch * if (swept) 0.36f else if (outer) 0.18f else 0.3f
                val tilt = if (swept) half * (if (outer) 0.4f else 0.8f) else 0f
                val h = if (swept) half * 0.13f else half
                return listOf(
                    point(r, offset - h - tilt, a - w),
                    point(r, offset + h - tilt, a - w),
                    point(r, offset + h + tilt, a + w),
                    point(r, offset - h + tilt, a + w),
                )
            }
            val base = ring(hub, false)
            val end = ring(tip, true)
            quad(end[0], end[1], end[2], end[3])
            quad(base[3], base[2], base[1], base[0])
            repeat(4) { j ->
                val k = (j + 1) % 4
                quad(base[j], base[k], end[k], end[j])
            }
        }
    }

    /** Rectangular solids are batched by finish, including printed traces, notes and page ink. */
    fun box(x: Float, y: Float, z: Float, width: Float, height: Float, depth: Float, angle: Float = 0f) {
        fun v(i: Int, j: Int, k: Int): Vec3 {
            val a = i * width / 2
            val b = j * height / 2
            return Vec3(x + a * cos(angle) - b * sin(angle), y + a * sin(angle) + b * cos(angle), z + k * depth / 2)
        }
        val a = v(-1, -1, 1)
        val b = v(1, -1, 1)
        val c = v(1, 1, 1)
        val d = v(-1, 1, 1)
        val e = v(-1, -1, -1)
        val f = v(1, -1, -1)
        val g = v(1, 1, -1)
        val h = v(-1, 1, -1)
        quad(a, b, c, d)
        quad(h, g, f, e)
        quad(b, f, g, c)
        quad(d, h, e, a)
        quad(c, g, h, d)
        quad(e, f, b, a)
    }

    companion object {
        private const val TAU = (2.0 * PI).toFloat()

        fun build(model: String, part: Part): PartMesh = PartMesh().apply {
            val p = part.params
            val r = requireNotNull(p.radius)
            val h = requireNotNull(p.height ?: p.thickness) / 2
            val jet = model == "jet_engine"
            when {
                part.primitive == Primitive.CONE -> turn(0f to -h, r to -h, 0f to h)
                jet && part.id == "shaft" -> {
                    turn(0f to -h, r * .64f to -h, r * .64f to h, 0f to h)
                    turn(.68f * r to -.48f * h, r to -.48f * h, r to .51f * h, .68f * r to .51f * h)
                    for (i in listOf(-.83f, -.46f, .49f, .85f)) {
                        val y = i * h
                        turn(
                            .61f * r to y - .005f,
                            1.35f * r to y - .005f,
                            1.35f * r to y + .005f,
                            .61f * r to y + .005f,
                        )
                    }
                }
                jet && part.id == "nacelle" -> {
                    turn(r * 0.94f to -h, r to -h, r to h, r * 0.94f to h)
                    for (y in listOf(-0.96f, -0.45f, 0.45f, 0.96f)) {
                        turn(
                            r to (y - 0.03f) * h,
                            r * 1.035f to (y - 0.03f) * h,
                            r * 1.035f to (y + 0.03f) * h,
                            r to (y + 0.03f) * h,
                        )
                    }
                }
                (model == "computer" && part.id == "fan") ||
                    (jet && part.id in setOf("fan", "lp_compressor", "hp_compressor", "hp_turbine", "lp_turbine")) ||
                    (model == "centrifugal_pump" && part.id == "impeller") -> {
                    val hub = r * if (part.id == "fan") 0.35f else 0.55f
                    turn(0f to -h, hub to -h, hub to h, 0f to h)
                    // Stagger successive blade rows while retaining one draw call per rotor.
                    val rows = when (part.id) {
                        "lp_compressor" -> 3
                        "hp_compressor" -> 5
                        "lp_turbine" -> 2
                        else -> 1
                    }
                    repeat(rows) { i ->
                        val center = (2 * i + 1 - rows) * h / rows
                        val radius = r * (1f - .12f * i / rows)
                        vanes(p.teeth ?: 18 + i * 2, hub * .97f, radius, h / rows, true, center, i * .45f)
                    }
                    if (jet) {
                        for (side in listOf(-1f, 1f)) {
                            val y = side * h
                            val lip = h * .065f
                            turn(
                                hub * .72f to y - lip,
                                hub * .92f to y - lip,
                                hub * .92f to y + lip,
                                hub * .72f to y + lip,
                            )
                        }
                    }
                }
                part.primitive == Primitive.GEAR -> {
                    val hub = r - requireNotNull(p.toothDepth)
                    turn(0f to -h, hub to -h, hub to h, 0f to h)
                    vanes(requireNotNull(p.teeth), hub * 0.99f, r, h, false)
                }
                else -> {
                    val bevel = minOf(r, h) * 0.08f
                    turn(0f to -h, r - bevel to -h, r to -h + bevel, r to h - bevel, r - bevel to h, 0f to h)
                }
            }
        }
    }
}
