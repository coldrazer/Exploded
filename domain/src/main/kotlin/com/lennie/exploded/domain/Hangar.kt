package com.lennie.exploded.domain

import com.lennie.exploded.domain.Hangar.Surface
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Origin at the turbine inspection mark, nose of the parked plane facing +Z. */
class Hangar : RoomGeometry<Surface>() {
    enum class Surface(val color: String) {
        DECK("#ACA69E"),
        STEEL("#747575"),
        IRON("#414246"),
        RIB("#9F978B"),
        GLASS("#D3EBFC"),
        LAMP("#FFF1C9"),
        RED("#CD3729"),
        YELLOW("#FFB829"),
        RUBBER("#222329"),
        CHROME("#CCD0D3"),
        PAINT("#F3F2F0"),
        CANOPY("#294358"),
        STRIPE("#24384C"),
        ROOF("#615F5A"),
        TREAD("#8E8577"),
    }
    private val steel = Surface.STEEL
    private val iron = Surface.IRON
    private val gold = Surface.YELLOW
    private val black = Surface.RUBBER
    private val silver = Surface.CHROME
    private val white = Surface.PAINT

    private fun beam(f: Surface, a: Vec3, b: Vec3, w: Float) {
        val axis = (b - a).normalized()
        val x = (axis cross if (abs(axis.z) < .9f) front else up).normalized()
        block(f, (a + b) * .5f, x * w, (axis cross x) * w, b - a)
    }

    private fun building() {
        box(Surface.DECK, 0f, -.06f, -7.5f, 30.2f, .12f, 39.2f)
        ring(gold, 1.35f, .003f, 1.4f, .003f)
        for (z in listOf(-27f, 12f)) {
            box(Surface.RIB, 0f, 6f, z, 30f, 12f, .15f)
            val sign = if (z > 0f) 1 else -1
            val inside = z - .15f * sign
            for (x in -15..15 step 3) {
                box(iron, x.toFloat(), 5.5f, inside, .14f, 11f, .22f)
            }
            for (h in listOf(.32f, 3f, 7f, 9f)) box(steel, 0f, h, inside, 30f, .13f, .19f)
            for (x in -12..12 step 3) {
                val frame = inside - .15f * sign
                for (k in 0..4) box(iron, x + 1.5f, 3.78f + .61f * k, frame, 3f, .045f, .05f)
                for (k in 1..3) box(iron, x + .75f * k, 5f, frame, .038f, 2.4f, .05f)
                val point = Vec3(x.toFloat(), .22f, frame)
                if (abs(x) > 4) {
                    beam(steel, point, point + Vec3(3f, 2.78f, 0f), .07f)
                    beam(steel, point + right * 3f, point + up * 2.78f, .07f)
                }
                if (x % 6 == 0) {
                    box(gold, x.toFloat(), 1.07f, frame, .23f, 2.14f, .25f)
                    for (i in 0..4) box(black, x.toFloat(), .36f + .33f * i, frame, .25f, .139f, .27f)
                }
                box(Surface.GLASS, x.toFloat() + 1.5f, 5f, inside, 2.78f, 2.41f, .07f)
            }
        }
        for (sign in listOf(-1f, 1f)) {
            val x = 15f * sign
            box(Surface.RIB, x, 4.1f, -7.5f, .18f, 8.2f, 39f)
            for (i in 0..12) {
                val z = -25.5f + i * 3f
                box(Surface.GLASS, x * .99f, 4.54f, z, .04f, 4.83f, 2.81f)
                box(iron, x * .985f, 4f, z - 1.5f, .21f, 8f, .16f)
                for (k in -1..1) box(steel, x * .986f, 4.54f, z + .72f * k, .06f, 4.84f, .04f)
            }
            for (j in 0..6) box(iron, x * .983f, 2.13f + j * .803f, -7.5f, .11f, .048f, 39f)
            box(steel, x * .981f, 2.05f, -7.5f, .24f, .13f, 39f)
        }
        for (side in listOf(-1f, 1f)) {
            for (i in -4..1) {
                val z = 6f * i + 1.5f
                val x = 14.1f * side
                box(steel, x, .54f, z, .78f, 1.08f, 2.32f)
                box(black, x, 1.12f, z, .89f, .085f, 2.41f)
                repeat(5) { k ->
                    box(silver, x - side * .404f, .25f + k * .17f, z, .03f, .022f, 2.14f)
                }
                val bottle = Vec3(x, .01f, z + 1.65f)
                tube(Surface.RED, bottle, bottle + up * 1.34f, .176f)
                tube(iron, bottle + up * 1.34f, bottle + up * 1.54f, .17f, .047f)
                tube(silver, bottle + up * .7f, bottle + up * .94f, .18f)
            }
        }
        for (j in 0..13) {
            val z = -27f + j * 3f
            fun roof(x: Float) = Vec3(x, 10.86f - x * x * .014f, z)
            for (i in -6 until 6) {
                val a = roof(2.5f * i)
                val b = roof(2.5f * (i + 1))
                val c = roof(2.5f * i + 1.25f) - up * .72f
                beam(steel, a, b, .14f)
                beam(iron, a - up * .72f, b - up * .72f, .12f)
                beam(steel, a, c, .067f)
                beam(steel, c, b, .067f)
                if (j == 13) continue
                val lift = up * .055f
                val skylight = i in listOf(-4, -1, 0, 3) && j % 3 != 0
                val f = if (skylight) Surface.GLASS else Surface.ROOF
                mesh(f).quad(a + lift, b + lift, b + lift + front * 3f, a + lift + front * 3f)
                box(iron, a.x, a.y, z + 1.5f, .09f, .12f, 3f)
                if (skylight) {
                    beam(steel, a + front * 1.5f, b + front * 1.5f, .055f)
                    box(iron, c.x, c.y + .65f, z + 1.5f, .05f, .09f, 3f)
                }
            }
            if (j > 0 && j % 2 == 0) {
                for (x in listOf(-9f, 0f, 9f)) {
                    val a = roof(x) - up * .69f
                    val b = a - up * .68f
                    tube(iron, a, b, .025f, sides = 6)
                    tube(steel, b, b - up * .19f, .08f, .32f)
                    tube(Surface.LAMP, b - up * .19f, b - up * .23f, .292f)
                }
            }
        }
    }

