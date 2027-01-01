package com.lennie.exploded.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HangarTest {
    @Test
    fun batchesFitTheRendererAndStayInsideTheHangar() {
        val room = Hangar()
        assertEquals(Hangar.Surface.entries.toSet(), room.batches.keys)
        for ((surface, mesh) in room.batches) {
            assertTrue(mesh.vertices.size in 3..65535, "$surface has ${mesh.vertices.size} vertices")
            assertEquals(mesh.vertices.size, mesh.normals.size)
            assertEquals(0, mesh.indices.size % 3)
            assertTrue(mesh.indices.all { it in mesh.vertices.indices })
            assertTrue(
                mesh.vertices.all { it.x in -15.2f..15.2f && it.y in -.2f..12.1f && it.z in -27.2f..12.2f },
                "$surface",
            )
            assertTrue(mesh.normals.all { it.length() in .999f..1.001f })
        }
    }
}
