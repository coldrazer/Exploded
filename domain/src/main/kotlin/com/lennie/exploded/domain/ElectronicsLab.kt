package com.lennie.exploded.domain

import com.lennie.exploded.domain.ElectronicsLab.Surface
import kotlin.math.cos
import kotlin.math.sin

/** Metres from the centre of the antistatic island. Front is the visitor's starting side. */
class ElectronicsLab : RoomGeometry<Surface>() {
    enum class Surface(val hex: String) {
        CONCRETE("#75747A"),
        WALL("#88868E"),
        WINDOW("#BEDCF1"),
        MAT("#35363F"),
        CASE("#373741"),
        BLACK("#13141B"),
        METAL("#C1BEC1"),
        LIGHT("#FFF0CB"),
        CYAN("#50F5FF"),
        VIOLET("#D67AFF"),
        TEAL("#126E85"),
        PURPLE("#632992"),
        AMBER("#FFBA5E"),
        WOOD("#BC8051"),
        LEAF("#588142"),
        PCB("#1B775D"),
        SCREEN("#0B273D"),
        CHALK("#E5DFD6"),
    }

    private val dark = Surface.CASE
    private val ink = Surface.BLACK
    private val trim = Surface.METAL
    private val light = Surface.LIGHT
    private val cyan = Surface.CYAN
    private val violet = Surface.VIOLET
    private val amber = Surface.AMBER

    private fun shell() {
        box(Surface.CONCRETE, 0f, -.05f, 0f, 11.2f, .1f, 10.4f)
        box(dark, 0f, 3.94f, 0f, 11.2f, .12f, 10.4f)
        for (s in listOf(-1f, 1f)) {
            box(Surface.WALL, 0f, 1.95f, 5.2f * s, 11.2f, 3.9f, .12f)
            box(Surface.WALL, 5.6f * s, 1.95f, 0f, .12f, 3.9f, 10.4f)
            box(ink, 0f, .09f, 5.11f * s, 11f, .18f, .08f)
            box(ink, 5.5f * s, .09f, 0f, .08f, .18f, 10.3f)
            for (k in -2..2) {
                val x = k * 2.12f
                box(ink, x, 3.64f, 0f, .076f, .084f, 10.2f)
                val p = Vec3(x, 3.63f, k * .09f + 2.95f * s)
                tube(ink, p, p - up * .31f, .024f, sides = 8)
                tube(ink, p - up * .3f, p - up * .48f, .066f, .103f)
                tube(light, p - up * .48f, p - up * .494f, .094f)
            }
            box(ink, s * 1.71f, 3.16f, 0f, .088f, .095f, 1.97f)
            box(light, s * 1.71f, 3.109f, 0f, .067f, .016f, 1.96f)
            box(ink, 0f, 3.16f, s * .94f, 3.42f, .095f, .09f)
            box(light, 0f, 3.109f, s * .94f, 3.42f, .016f, .067f)
            for (x in listOf(-1.71f, 1.71f)) box(ink, x, 3.53f, s * .94f, .014f, .66f, .014f)
            tube(dark, Vec3(3.28f * s, 3.54f, -5f), Vec3(3.28f * s, 3.54f, 5f), .182f)
            for (j in -4..4) {
                val z = j.toFloat()
                box(dark, 0f, 3.764f, z, 11f, .19f, .12f)
                tube(trim, Vec3(3.28f * s, 3.54f, z), Vec3(3.28f * s, 3.54f, z + .045f), .19f)
            }
        }
        box(Surface.WINDOW, -5.5f, 2.08f, 1.15f, .07f, 2.86f, 5.9f)
        for (k in -4..4) box(ink, -5.43f, 2.08f, 1.15f + k * .73f, .08f, 2.94f, .045f)
        for (k in -2..2) box(ink, -5.42f, 2.08f + k * .715f, 1.15f, .1f, .05f, 5.9f)
        box(Surface.WOOD, -5.37f, .62f, 1.15f, .34f, .08f, 6f)
    }

