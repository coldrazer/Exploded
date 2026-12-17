package com.lennie.exploded.domain

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/** Small, batched geometry in the local coordinate frame of a diagram. */
object DetailMeshes {
    fun layers(part: Part): Map<ColorToken, PartMesh> {
        val shapes = mutableMapOf<ColorToken, PartMesh>()
        fun ink(c: ColorToken) = shapes.getOrPut(c) { PartMesh() }
        val body = ink(part.colorToken)
        val dark = ink(ColorToken.RUBBER)
        val white = ink(ColorToken.CERAMIC)
        val brass = ink(ColorToken.BRASS)
        val hot = ink(ColorToken.ACCENT)
        val metal = ink(ColorToken.DARK_METAL)
        val kind = part.id.substringAfter('_')
        val tau = 2f * PI.toFloat()
        fun circle(n: Int, r: Float, action: (Float, Float, Float) -> Unit) {
            repeat(n) { i ->
                val a = tau * i / n
                action(r * cos(a), r * sin(a), a)
            }
        }
        fun ring(mesh: PartMesh, r: Float, width: Float, depth: Float, z: Float = 0f) {
            circle(40, r) { x, y, a -> mesh.box(x, y, z, width, r * .17f, depth, a) }
        }
        fun plate(mesh: PartMesh, z: Float = 0f) = mesh.box(0f, 0f, z, .156f, .19f, .012f)
        fun stem(x: Float, y: Float, r: Float, z: Float = 0f) {
            body.box(x, y, z, r * 1.7f, r * 1.7f, .084f)
            metal.box(x, y, z + .042f, r * 1.85f, r * 1.85f, .004f, .785f)
            white.box(x, y, z + .045f, r, r, .002f)
        }
        when (kind) {
            "rotor", "disc", "ring", "balls", "bolt", "coil", "shaft", "cone" -> {
                when (kind) {
                    "rotor" -> {
                        ring(body, .032f, .032f, .042f)
                        circle(21, .060f) { x, y, a -> metal.box(x, y, 0f, .047f, .010f, .029f, a + .55f) }
                        ring(brass, .023f, .007f, .048f)
                    }
                    "balls" -> {
                        ring(metal, .054f, .006f, .007f)
                        circle(12, .054f) { x, y, a -> body.box(x, y, 0f, .022f, .022f, .022f, a) }
                    }
                    "coil" -> repeat(80) {
                        val a = tau * it / 16
                        body.box(.061f * cos(a), .061f * sin(a), (it - 40) * .0012f, .009f, .026f, .009f, a)
                    }
                    "ring" -> {
                        ring(body, .062f, .028f, .052f)
                        ring(metal, .047f, .006f, .056f)
                        circle(10, .063f) { x, y, a -> dark.box(x, y, .027f, .011f, .011f, .003f, a) }
                    }
                    "bolt", "shaft" -> {
                        ring(body, .019f, .030f, .11f)
                        if (kind == "bolt") repeat(8) { ring(metal, .032f, .005f, .004f, it * .008f - .035f) }
                        ring(metal, .034f, .014f, .015f, .046f)
                        if (kind == "bolt") {
                            circle(
                                6,
                                .036f,
                            ) { x, y, a -> brass.box(x, y, .048f, .026f, .046f, .017f, a) }
                        }
                    }
                    "cone" -> repeat(10) { ring(body, .071f - .0066f * it, .009f, .014f, it * .010f - .045f) }
                    else -> {
                        ring(body, .041f, .074f, .030f)
                        ring(brass, .066f, .007f, .036f)
                        circle(12, .054f) { x, y, a -> dark.box(x, y, .017f, .008f, .008f, .004f, a) }
                    }
                }
            }
            "bundle" -> {
                // Hexagonal packing, 1 + 6 + 12 + 18 + 24 = 61 strand ends.
                for (i in -4..4) for (j in -4..4) if (abs(i + j) <= 4) {
                    stem(.017f * (i + j * .5f), .01472f * j, .008f, if (i == 0 && j == 0) .020f else 0f)
                }
            }
            "nose", "camber", "wake" -> {
                // A section through a cambered blade with a rounded nose and a tapered trailing edge.
                repeat(64) { i ->
                    val t = (i + .5f) / 64
                    val x = .18f * (t - .5f)
                    val y = .16f * t * (1 - t) - .02f
                    val height = .004f + .128f * sqrt(t) * (1 - t)
                    val accent = (kind == "nose" && i < 11) || (kind == "wake" && i > 49)
                    val surface = if (accent) brass else metal
                    surface.box(x, y, 0f, .003f, height, .055f)
                    if (kind == "camber") white.box(x, y, .029f, .003f, .004f, .003f)
                }
                if (kind == "wake") {
                    repeat(4) { i -> white.box(.095f + .008f * i, -.02f - .004f * i, 0f, .005f, .003f, .01f) }
                }
            }
            "electrode", "oxide", "channel" -> {
                // Cross section of a planar MOSFET. Pick out the active region in each copy.
                val gate = if (kind == "electrode") brass else metal
                val dielectric = if (kind == "oxide") hot else white
                val path = if (kind == "channel") brass else dark
                body.box(0f, -.042f, 0f, .18f, .055f, .08f)
                for (sign in listOf(-1f, 1f)) {
                    metal.box(.063f * sign, -.016f, 0f, .05f, .034f, .086f)
                    white.box(.063f * sign, .019f, 0f, .02f, .038f, .048f)
                }
                path.box(0f, -.007f, 0f, .076f, .013f, .086f)
                dielectric.box(0f, .005f, 0f, .083f, .01f, .09f)
                gate.box(0f, .029f, 0f, .075f, .038f, .076f)
                gate.box(0f, .064f, 0f, .024f, .033f, .044f)
            }
            "foil" -> repeat(22) { i ->
                val t = i / 21f
                body.box(.055f * t * t - .028f, .008f * i - .084f, .026f * t, .077f - .025f * t, .009f, .015f, .12f * t)
            }
            "fins", "slot" -> {
                plate(body, -.04f)
                repeat(if (kind == "fins") 11 else 2) {
                    val x = if (kind == "fins") it * .014f - .07f else it * .106f - .053f
                    metal.box(x, 0f, 0f, .006f, .186f, .072f)
                    brass.box(x, 0f, .037f, .006f, .17f, .003f)
                }
            }
            "scratch" -> {
                plate(metal)
                for (sign in listOf(-1f, 1f)) {
                    white.box(sign * .044f, 0f, .01f, .067f, .19f, .012f)
                    repeat(6) { i ->
                        hot.box(sign * .011f, i * .028f - .073f, .021f, .012f, .014f, .009f, .6f)
                    }
                }
            }
            "plate", "layers", "film" -> {
                plate(body)
                if (kind == "layers") {
                    for (s in listOf(-1f, 1f)) {
                        plate(if (s > 0) metal else brass, s * .034f)
                    }
                }
                if (kind != "film") {
                    for (x in listOf(-.062f, .062f)) for (y in listOf(-.077f, .077f)) {
                        dark.box(x, y, if (kind == "plate") .007f else .041f, .01f, .01f, .003f, .785f)
                    }
                }
            }
            "board", "chip", "grid" -> {
                plate(metal, -.012f)
                if (kind == "board") {
                    repeat(11) {
                        val y = it * .012f - .06f
                        brass.box(-.045f, y, 0f, .056f, .003f, .003f)
                        brass.box(0f, y + .008f, 0f, .040f, .003f, .003f, .42f)
                        brass.box(.045f, y + .016f, 0f, .056f, .003f, .003f)
                    }
                } else {
                    repeat(6) { i ->
                        repeat(6) { j ->
                            val tile = if ((i + j) % 4 == 0) hot else if (i % 2 == 0) body else dark
                            tile.box(.024f * i - .060f, .026f * j - .065f, .002f, .02f, .022f, .015f)
                        }
                    }
                    if (kind == "chip") {
                        dark.box(0f, 0f, .014f, .091f, .092f, .021f)
                        brass.box(0f, 0f, .026f, .065f, .065f, .005f)
                    }
                }
                repeat(12) { i -> brass.box(.012f * i - .066f, -.089f, 0f, .006f, .017f, .003f) }
            }
            "page" -> {
                plate(white)
                hot.box(-.042f, .077f, .007f, .043f, .008f, .003f)
                repeat(12) { i ->
                    val w = .128f - .009f * (i % 3)
                    dark.box(-.063f + w / 2, .054f - i * .011f, .008f, w, if (i == 0) .009f else .004f, .003f)
                }
            }
            "coverage", "gaps", "bass", "lead", "chart", "steps" -> {
                val pattern = Afterglow.pattern
                val count = if (kind == "chart") 4 else 16
                repeat(count) { i ->
                    val n = pattern.values.count { i in it }
                    val v = when (kind) {
                        "coverage" -> if (n > 0) 1 else 0
                        "gaps" -> if (n == 0) 1 else 0
                        "bass", "lead" -> if (i in pattern.getValue(kind)) 1 else 0
                        "chart" -> pattern.values.elementAt(i).size
                        else -> n
                    }
                    val height = .008f + v * (if (kind == "chart") .024f else .067f)
                    val width = .174f / count
                    val bin = if (v == 0) metal else if (i % 4 == 0) hot else body
                    bin.box((i - (count - 1) * .5f) * width, height / 2 - .071f, 0f, width * .86f, height, .032f)
                }
            }
            "octave", "detuned", "bassSum", "leadSum", "wave", "decay", "noise", "pulse" -> {
                val rand = kotlin.random.Random(96)
                repeat(60) { i ->
                    val t = i / 59f
                    val v = when (kind) {
                        "octave", "detuned" -> Afterglow.overtone(t * 4.0 * PI, kind == "octave").toFloat()
                        "bassSum", "leadSum" -> Afterglow.tone(t * 4.0 * PI, kind == "bassSum").toFloat()
                        "noise" -> rand.nextFloat() * 2 - 1
                        "decay" -> sin(t * tau * 5) * exp(-3 * t)
                        "pulse" -> if (i % 15 < 3) 1f else 0f
                        else -> sin(t * tau * 2)
                    }
                    body.box(.003f * i - .089f, .04f * v, 0f, .0025f, .006f + .08f * abs(v), .02f)
                }
                white.box(0f, 0f, -.012f, .18f, .002f, .004f)
            }
            else -> error("No detail mesh for $kind")
        }
        return shapes.filterValues { it.indices.isNotEmpty() }
    }
}
