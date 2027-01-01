package com.lennie.exploded.domain

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Metres, relative to the centre of the inspection pad. Each finish shares one draw batch. */
class FutureLab : RoomGeometry<FutureLab.Finish>() {
    enum class Finish(val hex: String) {
        SHELL("#DFE8F1"),
        ALLOY("#A5B6C7"),
        GRAPHITE("#394657"),
        INK("#121D2B"),
        FROST("#9BBACD"),
        GLASS("#7BADCD"),
        WHITE("#FCFDFF"),
        CYAN("#42E8FF"),
        DISPLAY("#116388"),
        FLOOR("#95A5B4"),
        PAD("#2E3945"),
    }

    private val white = Finish.SHELL
    private val metal = Finish.ALLOY
    private val dark = Finish.GRAPHITE
    private val black = Finish.INK
    private val neon = Finish.CYAN
    private val light = Finish.WHITE
    private fun shell() {
        // Concentric stepped ceiling with recessed diffusers and service joints.
        ring(Finish.FLOOR, 0f, 0f, 8f, 0f)
        ring(white, 7.9f, 3.82f, 0f, 3.82f)
        ring(Finish.FROST, 7.8f, 3.83f, 7.8f, -.01f)
        ring(white, 3.98f, 3.62f, 0f, 3.62f)
        for (r in listOf(.84f, 1.92f, 3.12f, 5.25f, 6.9f)) {
            val y = if (r < 4f) 3.61f else 3.81f
            ring(dark, r + .145f, y, r - .025f, y)
            ring(light, r + .125f, y - .008f, r, y - .008f)
        }
        repeat(16) { i ->
            val n = radial(turn * i / 16)
            block(metal, n * 2f + up * 3.618f, (up cross n) * .009f, up * .003f, n * 3.42f)
        }
        ring(white, 4.07f, 2.98f, 3.96f, 3.38f)
        ring(dark, 3.96f, 3.38f, 3.94f, 3.44f)
        ring(neon, 3.955f, 3.392f, 3.945f, 3.424f)
        ring(white, 3.94f, 3.44f, 3.6f, 3.62f)
        repeat(24) { i ->
            val a = turn * i / 24
            val n = radial(a)
            val t = up cross n
            val post = radial(a + turn / 48)
            fun rail(f: Finish, y: Float, h: Float, depth: Float) =
                block(f, n * 4f + up * y, t * 1.06f, up * h, n * depth)
            rail(if (i % 6 in 2..4) Finish.FROST else Finish.GLASS, 1.53f, 2.98f, .014f)
            rail(dark, .06f, .12f, .085f)
            rail(black, 3.02f, .075f, .12f)
            rail(metal, 2.95f, .055f, .09f)
            if (i % 6 !in 2..4) {
                rail(metal, 1.04f, .012f, .026f)
                rail(metal, 1.09f, .009f, .026f)
                rail(metal, 2.66f, .024f, .026f)
            }
            block(dark, post * 4.03f + up * 1.5f, (up cross post) * .055f, up * 3f, post * .085f)
            block(white, post * 7.62f + up * 1.9f, (up cross post) * .24f, up * 3.8f, post * .27f)
            if (i % 6 !in 2..4) {
                fun desk(f: Finish, y: Float, width: Float, h: Float, depth: Float, distance: Float) =
                    block(f, n * distance + up * y, t * width, up * h, n * depth)
                desk(dark, .45f, 1.22f, .9f, .62f, 6f)
                desk(white, .94f, 1.38f, .08f, .76f, 6f)
                desk(metal, .51f, .77f, .65f, .05f, 5.68f)
                desk(black, 1.22f, .06f, .48f, .08f, 6f)
                desk(black, 1.37f, .62f, .39f, .06f, 6f)
                desk(Finish.DISPLAY, 1.37f, .58f, .35f, .018f, 5.96f)
                repeat(4) { k -> desk(neon, 1.27f + k * .06f, .4f - k * .055f, .012f, .01f, 5.94f) }
                desk(light, 2.92f, 1.52f, .065f, .15f, 7.55f)
            }
        }
        ring(dark, 1.04f, .06f, 1.04f, 0f)
        ring(metal, 1.02f, .075f, 1.04f, .06f)
        ring(Finish.PAD, 0f, .075f, 1.02f, .075f)
        ring(neon, .846f, .077f, .863f, .077f)
        ring(metal, .96f, .077f, .964f, .077f)
    }