    private fun racks(side: Float) {
        val glow = if (side < 0) cyan else violet
        val edge = if (side < 0) Surface.TEAL else Surface.PURPLE
        val toward = Vec3(-.65f * side, 0f, .76f)
        val across = up cross toward
        for (k in -1..1) {
            val center = Vec3(side * 4.18f, 0f, -3.23f) + across * (.83f * k)
            fun part(f: Surface, x: Float, y: Float, z: Float, w: Float, h: Float, d: Float) {
                block(f, center + across * x + up * y + toward * z, across * w, up * h, toward * d)
            }
            part(ink, 0f, 1.49f, 0f, .81f, 2.98f, .94f)
            part(edge, 0f, 1.51f, .473f, .721f, 2.75f, .014f)
            for (s in listOf(-1f, 1f)) {
                part(dark, s * .375f, 1.5f, .519f, .061f, 2.92f, .12f)
                part(glow, s * .342f, 1.52f, .531f, .018f, 2.68f, .019f)
                part(glow, 0f, 1.51f + s * 1.35f, .535f, .69f, .026f, .026f)
            }
            repeat(14) { row ->
                val y = .31f + row * .185f
                part(dark, 0f, y, .494f, .65f, .171f, .054f)
                part(ink, -.034f, y, .527f, .5f, .127f, .017f)
                repeat(6) { j -> part(edge, -.23f + j * .08f, y, .539f, .054f, .073f, .008f) }
                part(glow, .27f, y + .028f, .534f, .046f, .017f, .019f)
                part(glow, -.227f + ((row + 2 * k + 6) % 6) * .08f, y, .548f, .048f, .016f, .011f)
                part(trim, -.301f, y, .534f, .014f, .101f, .019f)
                if ((row + k) % 3 == 0) part(amber, .27f, y - .019f, .534f, .019f, .012f, .019f)
            }
        }
    }

    private fun toolWall() {
        box(dark, 0f, .51f, -4.71f, 5.69f, 1.02f, .74f)
        box(trim, 0f, 1.04f, -4.7f, 5.77f, .065f, .83f)
        for (i in -3..3) {
            val x = i * .8f
            for (j in 0..3) {
                val y = .203f + j * .225f
                box(ink, x, y, -4.333f, .796f, .221f, .034f)
                box(dark, x, y, -4.304f, .77f, .202f, .036f)
                box(trim, x, y + .047f, -4.27f, .432f, .018f, .04f)
            }
        }
        for (i in 0..14) box(dark, 0f, 1.18f + .13f * i, -5.117f, 5.8f, .012f, .06f)
        box(ink, 0f, 2.13f, -5.047f, 5.34f, .094f, .12f)
        box(trim, 0f, 2.15f, -4.98f, 5.37f, .017f, .018f)
        for (i in -14..14) {
            val x = i * .18f
            val color = when {
                i < -6 -> cyan
                i < 0 -> Surface.TEAL
                i < 7 -> violet
                else -> Surface.PURPLE
            }
            val p = Vec3(x, 2.11f, -4.944f)
            val h = .27f + (i + 14) % 4 * .055f
            tube(trim, p, p - up * h, .012f, sides = 8)
            tube(ink, p, p + up * .262f, .042f, .056f, 10)
            tube(color, p + up * .059f, p + up * .21f, .053f, sides = 10)
            tube(ink, p + up * .11f, p + up * .19f, .055f, sides = 10)
        }
        for (i in -2..2) {
            box(ink, i * 1.22f, 2.96f, -4.94f, .36f, .067f, .34f)
            box(light, i * 1.22f, 2.923f, -4.91f, .29f, .018f, .24f)
        }
        for (x in listOf(-2.19f, 2.19f)) {
            box(trim, x, 1.29f, -4.71f, .76f, .426f, .46f)
            box(ink, x, 1.29f, -4.469f, .71f, .38f, .028f)
            box(Surface.SCREEN, x - .09f, 1.29f, -4.45f, .46f, .305f, .02f)
            for (i in 0..34) {
                box(cyan, x - .29f + .012f * i, 1.29f + .084f * sin(i * .46f), -4.43f, .012f, .038f, .008f)
            }
            for (k in 0..2) {
                val p = Vec3(x + .249f, 1.18f + k * .11f, -4.44f)
                tube(trim, p, p + front * .063f, .04f)
            }
        }
    }

