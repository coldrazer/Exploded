package com.lennie.exploded.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PanoramaTest {
    @Test
    fun sphereClosesAtMeridianAndBothPoles() {
        val sphere = Panorama(-.1)
        val rings = sphere.vertices.chunked(sphere.columns + 1)
        for (ring in rings) {
            assertEquals(ring.first().direction, ring.last().direction)
            assertEquals(0f, ring.first().u)
            assertEquals(1f, ring.last().u)
        }
        assertTrue(rings.first().all { it.direction.y == 1f && it.v == 1f })
        assertTrue(rings.last().all { it.direction.y == -1f && it.v == 0f })
    }

    @Test
    fun allTrianglesFaceTheViewerAndCoverTheWholeGrid() {
        val sphere = Panorama()
        assertEquals(6 * sphere.columns * (sphere.rows - 1), sphere.indices.size)
        sphere.indices.chunked(3).forEach { triangle ->
            val (a, b, c) = triangle.map { sphere.vertices[it].direction }
            assertTrue((((b - a) cross (c - a)) dot a) < 0f)
        }
    }
}
