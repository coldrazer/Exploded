package com.lennie.exploded.domain

import com.lennie.exploded.domain.RecordingStudio.Surface
import kotlin.random.Random

/** Control room centred on the mixing console. The live room is beyond the right wall. */
class RecordingStudio : RoomGeometry<Surface>() {
    enum class Surface(val color: String) {
        FLOOR("#A86A46"),
        WALNUT("#95502C"),
        OAK("#C7864A"),
        FABRIC("#463239"),
        LEATHER("#8F4930"),
        GRAPHITE("#383035"),
        BLACK("#151317"),
        BRASS("#DDA351"),
        ALLOY("#C8B9AB"),
        IVORY("#FFE2BA"),
        BULB("#FFF2C9"),
        AMBER("#FFAC41"),
        RED("#FD5934"),
        TEAL("#57D9CC"),
        LEAF("#789044"),
    }

    private val wood = Surface.WALNUT
    private val black = Surface.BLACK
    private val grey = Surface.GRAPHITE
    private val brass = Surface.BRASS
    private val silver = Surface.ALLOY
    private val amber = Surface.AMBER
    private val random = Random(96)

    private fun shell() {
        box(Surface.FLOOR, 1.5f, -.08f, 0f, 12.8f, .16f, 9.8f)
        box(Surface.FABRIC, 1.5f, 3.93f, 0f, 12.8f, .16f, 9.8f)
        for (s in listOf(-1f, 1f)) {
            box(black, 1.5f, 1.95f, s * 4.84f, 12.8f, 3.9f, .12f)
            box(wood, 0f, 3.72f, s * 4.55f, 9.7f, .26f, .54f)
            box(amber, 0f, 3.57f, s * 4.61f, 9.5f, .038f, .045f)
            box(wood, 4.55f * s, 3.72f, 0f, .54f, .26f, 9.7f)
            box(amber, 4.61f * s, 3.57f, 0f, .045f, .038f, 9.5f)
            for (i in -29..29) {
                box(wood, i * .16f, 1.8f, 4.72f * s, .105f, 3.6f, .13f)
                if (s < 0 || i !in -14..14) box(wood, 4.7f * s, 1.8f, i * .16f, .11f, 3.6f, .1f)
            }
            for (i in -2..2) {
                val x = i * 1.65f
                box(black, x, 3.78f, 1.85f * s, 1.56f, .13f, 2.89f)
                box(Surface.FABRIC, x, 3.69f, 1.85f * s, 1.49f, .06f, 2.83f)
                for (j in 1..2) {
                    val p = Vec3(x, 3.66f, j * 1.43f * s)
                    tube(brass, p, p - up * .035f, .101f)
                    tube(Surface.BULB, p, p - up * .04f, .084f)
                }
            }
        }
        box(black, -4.84f, 1.95f, 0f, .12f, 3.9f, 9.7f)
        box(wood, 7.82f, 1.95f, 0f, .12f, 3.9f, 9.7f)
        // Skyline diffuser with different physical well depths.
        for (i in -16..16) {
            for (j in 0..15) {
                val depth = random.nextFloat() * .22f + .045f
                val finish = if (random.nextBoolean()) wood else Surface.OAK
                box(finish, i * .182f, .69f + j * .18f, -4.62f + depth / 2, .177f, .176f, depth)
            }
        }
        for (i in -1..1) {
            for (j in -6..6) {
                val h = .24f + random.nextFloat() * 1.12f
                box(if (j % 2 == 0) brass else wood, -4.36f, 2.05f, i * 2.32f + .11f * j, .075f, h, .069f)
            }
            box(black, -4.56f, 2.05f, i * 2.32f, .22f, 2.13f, 1.72f)
            box(Surface.FABRIC, -4.425f, 2.05f, i * 2.32f, .07f, 2.01f, 1.6f)
        }
        for (s in listOf(-1f, 1f)) {
            for (i in -1..1) {
                box(grey, s * 3.84f, 1.87f, -4.46f + i * .065f, .86f - .21f * i, 3.35f, .12f)
            }
            box(wood, 4.79f, 1.9f, s * 3.5f, .16f, 3.8f, 2.57f)
            box(wood, 4.79f, if (s < 0) .27f else 3.53f, 0f, .24f, if (s < 0) .54f else .98f, 4.55f)
            box(black, 4.67f, if (s < 0) .55f else 3f, 0f, .36f, .1f, 4.61f)
            box(black, 4.67f, 1.78f, s * 2.21f, .33f, 2.5f, .105f)
        }
    }

