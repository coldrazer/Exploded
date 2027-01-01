package com.lennie.exploded.domain

import com.lennie.exploded.domain.Library.Surface
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Ground-floor reading room, with an upper gallery and two recessed stacks beyond the arches. */
class Library : RoomGeometry<Surface>() {
    enum class Surface(val color: String) {
        FLOOR("#B69B78"),
        TOP("#A46035"),
        SPINES("#623B36"),
        WINDOW("#FFFCE0"),
        OAK("#B47A48"),
        WALNUT("#734021"),
        TRIM("#D29B64"),
        PLASTER("#F5DDB7"),
        IRON("#343039"),
        BRASS("#DEA64B"),
        LIGHT("#FFF2BC"),
        GLASS("#166644"),
        LEAF("#6E932F"),
        IVY("#3D6126"),
        PAGES("#F8E5BE"),
        CLOTH("#23464A"),
    }

    private val oak = Surface.OAK
    private val wood = Surface.WALNUT
    private val trim = Surface.TRIM
    private val iron = Surface.IRON
    private val gold = Surface.BRASS
    private val lamp = Surface.LIGHT
    private val random = Random(1886)

    // Local X runs along the wall, positive Z runs toward the reading table.
    private inner class Bay(index: Int) {
        val inward = radial(-index * turn / 16)
        val across = up cross inward
        fun at(x: Float, y: Float, z: Float) = across * x + up * y + inward * (z - 6.5f)

        fun board(f: Surface, x: Float, y: Float, z: Float, w: Float, h: Float, d: Float) =
            block(f, at(x, y, z), across * w, up * h, inward * d)

        fun shelves(base: Float) {
            board(iron, 0f, base + 1.81f, -.075f, 2.68f, 3.64f, .14f)
            for (i in 0..8) {
                val y = base + .27f + i * .395f
                board(wood, 0f, y, .18f, 2.41f, .056f, .38f)
                board(oak, 0f, y, .373f, 2.4f, .038f, .018f)
                if (i == 8) break
                // Recess each volume separately. Its spine samples one column of the binding texture.
                for (j in 0 until 24) {
                    val x = (j - 11.5f) * .09f
                    val depth = .27f + random.nextFloat() * .068f
                    val a = at(x - .043f, y + .028f, depth)
                    val b = a + across * .086f
                    val h = up * (.27f + random.nextFloat() * .066f)
                    val back = inward * -.22f
                    mesh(Surface.SPINES).quad(a, b, b + h, a + h)
                    mesh(iron).quad(a, a + h, a + h + back, a + back)
                    mesh(iron).quad(b, b + back, b + h + back, b + h)
                    mesh(Surface.PAGES).quad(a + h, b + h, b + h + back, a + h + back)
                }
            }
            board(oak, 0f, base + .13f, .21f, 2.45f, .26f, .43f)
        }

        fun arch(base: Float, window: Boolean) {
            val spring = base + 2.29f
            for (side in listOf(-1f, 1f)) {
                board(Surface.PLASTER, side * 1.086f, base + 1.8f, 0f, .45f, 3.6f, .29f)
                board(oak, side * .918f, base + 1.145f, .16f, .137f, 2.29f, .18f)
                board(trim, side * .918f, spring, .16f, .23f, .092f, .22f)
            }
            fun point(i: Int, r: Float, z: Float): Vec3 {
                val angle = PI.toFloat() * i / 24
                return at(cos(angle) * r, spring + sin(angle) * r, z)
            }
            for (i in 0..23) {
                val a = point(i, .86f, .145f)
                val b = point(i + 1, .86f, .145f)
                mesh(Surface.PLASTER).quad(a, a + up * (base + 3.64f - a.y), b + up * (base + 3.64f - b.y), b)
                mesh(wood).quad(a, b, b - inward * .34f, a - inward * .34f)
                for (r in listOf(.865f, .968f)) {
                    val p = point(i, r, .196f)
                    val q = point(i + 1, r, .196f)
                    mesh(oak).quad(p, point(i, r + .099f, .196f), point(i + 1, r + .099f, .196f), q)
                    mesh(trim).quad(p, q, point(i + 1, r + .017f, .22f), point(i, r + .017f, .22f))
                }
            }
            board(wood, 0f, base + 3.49f, 0f, 2.6f, .37f, .27f)
            if (window) {
                val a = at(-1f, base, -.18f)
                val b = a + across * 2f
                mesh(Surface.WINDOW).quad(a, b, b + up * 3.48f, a + up * 3.48f)
                for (i in -1..1) board(iron, i * .43f, base + 1.55f, .04f, .038f, 3.18f, .084f)
                for (i in 1..6) board(iron, 0f, base + i * .46f, .055f, 1.76f, .038f, .079f)
                board(wood, 0f, base + .26f, .01f, 2f, .52f, .51f)
                board(trim, 0f, base + .53f, .13f, 2f, .092f, .48f)
            } else {
                passage()
            }
        }

        private fun passage() {
            board(Surface.PLASTER, 0f, 3.27f, -2.91f, 3.18f, .14f, 6.5f)
            board(oak, 0f, -.062f, -3f, 3.18f, .12f, 6.4f)
            board(Surface.CLOTH, 0f, .004f, -3f, 1.28f, .01f, 5.8f)
            for (side in listOf(-1f, 1f)) {
                board(gold, .57f * side, .012f, -3f, .035f, .004f, 5.75f)
            }
            board(Surface.PLASTER, 0f, 1.6f, -6f, 3.2f, 3.28f, .16f)
            val a = at(-.94f, .48f, -5.89f)
            val b = a + across * 1.88f
            mesh(Surface.WINDOW).quad(a, b, b + up * 2.42f, a + up * 2.42f)
            for (j in -1..1) board(wood, j * .47f, 1.7f, -5.84f, .062f, 2.5f, .08f)
            for (j in 1..5) board(wood, 0f, j * .49f, -5.84f, 1.98f, .057f, .08f)
            for (s in listOf(-1f, 1f)) {
                board(wood, s * 1.42f, 1.64f, -3f, .16f, 3.29f, 6.3f)
                repeat(3) { j ->
                    val z = -1f - j * 1.97f
                    val l = at(s * 1.31f, 0f, z - .97f * s)
                    val r = at(s * 1.31f, 0f, z + .97f * s)
                    mesh(Surface.SPINES).quad(l, r, r + up * 3.2f, l + up * 3.2f)
                    board(oak, s * 1.24f, 1.6f, z + .97f, .22f, 3.2f, .12f)
                }
                repeat(9) { board(oak, s * 1.26f, it * .395f, -3f, .18f, .05f, 6f) }
            }
            for (i in 1..3) pendant(at(0f, 3.2f, -1.8f * i + .8f), .56f)
        }

        fun gallery(index: Int) {
            for (base in listOf(0f, 3.65f)) {
                board(oak, 1.23f, base + 1.79f, .21f, .27f, 3.6f, .61f)
                board(trim, 1.23f, base + 1.79f, .524f, .124f, 3.3f, .034f)
                for (y in listOf(.17f, 3.39f)) board(wood, 1.23f, base + y, .23f, .34f, .21f, .74f)
                val light = at(1.23f, base + 2.56f, .665f)
                tube(gold, light - up * .2f, light + up * .2f, .083f, sides = 8)
                tube(lamp, light - up * .137f, light + up * .137f, .091f, sides = 8)
            }
            board(wood, 0f, 3.57f, .79f, 2.62f, .19f, 1.63f)
            board(oak, 0f, 3.572f, 1.602f, 2.026f, .31f, .088f)
            for (y in listOf(3.41f, 3.7f, 4.55f)) board(trim, 0f, y, 1.63f, 2.04f, .058f, .105f)
            for (y in listOf(3.82f, 4.43f)) board(iron, 0f, y, 1.6f, 2f, .028f, .03f)
            for (k in -7..7) board(iron, k * .13f, 4.124f, 1.61f, .025f, .84f, .027f)
            if (index % 2 == 0) ivy(at(.85f, 3.86f, 1.78f))
        }
    }