    private fun island() {
        for (s in listOf(-1f, 1f)) {
            for (q in listOf(-1f, 1f)) {
                val p = Vec3(1.34f * s, .057f, .52f * q)
                tube(ink, p - right * .035f, p + right * .035f, .057f)
                tube(trim, p, p + up * .096f, .027f)
            }
            box(dark, 1.11f * s, .473f, 0f, .59f, .616f, 1.21f)
            for (k in 0..2) {
                val y = .285f + .191f * k
                box(trim, 1.11f * s, y, .611f, .554f, .18f, .016f)
                box(ink, 1.11f * s, y + .04f, .643f, .408f, .019f, .049f)
            }
        }
        box(ink, 0f, .149f, 0f, 2.8f, .061f, 1.213f)
        box(dark, 0f, .47f, -.56f, 1.66f, .63f, .07f)
        box(dark, 0f, .48f, 0f, 1.66f, .034f, 1.21f)
        for (i in -1..1) {
            for (j in 0..1) {
                val x = .52f * i
                val y = .302f + j * .322f
                box(dark, x, y, .18f, .474f, .238f, .76f)
                box(ink, x, y + .082f, .18f, .49f, .032f, .78f)
                box(Surface.CHALK, x, y, .565f, .162f, .064f, .012f)
                box(dark, x, y, .573f, .118f, .009f, .006f)
            }
        }
        box(trim, 0f, .824f, 0f, 2.95f, .086f, 1.32f)
        box(Surface.MAT, 0f, .874f, 0f, 2.88f, .019f, 1.274f)
        // Raised display turntable, concentric with the walking path.
        tube(ink, up * .884f, up * .918f, .587f, sides = 64)
        tube(trim, up * .917f, up * .952f, .578f, sides = 64)
        tube(cyan, up * .952f, up * .959f, .575f, sides = 64)
        tube(dark, up * .959f, up * 1.026f, .576f, .542f, 64)
        tube(ink, up * 1.026f, up * PAD_HEIGHT, .543f, sides = 64)
        val base = Vec3(1.32f, .885f, -.424f)
        val elbow = base + Vec3(.092f, .56f, .034f)
        val joint = base + Vec3(-.328f, .761f, .103f)
        tube(ink, base, base + up * .041f, .119f)
        for (s in listOf(-1f, 1f)) {
            val shift = front * (.023f * s)
            tube(ink, base + shift, elbow + shift, .014f)
            tube(ink, elbow + shift, joint + shift, .013f)
        }
        for (p in listOf(elbow, joint)) tube(trim, p - front * .046f, p + front * .046f, .031f)
        tube(ink, joint, joint - up * .102f, .04f)
        tube(ink, joint - up * .084f, joint - up * .21f, .042f, .151f, 24)
        tube(light, joint - up * .213f, joint - up * .219f, .143f, sides = 24)
        val spool = Vec3(.784f, .885f, .163f)
        tube(trim, spool, spool + up * .169f, .067f)
        for (h in listOf(0f, .161f)) tube(Surface.PCB, spool + up * h, spool + up * (h + .011f), .093f)
        box(ink, 1.181f, .946f, .081f, .326f, .123f, .3f)
        box(amber, 1.181f, 1.011f, .134f, .209f, .012f, .112f)
        val iron = Vec3(1.18f, 1.015f, .025f)
        val axis = Vec3(.21f, 1f, -.44f)
        tube(trim, iron, iron + axis * .154f, .026f)
        tube(dark, iron + axis * .082f, iron + axis * .264f, .039f)
        // Divided screw tray beside the soldering station.
        box(trim, 1.068f, .898f, .436f, .459f, .023f, .185f)
        for (k in 0..3) {
            box(trim, .844f + k * .149f, .92f, .436f, .009f, .047f, .182f)
        }
        for (s in listOf(-1f, 1f)) box(trim, 1.068f, .92f, .436f + s * .088f, .46f, .047f, .009f)
        for (k in 0..11) {
            val p = Vec3(.877f + k % 3 * .15f + .027f * (k / 3), .919f, .416f + (k % 2) * .043f)
            tube(ink, p, p + front * .043f, .008f, sides = 6)
            tube(dark, p, p + front * .009f, .016f, sides = 6)
        }
        for (i in 0..15) {
            fun wire(t: Float) = iron + axis * .264f + Vec3(.159f * t, .117f * sin(t * 3.14f) - .238f * t, .139f * t)
            tube(ink, wire(i / 16f), wire((i + 1) / 16f), .008f, sides = 6)
        }
        box(Surface.PCB, -1.078f, .895f, .114f, .446f, .019f, .495f)
        repeat(6) { k ->
            box(ink, -1.14f, .916f, -.06f + k * .064f, .218f, .029f, .046f)
            box(amber, -1.14f, .934f, -.061f + k * .064f, .178f, .009f, .006f)
        }
        for (k in 0..3) box(trim, -.963f + k * .027f, .933f, .104f, .018f, .053f, .35f)
    }

