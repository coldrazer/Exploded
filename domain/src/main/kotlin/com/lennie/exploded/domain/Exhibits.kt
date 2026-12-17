package com.lennie.exploded.domain

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Teaching graphics are part-local meshes, so they follow rotation, assembly and hand pulls. */
object Exhibits {
    private val pages = listOf("question", "hypothesis", "method", "data", "results", "limits")

    fun layers(model: String, part: Part): Map<ColorToken, PartMesh> {
        val layers = mutableMapOf<ColorToken, PartMesh>()
        fun ink(token: ColorToken) = layers.getOrPut(token) { PartMesh() }
        val body = ink(part.colorToken)
        val dark = ColorToken.RUBBER
        val light = ColorToken.CERAMIC
        val orange = ColorToken.ACCENT
        val size = requireNotNull(part.params.size)
        val face = size[2] * .5f
        fun base() = body.box(0f, 0f, 0f, size[0], size[1], size[2])
        when (model) {
            "song" -> {
                val hits = Afterglow.pattern[part.id].orEmpty()
                ink(dark).box(0f, 0f, -.031f, .66f, .066f, .016f)
                for (s in listOf(-1, 1)) {
                    ink(ColorToken.DARK_METAL).box(0f, .030f * s, 0f, .66f, .005f, .063f)
                }
                repeat(16) { i ->
                    val x = (i - 7.5f) * .041f
                    val h = if (i in hits) .055f else .009f
                    val cell = if (i in hits) body else ink(ColorToken.METAL)
                    ink(ColorToken.DARK_METAL).box(x, 0f, -.014f, .038f, .055f, .018f)
                    cell.box(x, 0f, .014f, .033f, h, .038f)
                    ink(light).box(x, .023f, .034f, if (i % 4 == 0) .024f else .008f, .002f, .003f)
                    if (i in hits) {
                        repeat(9) { j ->
                            val amp = sin((j + 1) * .64f + i) * .024f
                            ink(
                                dark,
                            ).box(
                                x + (j - 4) * .003f,
                                amp * .25f,
                                .034f,
                                .002f,
                                kotlin.math.abs(amp) * .5f + .003f,
                                .003f,
                            )
                        }
                    }
                }
            }
            "golden_gate" -> return SuspensionBridge.layers(part.id)
            "paper" -> {
                base()
                val page = pages.indexOf(part.id)
                for (i in 0..page) ink(orange).box(.126f, .139f - i * .024f, 0f, .014f, .017f, .006f)
                repeat(9) { i -> ink(dark).box(-.118f, .138f - i * .034f, .004f, .006f, .007f, .002f) }
                repeat(3) { i -> ink(ColorToken.METAL).box(0f, -.163f, .002f * i - .002f, .248f, .0008f, .0005f) }
                val pen = ink(dark)
                val accent = ink(if (page % 2 == 0) orange else ColorToken.COPPER)
                accent.box(-.077f, .137f, .005f, .06f, .009f, .002f)
                pen.box(-.018f, .105f, .005f, .178f, .015f, .002f)
                pen.box(-.046f, .082f, .005f, .122f, .011f, .002f)
                repeat(2) { col ->
                    repeat(15) { line ->
                        val width = .095f - ((line * 7 + page + col) % 5) * .004f
                        if (line !in 5..10 || col == 0) {
                            pen.box(-.106f + col * .11f + width / 2, .057f - .013f * line, .005f, width, .004f, .002f)
                        }
                    }
                }
                val counts = Study().analyze(Score()).counts
                counts.forEachIndexed { i, n ->
                    val h = .003f + .019f * (if (page == 4) minOf(1, n) else n)
                    accent.box(.014f + i * .006f, -.076f + h / 2, .006f, .0045f, h, .003f)
                }
                accent.box(.096f, -.14f, .005f, .022f, .008f, .002f)
            }
            "computer" -> {
                base()
                val z = face + .002f
                when (part.id) {
                    "tray", "cover" -> for (sign in listOf(-1, 1)) {
                        ink(ColorToken.METAL).box(sign * .18f, 0f, z, .015f, .43f, .006f)
                        ink(ColorToken.METAL).box(0f, sign * .21f, z, .36f, .015f, .006f)
                    }
                    "board" -> {
                        for (s in listOf(-1f, 1f)) {
                            ink(dark).box(-.04f + s * .046f, .07f, z, .006f, .093f, .012f)
                            ink(dark).box(-.04f, .07f + s * .046f, z, .093f, .006f, .012f)
                        }
                        repeat(10) { i ->
                            ink(ColorToken.BRASS).box(-.139f, i * .014f - .053f, z, .016f, .01f, .013f)
                        }
                        // Copper traces fan out from a socket to the memory and expansion slots.
                        val copper = ink(ColorToken.COPPER)
                        repeat(20) { i ->
                            val y = .035f + i * .0045f
                            copper.box(-.071f, y, z, .115f, .0015f, .002f)
                            copper.box(-.002f, y - .006f, z, .028f, .0015f, .002f, -.5f)
                            copper.box(.051f, y - .012f, z, .083f, .0015f, .002f)
                        }
                        repeat(3) { i ->
                            val x = .096f + i * .017f
                            ink(dark).box(x, .063f, z, .011f, .142f, .006f)
                            ink(light).box(x, .132f, z + .004f, .012f, .012f, .006f)
                        }
                        repeat(2) { i ->
                            ink(dark).box(-.01f, -.122f + i * .022f, z, .219f, .012f, .008f)
                        }
                        repeat(9) { i ->
                            ink(ColorToken.METAL).box(-.13f + .014f * i, .13f, z, .009f, .011f, .012f)
                        }
                        repeat(13) { i ->
                            val x = -.135f + i * .022f
                            ink(ColorToken.BRASS).box(x, -.046f, z, .002f, .094f, .002f)
                            if (i % 3 == 0) ink(dark).box(x, -.07f, z, .034f, .055f, .01f)
                        }
                    }
                    "gpu" -> {
                        repeat(36) { i ->
                            ink(ColorToken.METAL).box(i * .007f - .122f, .039f, .006f, .002f, .005f, .106f)
                        }
                        repeat(26) { i ->
                            ink(ColorToken.BRASS).box(i * .006f - .078f, -.04f, 0f, .0045f, .006f, .005f)
                        }
                        for (x in listOf(-.075f, 0f, .075f)) {
                            repeat(10) { i ->
                                val angle = i * PI.toFloat() / 5
                                ink(
                                    ColorToken.METAL,
                                ).box(x + .019f * cos(angle), .019f * sin(angle), z, .025f, .009f, .005f, angle + .4f)
                            }
                            ink(orange).box(x, 0f, z, .015f, .015f, .005f)
                        }
                    }
                    "cpu" -> {
                        for (i in 0..9) for (j in 0..9) {
                            ink(
                                ColorToken.BRASS,
                            ).box((i - 4.5f) * .007f, (j - 4.5f) * .007f, -face, .003f, .003f, .006f)
                        }
                        ink(dark).box(0f, 0f, z, .065f, .065f, .004f)
                        ink(ColorToken.BRASS).box(0f, 0f, z + .003f, .044f, .044f, .003f)
                        ink(ColorToken.COPPER).box(0f, 0f, z + .009f, .079f, .078f, .009f)
                        repeat(19) { i ->
                            ink(ColorToken.METAL).box(i * .004f - .036f, 0f, z + .028f, .0018f, .074f, .03f)
                        }
                    }
                    "psu" -> repeat(14) {
                        ink(dark).box(it * .014f - .09f, 0f, z, .007f, .056f, .006f)
                    }
                    "memory" -> repeat(5) {
                        ink(dark).box(0f, it * .028f - .056f, z, .031f, .021f, .005f)
                    }
                    "ssd" -> repeat(3) { ink(dark).box(it * .03f - .03f, 0f, z, .024f, .02f, .004f) }
                    else -> ink(light).box(0f, 0f, z, .01f, .01f, .003f)
                }
            }
            else -> base()
        }
        return layers.filterValues { it.indices.isNotEmpty() }
    }
}