    private fun ivy(p: Vec3) {
        repeat(15) {
            val start = p + radial(turn * random.nextFloat()) * random.nextFloat() * .32f
            val length = random.nextInt(6, 17)
            for (i in 0 until length) {
                val d = radial(turn * random.nextFloat())
                val tip = start - up * (i * .084f)
                val w = (d cross up) * .089f
                val mid = tip + d * .113f - up * .092f
                mesh(if (i % 3 == 1) Surface.IVY else Surface.LEAF).quad(tip, mid + w, mid - up * .15f, mid - w)
            }
        }
    }

    private fun pendant(p: Vec3, h: Float) {
        val base = p - up * h
        tube(gold, p, base, .024f)
        tube(gold, base, base - up * .045f, .24f)
        tube(lamp, base - up * .045f, base - up * .21f, .227f, .093f, 24)
        tube(gold, base - up * .21f, base - up * .255f, .056f)
    }

    private fun chair(p: Vec3, out: Vec3) {
        val u = up cross out
        fun slat(f: Surface, x: Float, y: Float, z: Float, w: Float, h: Float, d: Float) =
            block(f, p + u * x + up * y + out * z, u * w, up * h, out * d)
        slat(wood, 0f, .421f, 0f, .57f, .092f, .54f)
        slat(Surface.CLOTH, 0f, .491f, 0f, .52f, .064f, .48f)
        for (side in listOf(-1f, 1f)) {
            slat(oak, side * .239f, .225f, -.206f, .051f, .45f, .051f)
            slat(oak, side * .239f, .55f, .226f, .052f, 1.1f, .052f)
        }
        for (j in -2..2) slat(wood, j * .08f, .76f, .23f, .034f, .51f, .034f)
        slat(oak, 0f, 1.061f, .226f, .54f, .099f, .068f)
    }