    private fun wheel(p: Vec3, r: Float, axis: Vec3 = right) {
        val side = axis * (r * .34f)
        tube(black, p - side, p + side, r, sides = 24)
        tube(iron, p - side * 1.04f, p + side * 1.04f, r * .67f)
        tube(silver, p - side * 1.09f, p + side * 1.09f, r * .53f)
        tube(steel, p - side * 1.13f, p + side * 1.13f, r * .33f)
        tube(black, p - side * 1.17f, p + side * 1.17f, r * .16f)
    }

    private fun aircraft() {
        val x = 5.45f
        val y = 3.02f
        fun center(z: Float) = Vec3(x, y, z)
        // Profile stations are (longitudinal position, radius, vertical centre adjustment).
        val stations = listOf(
            Vec3(-25f, .095f, 1.2f), Vec3(-22f, .94f, .55f), Vec3(-19f, 1.55f, .08f),
            Vec3(-17f, 1.64f, 0f), Vec3(-7.2f, 1.64f, 0f), Vec3(-5.75f, 1.62f, -.02f),
            Vec3(-5.06f, 1.54f, -.075f), Vec3(-4.53f, 1.4f, -.16f),
            Vec3(-4.02f, 1.16f, -.27f), Vec3(-3.61f, .88f, -.36f),
            Vec3(-3.27f, .52f, -.43f), Vec3(-3.07f, .22f, -.47f), Vec3(-3.03f, 0f, -.47f),
        )
        fun skin(s: Vec3, angle: Float, gap: Float = 0f) =
            center(s.x) + up * s.z + (up * cos(angle) + right * sin(angle)) * (s.y + gap)
        for ((a, b) in stations.zipWithNext()) {
            for (i in 0 until 64) {
                val u = turn * i / 64
                val v = turn * (i + 1) / 64
                mesh(white).quad(skin(b, u), skin(b, v), skin(a, v), skin(a, u))
            }
            if (b.x > -3.6f || a.x < -19f) continue
            for (sign in listOf(-1f, 1f)) {
                for ((angle, mat) in listOf(1.83f to Surface.STRIPE, 1.89f to gold)) {
                    val u = angle * sign
                    val v = (angle + .042f) * sign
                    val p = if (sign > 0) a else b
                    val q = if (sign > 0) b else a
                    mesh(mat).quad(skin(p, u, .016f), skin(p, v, .016f), skin(q, v, .016f), skin(q, u, .016f))
                }
            }
        }
        for (sign in listOf(-1f, 1f)) {
            fun panel(a: Vec3, b: Vec3, t: Float, w: Float) {
                val p = if (sign > 0) a else b
                val q = if (sign > 0) b else a
                fun pane(f: Surface, u: Float, v: Float, offset: Float) {
                    mesh(f).quad(
                        skin(p, sign * u, offset),
                        skin(p, sign * v, offset),
                        skin(q, sign * v, offset),
                        skin(q, sign * u, offset),
                    )
                }
                pane(steel, t - .02f, t + w + .02f, .055f)
                pane(Surface.CANOPY, t, t + w, .075f)
            }
            for (i in 0..2) {
                for (k in 6..7) panel(stations[k], stations[k + 1], .035f + .372f * i, .32f)
            }
            panel(stations[5], stations[6], .86f, .31f)
            repeat(20) { i ->
                val z = -7.76f - .488f * i
                val p = center(z) + right * (sign * 1.585f) + up * .45f
                tube(steel, p, p + right * (.027f * sign), .154f)
                tube(Surface.CANOPY, p, p + right * (.032f * sign), .125f)
            }
            for (a in listOf(1.02f, 2.256f)) {
                fun rim(z: Float) = skin(Vec3(z, 1.64f, 0f), sign * a, .019f)
                beam(steel, rim(-6.24f), rim(-7.23f), .017f)
            }
            val handle = center(-6.77f) + right * (sign * 1.65f)
            beam(steel, handle, handle + front * .23f, .037f)
            for (z in listOf(-6.24f, -7.23f)) {
                for (i in 0..11) {
                    fun point(j: Int) = skin(Vec3(z, 1.64f, 0f), (1.02f + .103f * j) * sign, .013f)
                    beam(steel, point(i), point(i + 1), .018f)
                }
            }
            val wing = Vec3(x + sign * 4.7f, 2.46f, -14.45f)
            block(white, wing, Vec3(9.3f, sign, -4f * sign), up * .31f, front * 2.7f)
            block(silver, wing + front * 1.36f, Vec3(9.3f, sign, -4f * sign), up * .22f, front * .15f)
            val nacelle = Vec3(x + sign * 4.35f, 1.59f, -11.2f)
            box(steel, nacelle.x, 2.45f, -12.95f, .29f, .92f, 1.58f)
            tube(white, nacelle, nacelle - front * 2.75f, .96f, .71f, 32)
            tube(silver, nacelle, nacelle + front * .13f, .966f, sides = 32)
            tube(black, nacelle, nacelle + front * .15f, .87f, sides = 32)
            for (i in 0 until 22) {
                fun blade(n: Float) = (right * cos(n) + up * sin(n))
                val p = nacelle + front * .17f
                val t = turn * i / 22
                beam(steel, p + blade(t) * .17f, p + blade(t + .28f) * .84f, .065f)
            }
            tube(iron, nacelle + front * .2f, nacelle + front * .52f, .22f, .043f)
            val leg = Vec3(x + sign * 2.16f, .56f, -13.6f)
            tube(steel, leg, leg + up * 1.86f, .133f)
            for (dx in listOf(-.23f, .23f)) wheel(leg + right * dx, .56f)
        }
        for (sign in listOf(-1f, 1f)) {
            val point = center(-4.17f) + right * (sign * 1.114f) - up * .73f
            beam(silver, point, point + front * .22f - up * .03f, .036f)
        }
        val gear = Vec3(x, .398f, -5.68f)
        tube(iron, gear, gear + up * .58f, .105f)
        tube(silver, gear + up * .55f, gear + up * 1.22f, .087f)
        tube(steel, gear + up * .18f, gear + up * 1.33f - front * .84f, .061f)
        tube(silver, gear - right * .48f, gear + right * .48f, .068f)
        for (sign in listOf(-1f, 1f)) {
            val brace = gear + right * (sign * .16f)
            beam(silver, brace + up * .57f, brace + up * 1.09f - front * .46f, .074f)
            wheel(gear + right * (.18f * sign), .397f)
            box(gold, x, .06f, gear.z + sign * .36f, .77f, .12f, .16f)
        }
        for (side in listOf(-1f, 1f)) {
            val offset = right * (.12f * side)
            mesh(Surface.STRIPE).quad(
                center(-24.7f) + offset,
                center(-19f) + offset,
                center(-22.9f) + up * 5.88f + offset,
                center(-24.6f) + up * 5.88f + offset,
            )
            block(
                white,
                center(-22.2f) + up * 1.2f + right * (side * 2.4f),
                Vec3(5f, side * .56f, -side * 2f),
                up * .19f,
                front * 1.47f,
            )
            beam(gold, center(-24.6f) + up * 5.88f + offset, center(-22.9f) + up * 5.88f + offset, .076f)
        }
        for (k in listOf(4, 9)) {
            val s = stations[k]
            for (j in 0 until 64) {
                beam(steel, skin(s, turn * j / 64, .004f), skin(s, turn * (j + 1) / 64, .004f), .008f)
            }
        }
    }

