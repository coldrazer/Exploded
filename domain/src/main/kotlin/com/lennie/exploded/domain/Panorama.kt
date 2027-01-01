package com.lennie.exploded.domain

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Unit sphere with inward winding, bottom-origin UVs and a duplicated wrap meridian. */
class Panorama(yawTurns: Double = 0.0) {
    data class Vertex(val direction: Vec3, val u: Float, val v: Float)

    val columns = 128
    val rows = 64
    val vertices = mutableListOf<Vertex>()
    val indices = mutableListOf<Int>()

    init {
        for (row in 0..rows) {
            val v = row.toFloat() / rows
            val latitude = PI * (.5 - v)
            val ring = if (row == 0 || row == rows) 0.0 else cos(latitude)
            for (column in 0..columns) {
                val u = column.toFloat() / columns
                // Duplicate the first meridian with u=1 so no triangle crosses the texture boundary.
                val longitude = 2 * PI * ((column % columns).toDouble() / columns - .5 - yawTurns)
                val x = (ring * sin(longitude)).toFloat()
                val y = sin(latitude).toFloat()
                val z = (-ring * cos(longitude)).toFloat()
                vertices.add(Vertex(Vec3(x, y, z), u, 1f - v))
                if (column == columns || row == rows) continue
                val a = row * (columns + 1) + column
                val b = a + columns + 1
                if (row > 0) indices.addAll(listOf(a, b, a + 1))
                if (row < rows - 1) indices.addAll(listOf(a + 1, b, b + 1))
            }
        }
    }
}