    private fun banker(p: Vec3, out: Vec3) {
        val axis = up cross out
        tube(gold, p, p + up * .05f, .158f, .13f, 24)
        tube(gold, p, p + up * .48f, .027f)
        tube(gold, p + up * .3f, p + up * .37f, .055f, .036f)
        val c = p + up * .49f
        for (s in listOf(-1f, 1f)) {
            val end = c + axis * (.213f * s)
            tube(gold, c - up * .11f, end, .016f)
            tube(gold, end, end + axis * (.024f * s), .031f)
        }
        tube(lamp, c - axis * .185f, c + axis * .185f, .089f)
        for (i in 0..15) {
            fun point(k: Int): Vec3 {
                val theta = k * PI.toFloat() / 16
                return c + out * (.141f * cos(theta)) + up * (.135f * sin(theta))
            }
            val edge = axis * .209f
            mesh(Surface.GLASS).quad(point(i) - edge, point(i) + edge, point(i + 1) + edge, point(i + 1) - edge)
        }
    }

    private fun furniture() {
        tube(wood, Vec3.ZERO, up * .09f, .58f, .53f, 48)
        tube(oak, up * .09f, up * .28f, .47f, .26f, 48)
        tube(wood, up * .28f, up * .85f, .22f, .28f, 48)
        tube(gold, up * .76f, up * .79f, .34f, sides = 48)
        tube(wood, up * .811f, up * .933f, 1.39f, 1.42f, 96)
        tube(trim, up * .92f, up * .94f, 1.43f, sides = 96)
        ring(Surface.TOP, 0f, .943f, 1.43f, .943f)
        tube(gold, up * .944f, up * 1.003f, .186f, .15f, 32)
        tube(gold, up, up * 1.263f, .045f, .028f)
        tube(gold, up * 1.25f, up * 1.283f, .099f, .119f)
        tube(wood, up * 1.283f, up * 1.312f, .127f, .127f)
        for (i in 0..3) {
            val d = radial(turn * (i + .5f) / 4)
            chair(d * 1.605f, d)
        }
        for (i in listOf(3, 7, 11, 13)) {
            val d = radial(-i * turn / 16)
            val p = d * -5.07f
            tube(wood, p, p + up * .8f, .18f, .105f)
            tube(oak, p + up * .77f, p + up * .85f, .717f, sides = 40)
            banker(p + up * .85f, d)
            for (s in listOf(-1f, 1f)) {
                val axis = (d cross up) * s
                chair(p + axis * .92f, axis)
            }
        }
    }

    init {
        tube(Surface.FLOOR, up * -.1f, Vec3.ZERO, 6.73f, sides = 96)
        tube(Surface.PLASTER, up * 7.2f, up * 7.33f, 6.78f, sides = 96)
        for (i in 0..15) {
            val bay = Bay(i)
            val window = i in listOf(2, 3, 6, 7, 10, 11, 14, 15)
            if (window || i == 1 || i == 9) bay.arch(0f, window) else bay.shelves(0f)
            if (window) bay.arch(3.65f, true) else bay.shelves(3.65f)
            bay.gallery(i)
            val v = radial((i + .5f) * turn / 16)
            block(wood, v * 3.24f + up * 7.1f, (up cross v) * .145f, up * .24f, v * 6.63f)
        }
        for (r in listOf(1.4f, 3.86f, 5.79f)) ring(wood, r, 6.95f, r + .18f, 6.95f)
        tube(gold, up * 5.56f, up * 7.14f, .043f)
        for (i in 0..9) {
            val p = radial(turn * i / 10) * 1.33f + up * 5.66f
            tube(gold, up * 5.56f, p, .024f)
            pendant(p, .16f)
        }
        furniture()
    }
}