    private fun stairs() {
        val x = 3.12f
        val z = -3.42f
        for (i in 0..10) {
            val height = .17f + i * .175f
            box(gold, x, height, z - i * .25f, 1.03f, .07f, .258f)
            box(Surface.TREAD, x, height + .04f, z - i * .25f, .93f, .015f, .217f)
        }
        box(gold, x, 1.92f, z - 3.01f, 1.14f, .095f, .8f)
        for (sign in listOf(-1f, 1f)) {
            val p = Vec3(x + .51f * sign, .168f, z)
            val q = p - front * 2.5f + up * 1.75f
            val r = q - front * .87f
            beam(gold, p, q, .1f)
            beam(gold, p, p - front * 3.37f, .071f)
            beam(gold, r, p - front * 3.37f, .073f)
            beam(gold, q, p - front * 2.5f, .073f)
            for (t in listOf(0f, .5f, 1f)) {
                val b = Vec3.lerp(p, q, t)
                tube(gold, b, b + up * .9f, .029f)
            }
            tube(gold, r, r + up * .9f, .029f)
            for (h in listOf(.44f, .9f)) {
                tube(gold, p + up * h, q + up * h, .03f)
                tube(gold, q + up * h, r + up * h, .03f)
            }
            for (offset in listOf(.19f, 3.25f)) wheel(p - up * .072f - front * offset, .096f)
        }
    }