    private fun plant(x: Float, z: Float) {
        val base = Vec3(x, 0f, z)
        tube(Surface.CHALK, base, base + up * .47f, .194f, .262f, 20)
        tube(ink, base + up * .47f, base + up * .48f, .237f)
        tube(Surface.WOOD, base + up * .47f, base + up * 1.42f, .028f, .013f)
        repeat(23) { i ->
            val root = base + up * (.51f + .042f * i)
            val out = radial(turn * i * .382f)
            val p = root + out * .156f + up * .19f
            tube(Surface.LEAF, root, p, .012f, sides = 5)
            val spine = p + out * .155f + up * .09f
            val tip = spine + out * (.135f + .026f * (i % 4)) + up * (.041f * (i % 6) - .092f)
            val w = (up cross out) * .096f
            for (s in listOf(-1f, 1f)) {
                mesh(Surface.LEAF).quad(p, spine + w * s - up * .034f, tip, spine)
            }
        }
    }

    private fun lounge() {
        // Low leather seats and a slatted oak table along the window.
        for (z in listOf(.04f, 1.24f)) {
            box(ink, -4.7f, .236f, z, .718f, .35f, 1.064f)
            box(Surface.WOOD, -4.66f, .449f, z, .905f, .197f, 1.092f)
            block(Surface.WOOD, Vec3(-5.035f, .701f, z), Vec3(.184f, .041f, 0f), Vec3(-.125f, .65f, 0f), front * 1.094f)
        }
        for (z in listOf(-.59f, 1.87f)) box(Surface.WOOD, -4.69f, .476f, z, .86f, .492f, .171f)
        val table = Vec3(-3.53f, 0f, .77f)
        tube(ink, table, table + up * .375f, .35f, sides = 32)
        for (i in 0..31) {
            val p = table + radial(turn * i / 32) * .36f
            tube(Surface.WOOD, p, p + up * .38f, .026f, sides = 6)
        }
        tube(Surface.WOOD, table + up * .38f, table + up * .419f, .437f, sides = 32)
        box(Surface.CHALK, -3.55f, .443f, .75f, .327f, .042f, .219f)
        box(Surface.TEAL, -3.52f, .485f, .76f, .3f, .038f, .196f)
        plant(-4.57f, -1.68f)
        plant(4.57f, -1.39f)
        plant(-4.62f, 3.82f)
        plant(4.62f, 3.82f)
        for (x in listOf(-1.58f, 1.58f)) {
            box(dark, x, .495f, 4.68f, 2.98f, .99f, .762f)
            box(Surface.WOOD, x, 1.013f, 4.68f, 3.035f, .075f, .856f)
            box(ink, x, 1.592f, 4.81f, .1f, 1.21f, .122f)
            box(ink, x, 1.933f, 4.68f, 2.306f, 1.281f, .137f)
            box(Surface.SCREEN, x, 1.933f, 4.603f, 2.216f, 1.192f, .027f)
            for (i in 0..8) {
                box(Surface.TEAL, x, 1.43f + i * .125f, 4.582f, 2.11f, .01f, .009f)
            }
            for (i in 0..53) {
                val h = .118f + .359f * (1 + sin(i * .332f) * cos(i * .145f))
                val y = if (x < 0) 1.79f + h * .5f else 1.46f + h * .5f
                box(
                    if (x < 0) cyan else violet,
                    x - 1.028f + .038f * i,
                    y,
                    4.57f,
                    .029f,
                    if (x < 0) .049f else h,
                    .012f,
                )
            }
            box(ink, x, 1.063f, 4.439f, .63f, .034f, .191f)
            for (s in listOf(-1f, 1f)) {
                box(trim, x + s * .714f, .84f, 4.282f, .91f, .025f, .051f)
            }
        }
        for (i in -1..1) {
            val z = .82f + i * 1.43f
            box(dark, 5.058f, 1.49f, z, .793f, 2.98f, 1.392f)
            for (k in 0..5) {
                val y = .3f + k * .455f
                box(ink, 4.65f, y, z, .049f, .423f, 1.31f)
                box(trim, 4.59f, y + .1f, z, .05f, .024f, .71f)
                box(if (i == 0) violet else cyan, 4.62f, y, z - .548f, .048f, .073f, .031f)
            }
        }
    }

    companion object {
        const val PAD_HEIGHT = 1.04f
        const val PC_SCALE = 2.48f
    }

    init {
        shell()
        toolWall()
        racks(-1f)
        racks(1f)
        island()
        lounge()
    }
}