    private fun monitor(x: Float) {
        box(black, x, 1.2f, -.47f, .12f, .62f, .16f)
        box(wood, x, 1.8f, -.47f, .53f, .91f, .49f)
        box(grey, x, 1.8f, -.216f, .515f, .89f, .032f)
        for (large in listOf(true, false)) {
            val p = Vec3(x, if (large) 1.69f else 2.071f, -.21f)
            val r = if (large) .203f else .108f
            tube(black, p, p + front * .051f, r, r, 32)
            tube(grey, p + front * .052f, p + front * .084f, r * .84f, r * .36f, 32)
            tube(black, p + front * .085f, p + front * .12f, r * .36f, r * .16f)
        }
        for (s in listOf(-1f, 1f)) {
            for (y in listOf(1.41f, 2.19f)) {
                val screw = Vec3(x + .215f * s, y, -.21f)
                tube(silver, screw, screw + front * .021f, .012f, sides = 6)
            }
        }
        box(black, x, 1.421f, -.19f, .32f, .04f, .04f)
        box(Surface.TEAL, x + .2f, 1.42f, -.19f, .02f, .02f, .04f)
    }

    private fun console() {
        for (s in listOf(-1f, 1f)) {
            box(wood, 1.74f * s, .47f, 0f, .22f, .94f, 1.43f)
            box(Surface.OAK, 1.74f * s, .93f, 0f, .23f, .065f, 1.53f)
            monitor(1.5f * s)
        }
        box(black, 0f, .64f, -.677f, 3.34f, .31f, .088f)
        for (i in -16..16) {
            val socket = Vec3(i * .094f, .69f, -.714f)
            tube(silver, socket, socket - front * .025f, .031f, sides = 8)
            tube(black, socket, socket - front * .032f, .021f, sides = 8)
            box(if (i % 4 == 0) amber else grey, socket.x, .553f, -.727f, .042f, .023f, .02f)
        }
        box(wood, 0f, .71f, -.49f, 3.4f, .31f, .29f)
        box(grey, 0f, .839f, 0f, 3.4f, .158f, 1.44f)
        box(black, 0f, .935f, .702f, 3.31f, .085f, .12f)
        box(black, 0f, 1.015f, -.588f, 3.28f, .22f, .21f)
        for (i in 0..39) {
            val x = (i - 19.5f) * .08f
            box(black, x, .92f, .353f, .009f, .009f, .42f)
            val z = random.nextFloat() * .31f + .22f
            box(Surface.IVORY, x, .948f, z, .057f, .05f, .067f)
            box(black, x, .975f, z, .057f, .005f, .01f)
            box(if (i % 5 == 2) Surface.RED else amber, x, .929f, .088f, .042f, .019f, .036f)
            repeat(5) { row ->
                val p = Vec3(x, .92f, -.022f - row * .089f)
                tube(black, p, p + up * .052f, .025f, .021f, 8)
                box(if (row == 2) Surface.TEAL else silver, x, .974f, p.z, .008f, .006f, .03f)
            }
            val lit = random.nextInt(2, 9)
            repeat(lit) { k ->
                box(if (k > 6) Surface.RED else amber, x, .949f + k * .021f, -.478f, .039f, .014f, .012f)
            }
            if (i % 8 == 0) box(silver, x - .04f, .922f, .05f, .006f, .01f, 1.16f)
        }
    }