    private fun bench(x: Float) {
        val z = -.48f
        box(black, x, .09f, z, 1.47f, .18f, .61f)
        box(neon, x, .109f, z + .31f, 1.45f, .044f, .02f)
        box(dark, x, .5f, z, 1.57f, .76f, .7f)
        box(metal, x, .91f, z, 1.64f, .06f, .76f)
        box(white, x, .944f, z, 1.64f, .012f, .76f)
        for (col in -1..1) {
            val cx = x + col * .507f
            for (j in 0..3) {
                val cy = .233f + j * .181f
                box(black, cx, cy, z + .353f, .504f, .181f, .02f)
                box(dark, cx, cy, z + .367f, .49f, .17f, .02f)
                box(metal, cx, cy + .04f, z + .39f, .29f, .019f, .036f)
            }
        }
        val side = if (x < 0f) 1f else -1f
        val edge = x + side * .788f
        box(metal, edge, .51f, z, .016f, .71f, .65f)
        for (i in 0..9) box(black, edge + side * .01f, .6f + .018f * i, z, .008f, .009f, .39f)
        box(black, edge + side * .012f, .31f, z, .016f, .084f, .25f)
        box(neon, edge + side * .021f, .31f, z, .006f, .009f, .17f)
        val sx = x - .52f
        box(metal, sx, 1.065f, z, .48f, .23f, .3f)
        box(black, sx, 1.065f, z + .151f, .44f, .19f, .01f)
        box(Finish.DISPLAY, sx - .064f, 1.065f, z + .16f, .28f, .15f, .01f)
        repeat(26) { i ->
            box(neon, sx - .19f + .01f * i, 1.065f + .035f * sin(i * .62f), z + .17f, .009f, .018f, .01f)
        }
        repeat(3) { i ->
            val p = Vec3(sx + .15f, 1.005f + i * .06f, z + .15f)
            tube(white, p, p + front * .04f, .022f)
        }
        if (x < 0f) {
            val base = Vec3(x + .4f, .95f, z)
            tube(dark, base, base + up * .036f, .12f)
            tube(metal, base, base + up * .59f, .018f)
            box(dark, x + .14f, 1.55f, z, .58f, .045f, .085f)
            box(light, x + .14f, 1.523f, z, .54f, .012f, .066f)
        }
    }

    private fun manipulator() {
        val base = Vec3(2.71f, .95f, -.44f)
        val a = base + up * .31f
        val b = Vec3(2.99f, 1.72f, -.43f)
        val c = Vec3(2.54f, 2.13f, -.4f)
        val d = Vec3(1.9f, 1.89f, -.3f)
        val tip = Vec3(1.75f, 1.71f, -.25f)
        tube(black, base, base + up * .07f, .248f)
        tube(metal, base + up * .07f, base + up * .19f, .222f, .19f)
        tube(dark, base + up * .19f, a, .138f)
        for ((p, q) in listOf(a to b, b to c, c to d, d to tip)) {
            val r = if (p == d) .071f else .122f
            val axis = (q - p).normalized()
            tube(white, p, q, r, r * .73f)
            tube(metal, q - axis * .16f, q - axis * .13f, r * .92f)
            tube(black, q - axis * .12f, q - axis * .106f, r * .9f)
            tube(white, p - front * r, p + front * r, r * 1.1f)
            for (sign in listOf(-1f, 1f)) {
                val v = front * (r * sign)
                tube(dark, p + v, p + v * 1.16f, r * .94f)
                tube(metal, p + v * 1.16f, p + v * 1.23f, r * .69f)
                tube(black, p + v * 1.23f, p + v * 1.26f, r * .34f)
                repeat(6) { k ->
                    val t = turn * k / 6
                    val bolt = p + v * 1.16f + (right * cos(t) + up * sin(t)) * (r * .81f)
                    tube(white, bolt, bolt + v * .04f, .006f, sides = 6)
                }
            }
        }
        val axis = (tip - d).normalized()
        tube(dark, tip, tip + axis * .08f, .07f)
        tube(neon, tip + axis * .08f, tip + axis * .095f, .063f)
        for (side in listOf(-1f, 1f)) {
            val jaw = tip + axis * .095f + front * (.041f * side)
            tube(black, jaw, jaw + axis * .104f, .018f, .012f)
        }
        fun cable(t: Float) = Vec3(3.01f - .73f * t, 1.71f + .41f * t + .32f * sin(PI.toFloat() * t), -.51f)
        repeat(20) { i -> tube(black, cable(i / 20f), cable((i + 1) / 20f), .024f, sides = 8) }
    }

    init {
        shell()
        bench(-2.83f)
        bench(2.83f)
        manipulator()
    }
}
