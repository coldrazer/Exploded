package com.lennie.exploded.domain

import kotlin.math.PI
import kotlin.math.sin

/** A second, independent camera for the actual component triangles and illustrated scale references. */
object InspectionLens {
    data class Face(val a: Vec3, val b: Vec3, val c: Vec3, val light: Float)
    fun project(d: Detail, angle: Float): List<Face> {
        val part = d.scene.parts[d.selected]
        val rotation = Quat4.fromEulerDegrees(18f, angle, 0f)
        val scale = .47f / PoseEngine.boundingRadius(part).coerceAtLeast(.001f)
        val out = mutableListOf<Face>()
        for (mesh in d.drawing.layers(part).values) {
            val v = mesh.vertices.map { rotation.rotate(it) * scale }
            for (i in mesh.indices.indices step 3) {
                val a = v[mesh.indices[i]]
                val b = v[mesh.indices[i + 1]]
                val c = v[mesh.indices[i + 2]]
                val normal = ((b - a) cross (c - a)).normalized()
                val light = kotlin.math.abs(normal dot Vec3(.3f, .5f, .81f))
                out.add(Face(a, b, c, light.coerceIn(.05f, 1f)))
            }
        }
        return out.sortedBy { it.a.z + it.b.z + it.c.z }
    }

    fun reference(key: String, level: Int): String = when {
        level < 4 -> "${1 shl level}×  ·  diagram scale"
        key.startsWith(
            "song_",
        ) -> if (level == 4) "Example · 1 ms of a 1 kHz tone" else "Example · 48 samples at 48 kHz"
        key.startsWith("paper_") -> if (level == 4) "Example · 0.5 mm of print" else "Example · cellulose chain"
        level == 4 -> "Example · 100 µm grain field"
        key.startsWith("computer_") -> "Example · silicon crystal lattice"
        else -> "Example · metal crystal lattice"
    }
    fun wave(i: Int) = sin(2 * PI * i / 48).toFloat()
}