    private fun toolCart() {
        val x = -3.27f
        val z = -1.46f
        box(Surface.RED, x, .575f, z, 1.23f, .82f, .59f)
        box(black, x, 1.005f, z, 1.28f, .065f, .63f)
        for (i in 0..5) {
            val y = .249f + i * .13f
            box(iron, x, y, z + .298f, 1.16f, .13f, .014f)
            box(Surface.RED, x, y, z + .311f, 1.13f, .115f, .02f)
            box(silver, x, y + .037f, z + .338f, 1.06f, .021f, .04f)
        }
        for (sign in listOf(-1f, 1f)) {
            for (s in listOf(-1f, 1f)) {
                val p = Vec3(x + sign * .524f, .081f, z + s * .228f)
                wheel(p, .081f, front)
                tube(steel, p, p + up * .11f, .037f)
            }
            box(silver, x + sign * .62f, .87f, z, .17f, .034f, .43f)
        }
        repeat(5) { i ->
            val p = Vec3(x - .46f + i * .13f, 1.035f, z - .08f)
            val h = .16f + (i % 3) * .053f
            tube(if (i % 2 == 0) silver else Surface.RED, p, p + up * h, .049f)
            tube(black, p + up * h, p + up * (h + .036f), .035f)
        }
        for (i in 0..4) {
            val p = Vec3(x + .16f + i * .078f, 1.15f, z)
            tube(silver, p, p + up * .25f, .013f)
            tube(if (i % 2 == 0) black else Surface.RED, p + up * .19f, p + up * .33f, .029f)
        }
        box(iron, x + .32f, 1.12f, z, .39f, .17f, .27f)
        box(silver, x + .32f, 1.18f, z, .402f, .015f, .28f)
    }

    init {
        building()
        aircraft()
        stairs()
        toolCart()
    }
}
