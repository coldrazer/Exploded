package com.lennie.exploded.domain

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal val TURN = 2f * PI.toFloat()
internal fun v(x: Number, y: Number, z: Number) = Vec3(x.toFloat(), y.toFloat(), z.toFloat())
internal fun polar(r: Number, a: Float, z: Number = 0) = v(r.toFloat() * cos(a), r.toFloat() * sin(a), z)
internal val axial = v(0, 0, 1)
internal val across = v(1, 0, 0)
internal val up = v(0, 1, 0)

/** Geometry uses one shared drafting frame, in millimetres. Each finish becomes one draw call. */
internal class Piece {
    val layers = mutableMapOf<ColorToken, PartMesh>()
    private fun layer(c: ColorToken) = layers.getOrPut(c) { PartMesh() }
    val steel get() = layer(ColorToken.METAL)
    val iron get() = layer(ColorToken.DARK_METAL)
    val gold get() = layer(ColorToken.BRASS)
    val copper get() = layer(ColorToken.COPPER)
    val black get() = layer(ColorToken.RUBBER)
    val white get() = layer(ColorToken.CERAMIC)
    val hot get() = layer(ColorToken.ACCENT)
    val glass get() = layer(ColorToken.GLASS)
    var spin = 0f
    var pivot = Vec3.ZERO
    var axis = axial
    var lift = Vec3.ZERO
    var offset: Vec3? = null

    fun PartMesh.slab(x: Number, y: Number, z: Number, w: Number, h: Number, d: Number, a: Float = 0f) =
        box(x.toFloat(), y.toFloat(), z.toFloat(), w.toFloat(), h.toFloat(), d.toFloat(), a)

    fun PartMesh.pipe(a: Vec3, b: Vec3, r: Number, bore: Number = 0, n: Int = 32) {
        val dir = (b - a).normalized()
        val u = (dir cross if (kotlin.math.abs(dir.y) < .9f) up else axial).normalized()
        val w = dir cross u
        fun normal(i: Int): Vec3 {
            val f = TURN * i / n
            return u * cos(f) + w * sin(f)
        }
        val inner = bore.toFloat()
        val outer = r.toFloat()
        repeat(n) { i ->
            val l = normal(i)
            val h = normal(i + 1)
            val p = l * outer
            val q = h * outer
            val m = l * inner
            val t = h * inner
            val start = normals.size
            quad(a + p, a + q, b + q, b + p)
            if (n > 8 && normals.size == start + 6) {
                normals[start] = l
                normals[start + 1] = h
                normals[start + 2] = h
                normals[start + 3] = h
                normals[start + 4] = l
                normals[start + 5] = l
            }
            if (inner > 0) quad(a + t, a + m, b + m, b + t)
            quad(b + p, b + q, b + t, b + m)
            quad(a + q, a + p, a + m, a + t)
        }
    }
    fun PartMesh.rim(r: Number, inner: Number, z0: Number, z1: Number, n: Int = 48) =
        pipe(v(0, 0, z0), v(0, 0, z1), r, inner, n)

    fun PartMesh.bead(point: Vec3, r: Number, n: Int = 12) {
        fun at(i: Int, j: Int): Vec3 {
            val lat = TURN * (j / 12f - .25f)
            return point + polar(r.toFloat() * cos(lat), TURN * i / n, r.toFloat() * sin(lat))
        }
        repeat(n) { i -> repeat(6) { j -> quad(at(i, j), at(i + 1, j), at(i + 1, j + 1), at(i, j + 1)) } }
    }
    fun PartMesh.wind(radius: Number, z0: Int, z1: Int, turns: Int, wire: Number, phase: Float = 0f) {
        val steps = turns * 18
        fun at(i: Int) = polar(radius, phase + TURN * i / 18, z0 + (z1 - z0) * i.toFloat() / steps)
        repeat(steps) { pipe(at(it), at(it + 1), wire, n = 6) }
    }
    fun bolts(count: Int, r: Number, z: Int, bolt: Int = 3) {
        repeat(count) {
            val p = polar(r, TURN * it / count, z)
            iron.pipe(p, p + axial * 2f, bolt + 1, n = 10)
            steel.pipe(p + axial * 2f, p + axial * 5f, bolt, n = 6)
            black.pipe(p + axial * 5f, p + axial * 5.3f, bolt * .48f, n = 6)
        }
    }

    fun PartMesh.blades(count: Int, hub: Int, tip: Int, z: Int, sweep: Float = 1f) {
        repeat(count) { k ->
            fun section(j: Int, side: Int, face: Int): Vec3 {
                val t = j / 7f
                val angle = TURN * (k + sweep * (.58f * t * t + side * .34f)) / count
                return polar(
                    hub + (tip - hub) * t,
                    angle,
                    z + side * (11 - 6 * t) * sweep + face * 1.35f + 3 * sin(t * TURN * .5f),
                )
            }
            repeat(7) { i ->
                val a = section(i, -1, 1)
                val b = section(i + 1, -1, 1)
                val c = section(i + 1, 1, 1)
                val d = section(i, 1, 1)
                val e = section(i, -1, -1)
                val f = section(i + 1, -1, -1)
                val g = section(i + 1, 1, -1)
                val h = section(i, 1, -1)
                if (sweep > 0) {
                    quad(a, b, c, d)
                    quad(h, g, f, e)
                    quad(e, f, b, a)
                    quad(d, c, g, h)
                    if (i == 6) quad(b, f, g, c)
                } else {
                    quad(d, c, b, a)
                    quad(e, f, g, h)
                    quad(a, b, f, e)
                    quad(h, g, c, d)
                    if (i == 6) quad(c, g, f, b)
                }
            }
        }
    }
}