    private fun liveRoom() {
        box(wood, 6.31f, .235f, 0f, 2.96f, .47f, 5.1f)
        box(Surface.FABRIC, 6.31f, .48f, 0f, 2.94f, .03f, 5f)
        for (i in -12..12) box(grey, 7.62f, 1.92f, i * .23f, .18f, 3.72f, .16f)
        for (s in listOf(-1f, 1f)) {
            box(wood, 6.2f, 1.92f, s * 2.54f, 3.1f, 3.84f, .12f)
            val stand = Vec3(6.09f, .49f, s * 1.19f)
            tube(silver, stand, stand + up * 1.82f, .015f)
            val bell = stand + up * (1.64f + s * .1f)
            tube(brass, bell, bell + up * .064f, .407f, .073f, 32)
            tube(brass, bell + up * .064f, bell + up * .098f, .073f, .04f)
            val tom = Vec3(6.27f, 1.7f, s * .29f)
            tube(wood, tom - up * .26f, tom, .238f)
            tube(silver, tom, tom + up * .04f, .25f)
            tube(silver, tom - up * .27f, tom - up * .24f, .25f)
            tube(silver, tom - up * .27f, tom - up * .8f, .022f)
            lamp(Vec3(7f, .49f, s * 1.86f), 1.84f)
        }
        val drum = Vec3(5.82f, 1.01f, 0f)
        tube(wood, drum, drum + right * .79f, .51f, .51f, 32)
        tube(silver, drum - right * .03f, drum + right * .04f, .52f, .52f, 32)
        tube(Surface.IVORY, drum - right * .045f, drum, .47f, .47f, 32)
        tube(black, drum - right * .06f - up * .22f, drum - up * .22f, .104f)
        repeat(10) {
            val p = drum + (up * kotlin.math.cos(it * turn / 10) + front * kotlin.math.sin(it * turn / 10)) * .486f
            tube(brass, p - right * .062f, p + right * .1f, .022f, sides = 6)
        }
        for (s in listOf(-1f, 1f)) {
            val p = Vec3(6.2f, 1.22f, .81f * s)
            tube(wood, p - up * .29f, p, .34f)
            tube(silver, p, p + up * .037f, .35f)
            tube(silver, p - up * .3f, p - up * .27f, .35f)
            tube(silver, p - up * .73f, p - up * .29f, .026f)
        }
        val mic = Vec3(5.68f, 2.81f, -1.44f)
        tube(black, mic - up * 2.44f, mic, .019f)
        tube(silver, mic, mic + front * 1.39f, .015f)
        tube(black, mic + front * 1.39f, mic + front * 1.39f - up * .24f, .048f)
    }

    private fun lamp(p: Vec3, h: Float) {
        tube(brass, p, p + up * .045f, .19f)
        tube(brass, p, p + up * h, .026f)
        tube(amber, p + up * h, p + up * (h + .32f), .25f, .139f, 24)
        tube(Surface.BULB, p + up * h, p + up * (h - .03f), .21f)
    }

    private fun lounge() {
        val hide = Surface.LEATHER
        box(wood, 0f, .2f, 4.12f, 3.68f, .32f, 1.09f)
        for (i in -1..1) {
            box(hide, 1.07f * i, .46f, 4f, 1.045f, .23f, .95f)
            box(hide, 1.07f * i, .87f, 4.45f, 1.045f, .83f, .3f)
            box(black, 1.07f * i, 1.65f, 4.56f, .83f, .86f, .11f)
            tube(grey, Vec3(i * 1.07f, 1.65f, 4.49f), Vec3(i * 1.07f, 1.65f, 4.44f), .342f, .342f, 40)
            tube(brass, Vec3(i * 1.07f, 1.65f, 4.45f), Vec3(i * 1.07f, 1.65f, 4.42f), .125f)
        }
        for (s in listOf(-1f, 1f)) {
            box(hide, 1.73f * s, .6f, 4.13f, .24f, .56f, 1.04f)
            val table = Vec3(2.42f * s, 0f, 3.66f)
            tube(wood, table, table + up * .58f, .18f)
            tube(wood, table + up * .58f, table + up * .65f, .46f, .46f, 32)
            lamp(table + up * .65f, .48f)
            val plant = Vec3(s * 3.92f, 0f, -3.86f)
            tube(grey, plant, plant + up * .77f, .31f, .41f)
            repeat(44) {
                val d = radial(turn * random.nextFloat())
                val tip = plant + up * (1.14f + random.nextFloat() * 1.54f) + d * random.nextFloat() * .71f
                val w = (d cross up) * .17f
                val mid = Vec3.lerp(plant + up * .81f, tip, .64f) + up * .22f
                mesh(Surface.LEAF).quad(plant + up * .63f, mid + w, tip, mid - w)
            }
            box(wood, s * 3.09f, .55f, -4.02f, 1.04f, 1.1f, .68f)
            repeat(6) { j ->
                val y = .127f + j * .17f
                box(black, s * 3.09f, y, -3.66f, .94f, .15f, .06f)
                repeat(10) {
                    val x = s * 3.09f + it * .083f - .38f
                    box(if (it < 3) amber else silver, x, y, -3.613f, .047f, .056f, .04f)
                }
            }
            lamp(Vec3(s * 3.09f, 1.1f, -4.02f), .47f)
        }
    }

    init {
        shell()
        console()
        liveRoom()
        lounge()
    }
}
