package com.lennie.exploded.domain

import com.lennie.exploded.domain.BayPier.Surface
import kotlin.random.Random

/** Observation pier. Origin is on the deck at the centre of the stone display. */
class BayPier : RoomGeometry<Surface>() {
    enum class Surface(val color: String) {
        TIMBER("#BA8460"),
        STONE("#C0AC9A"),
        STEEL("#59606B"),
        BRASS("#E0AD6B"),
        SILVER("#D6CBD0"),
        LENS("#152135"),
        LIGHT("#FFDF96"),
        WOOD("#A46037"),
        LEAF("#788139"),
        SAGE("#444E26"),
        FLOWER("#BC80A9"),
        SAIL("#FFEACD"),
    }

    private val random = Random(1937)
    private val metal = Surface.STEEL
    private val silver = Surface.SILVER
    private val stone = Surface.STONE

    private fun railing(origin: Vec3, axis: Vec3, spans: Int) {
        val end = origin + axis * (1.7f * spans)
        tube(metal, origin + up * 1.07f, end + up * 1.07f, .043f)
        for (j in 1..6) tube(silver, origin + up * (.15f * j), end + up * (.15f * j), .009f, sides = 6)
        for (i in 0 until spans) {
            val p = origin + axis * (1.7f * i)
            box(metal, p.x, .53f, p.z, .105f, 1.06f, .105f)
            box(metal, p.x, .04f, p.z, .19f, .08f, .19f)
            box(Surface.BRASS, p.x, 1f, p.z, .115f, .025f, .115f)
            if (i % 2 == 1) {
                box(Surface.LENS, p.x, .54f, p.z, .146f, .55f, .146f)
                box(Surface.LIGHT, p.x, .54f, p.z, .151f, .45f, .151f)
                for (x in listOf(-.071f, .071f)) {
                    for (z in listOf(-.071f, .071f)) box(metal, p.x + x, .54f, p.z + z, .031f, .5f, .031f)
                }
            }
        }
    }

    private fun viewer() {
        val foot = Vec3(3.18f, 0f, -2.45f)
        fun post(f: Surface, a: Float, b: Float, radius: Float) = tube(f, foot + up * a, foot + up * b, radius)
        post(metal, 0f, .05f, .24f)
        post(silver, .05f, .09f, .17f)
        post(metal, .09f, 1.13f, .094f)
        post(silver, 1f, 1.14f, .12f)
        post(Surface.BRASS, 1.14f, 1.18f, .09f)
        repeat(8) {
            val bolt = foot + radial(turn * it / 8) * .2f
            tube(silver, bolt, bolt + up * .07f, .015f, sides = 6)
        }
        val aim = Vec3(.48f, .06f, -.875f).normalized()
        val side = (aim cross up).normalized()
        val head = foot + up * 1.51f
        for (s in listOf(-1f, 1f)) {
            val arm = side * (.205f * s)
            val joint = head + arm
            val elbow = foot + up * 1.26f + arm
            tube(metal, foot + up * 1.14f, elbow, .046f)
            tube(metal, elbow, joint, .045f)
            tube(silver, head, joint + arm * .25f, .061f)
            tube(Surface.BRASS, joint, joint + arm * .31f, .032f)
            val p = head + side * (.082f * s)
            tube(silver, p - aim * .18f, p + aim * .21f, .075f, .105f, 24)
            for (end in listOf(-1f, 1f)) {
                val a = p + aim * (.192f * end)
                val b = a + aim * (.064f * end)
                val r = if (end > 0) .108f else .07f
                tube(metal, a, b, r)
                tube(Surface.BRASS, b, b + aim * (.008f * end), r * .86f)
                tube(Surface.LENS, b, b + aim * (.012f * end), r * .74f)
            }
        }
    }

    private fun garden(sign: Float) {
        val x = sign * 4.47f
        val z = sign * 1.63f
        box(stone, x, .31f, z, 1f, .62f, 3.3f)
        box(Surface.SAGE, x, .62f, z, .89f, .04f, 3.17f)
        box(stone, sign * 3.69f, .21f, z, .5f, .42f, 2.62f)
        repeat(5) { i ->
            box(Surface.WOOD, sign * (3.46f + .11f * i), .45f, z, .098f, .06f, 2.72f)
        }
        repeat(280) { i ->
            val p = Vec3(x + random.nextFloat() * .8f - .4f, .64f, z + random.nextFloat() * 3f - 1.5f)
            val d = radial(random.nextFloat() * turn)
            val tip = p + up * (.12f + random.nextFloat() * .46f) + d * .2f
            val w = (d cross up) * .064f
            mesh(if (i % 2 == 0) Surface.LEAF else Surface.SAGE).quad(p, p + w + up * .1f, tip, p - w + up * .1f)
            if (i % 10 == 0) tube(Surface.FLOWER, tip, tip + up * .14f, .023f, .005f, 5)
        }
        val trunk = Vec3(x, 0f, z)
        tube(Surface.WOOD, trunk, trunk + up * 3.3f, .145f, .06f)
        repeat(11) { j ->
            val tip = trunk + radial(turn * j / 11) * (1f + random.nextFloat()) + up * (3f + random.nextFloat())
            tube(Surface.WOOD, trunk + up * 2.23f, tip, .075f, .016f, 7)
            repeat(110) {
                val p = tip + radial(random.nextFloat() * turn) * random.nextFloat() + up * random.nextFloat() * .66f
                val v = radial(random.nextFloat() * turn) * .22f
                val w = (v cross up) * .6f
                mesh(if (it % 3 == 0) Surface.LEAF else Surface.SAGE).quad(p - v, p + w, p + v + up * .13f, p - w)
            }
        }
    }

    private fun yacht(p: Vec3) {
        tube(metal, p - right * 2f, p + right * 2f, .48f, .16f)
        tube(Surface.SAIL, p, p + up * 5f, .037f)
        for (side in listOf(-1f, 1f)) {
            val a = p + up * .63f
            mesh(
                Surface.SAIL,
            ).quad(a, a + right * (1.8f * side), a + up * 1.5f + right * side + front * .36f, a + up * 4.2f)
        }
    }

    init {
        box(Surface.TIMBER, 0f, -.13f, 0f, 10.4f, .26f, 8.7f)
        box(metal, 0f, .055f, 0f, 2.53f, .11f, .97f)
        box(stone, 0f, .5f, 0f, 2.72f, .84f, 1.12f)
        box(Surface.BRASS, 0f, .925f, 0f, 2.68f, .01f, 1.08f)
        box(stone, 0f, .96f, 0f, 2.76f, .06f, 1.16f)
        for (s in listOf(-1f, 1f)) {
            railing(Vec3(-5.1f * s, 0f, -4.25f * s), right * s, 6)
            railing(Vec3(5.1f * s, 0f, -4.25f * s), front * s, 5)
            garden(s)
        }
        viewer()
        yacht(Vec3(-13f, -2.5f, -27f))
        yacht(Vec3(26f, -2.5f, 12f))
        yacht(Vec3(-24f, -2.5f, 14f))
    }
}
