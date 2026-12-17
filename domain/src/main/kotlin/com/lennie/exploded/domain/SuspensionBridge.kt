package com.lennie.exploded.domain

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/** Section through the suspended spans, with vertical exaggeration for a tabletop volume. */
object SuspensionBridge {
    private fun height(x: Float): Float {
        val t = abs(x) / .275f
        return if (t <= 1) .017f + .193f * t * t else .21f - (abs(x) - .275f) * 1.64f
    }
    fun layers(id: String): Map<ColorToken, PartMesh> {
        val meshes = mutableMapOf<ColorToken, PartMesh>()
        fun ink(c: ColorToken) = meshes.getOrPut(c) { PartMesh() }
        val red = ink(ColorToken.COPPER)
        val trim = ink(ColorToken.ACCENT)
        val white = ink(ColorToken.CERAMIC)
        val grey = ink(ColorToken.DARK_METAL)
        fun beam(mesh: PartMesh, x: Float, y: Float, u: Float, v: Float, z: Float, w: Float) {
            mesh.box((x + u) / 2, (y + v) / 2, z, hypot(u - x, v - y) + w * .2f, w, w, atan2(v - y, u - x))
        }
        val sides = listOf(-1f, 1f)
        when (id) {
            "truck" -> {
                trim.box(-.007f, 0f, 0f, .034f, .023f, .025f)
                white.box(.017f, -.003f, 0f, .014f, .016f, .025f)
                grey.box(.02f, .002f, 0f, .012f, .008f, .026f)
                with(Piece()) {
                    for (x in listOf(-.017f, -.007f, .017f)) {
                        grey.pipe(v(x, -.014, -.015), v(x, -.014, .015), .005, n = 14)
                        white.pipe(v(x, -.014, -.016), v(x, -.014, .016), .002, n = 10)
                    }
                }
                for (s in sides) white.box(.024f, -.005f, .008f * s, .002f, .0025f, .005f)
            }
            "deck" -> {
                grey.box(0f, 0f, 0f, .84f, .012f, .088f)
                for (i in -2..2) repeat(32) {
                    white.box((it - 15.5f) * .026f, .0065f, i * .014f, .013f, .001f, .0016f)
                }
                for (s in sides) {
                    red.box(0f, .007f, s * .043f, .84f, .007f, .003f)
                    red.box(0f, .016f, s * .043f, .84f, .002f, .002f)
                    repeat(81) { red.box(it * .0104f - .416f, .012f, s * .043f, .0014f, .008f, .002f) }
                    repeat(15) { i ->
                        val x = i * .057f - .399f
                        grey.box(x, .023f, s * .04f, .0014f, .032f, .0014f)
                        white.box(x, .04f, s * .038f, .003f, .002f, .006f)
                    }
                }
            }
            "truss" -> for (s in sides) {
                val z = s * .044f
                sides.forEach { red.box(0f, it * .014f, z, .84f, .004f, .005f) }
                repeat(42) {
                    val x = it * .02f - .42f
                    val y = if (it % 2 == 0) .014f else -.014f
                    beam(trim, x, y, x + .02f, -y, z, .003f)
                    if (it % 2 == 0) red.box(x, 0f, z, .003f, .029f, .004f)
                }
            }
            "cables", "hangers" -> for (s in sides) {
                val z = s * .046f
                for ((start, end, count) in listOf(
                    Triple(-.42f, -.275f, 8),
                    Triple(-.275f, .275f, 32),
                    Triple(.275f, .42f, 8),
                )) {
                    repeat(count) {
                        val x = start + (end - start) * it / count
                        val u = start + (end - start) * (it + 1) / count
                        val y = height(x)
                        if (id == "cables") {
                            beam(trim, x, y - .10f, u, height(u) - .10f, z, .008f)
                            red.box(x, y - .10f, z, .004f, .012f, .011f)
                        } else if (y > -.021f) {
                            red.box(x, (y - .024f) / 2 - .084f, z, .0024f, y + .024f, .0024f)
                        }
                    }
                }
            }
            "towers" -> for (s in sides) {
                val x = s * .275f
                for (d in sides) {
                    val z = d * .059f
                    red.box(x, 0f, z, .03f, .36f, .027f)
                    for (i in -1..1) trim.box(x + i * .010f, 0f, z + d * .014f, .003f, .352f, .003f)
                    red.box(x, -.151f, z, .036f, .057f, .036f)
                    trim.box(x, .174f, z, .035f, .014f, .032f)
                }
                for (i in 0..5) {
                    val y = -.126f + i * .058f
                    red.box(x, y, 0f, .025f, .012f, .12f)
                    trim.box(x, y - .006f, 0f, .027f, .003f, .12f)
                    for (d in sides) {
                        red.box(x, y - .012f, d * .038f, .022f, .012f, .02f)
                        grey.box(x, y, d * .02f, .026f, .004f, .016f)
                    }
                }
            }
            "saddles" -> for (s in sides) for (d in sides) {
                grey.box(s * .275f, 0f, d * .048f, .038f, .016f, .03f)
                ink(ColorToken.BRASS).box(s * .275f, .009f, d * .048f, .024f, .011f, .025f)
            }
            "piers", "anchors" -> for (s in sides) {
                val pier = id == "piers"
                val x = s * if (pier) .275f else .421f
                white.box(x, 0f, 0f, .056f, .09f, .163f)
                grey.box(x, -.041f, 0f, .074f, .018f, .18f)
                grey.box(x, .043f, 0f, .063f, .014f, .168f)
                repeat(5) { grey.box(x, it * .014f - .027f, 0f, .0565f, .001f, .164f) }
                if (pier) {
                    for (d in sides) {
                        red.box(x, .054f, d * .059f, .043f, .012f, .042f)
                        grey.box(x, .051f, d * .059f, .05f, .006f, .05f)
                    }
                }
                if (!pier) for (d in sides) red.box(x, .05f, d * .047f, .026f, .017f, .025f)
            }
        }
        return meshes.filterValues { it.indices.isNotEmpty() }
    }
}
