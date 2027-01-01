package com.lennie.exploded.domain

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** A non-interactive cutaway of the bay, centred around the waterline. */
object BridgeBay {
    const val WATER = "#086273"
    const val RIPPLE = "#247A86"
    const val WATERLINE = -.186f

    fun layers(): Map<String, PartMesh> {
        val random = Random(1937)
        val surfaces = mutableMapOf<String, PartMesh>()
        fun paint(hex: String) = surfaces.getOrPut(hex) { PartMesh() }
        val foam = paint("#B5E3D9")
        val deep = paint(WATER)
        val glint = paint(RIPPLE)
        val rock = paint("#786650")
        val grass = paint("#8E8548")
        val sage = paint("#626739")
        paint("#263444").box(0f, -26f, 0f, 984f, 9f, 310f)
        deep.box(0f, -12f, 0f, 980f, 21f, 306f)
        fun wave(i: Int, j: Int): Vec3 {
            val x = -490 + i * 10 + if (i in 1..97) random.nextFloat() * 7 - 3.5f else 0f
            val z = -153 + j * 4.5f + if (j in 1..67) random.nextFloat() * 3 - 1.5f else 0f
            val y = sin(x * .07f + z * .52f) * .6f + cos(z * .31f + i) * .45f + random.nextFloat() * .8f
            return v(x, y, z)
        }
        var row = List(99) { wave(it, 0) }
        for (j in 1..68) {
            val next = List(99) { wave(it, j) }
            repeat(98) { i ->
                val a = row[i]
                val b = next[i]
                val shore = abs(a.x) > 336 || abs(abs(a.x) - 275) < 56 && abs(a.z) < 92
                val water = if (a.y > 1.16f || shore && random.nextFloat() < .32f) glint else deep
                water.quad(a, b, next[i + 1], row[i + 1])
                if (random.nextFloat() < (if (shore) .44f else .062f)) {
                    foam.box(a.x, 1.85f, a.z, 2f + 8f * random.nextFloat(), .3f, .76f)
                }
            }
            row = next
        }

        // Irregular headlands with a rocky tide line and low scrub above.
        for (s in listOf(-1, 1)) {
            fun ridge(i: Int, j: Int): Vec3 {
                val z = j * 9 - 153
                val t = i / 12f
                val edge = 329 + 15 * sin(j * .41f) + random.nextFloat() * 16
                val x = edge + (490 - edge) * t
                val coast = 1f - .8f * (abs(z) / 153f) * (abs(z) / 153f)
                val y = -8 + t * coast * (165 + 13 * cos(j * .43f)) + random.nextFloat() * 9
                return v(s * x, y, z)
            }
            var strip = List(35) { ridge(0, it) }
            for (i in 1..12) {
                val next = List(35) { ridge(i, it) }
                repeat(34) { j ->
                    val a = strip[j]
                    val b = strip[j + 1]
                    val c = next[j + 1]
                    val d = next[j]
                    val mesh = when {
                        i < 5 || random.nextFloat() < .21f -> rock
                        random.nextBoolean() -> grass
                        else -> sage
                    }
                    if (s == 1) mesh.quad(a, b, c, d) else mesh.quad(d, c, b, a)
                    if (a.y > 1 && random.nextFloat() < .52f) {
                        val shrub = if (i > 6) sage else rock
                        with(Piece()) { shrub.bead(a, 3 + random.nextFloat() * 7, 6) }
                    }
                    if (i == 12) {
                        val e = c.copy(y = -6f)
                        val f = d.copy(y = -6f)
                        if (s == 1) rock.quad(d, c, e, f) else rock.quad(f, e, c, d)
                    }
                }
                for (j in listOf(0, 34)) {
                    val a = strip[j]
                    val b = next[j]
                    val c = b.copy(y = -6f)
                    val d = a.copy(y = -6f)
                    if ((j == 0) == (s == 1)) rock.quad(a, b, c, d) else rock.quad(d, c, b, a)
                }
                strip = next
            }
        }
        surfaces.values.forEach { mesh -> mesh.vertices.replaceAll { it * .001f } }
        return surfaces
    }
}
