package com.lennie.exploded.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BayPierTest {
    @Test
    fun materialsStayWithinMeshAndRoomBounds() {
        val pier = BayPier()
        assertEquals(BayPier.Surface.entries.toSet(), pier.batches.keys)
        for ((surface, mesh) in pier.batches) {
            assertTrue(mesh.vertices.size in 3..65535, "$surface has ${mesh.vertices.size} vertices")
            assertEquals(mesh.vertices.size, mesh.normals.size)
            assertEquals(0, mesh.indices.size % 3)
            assertTrue(mesh.indices.all { it in mesh.vertices.indices })
            assertTrue(mesh.normals.all { it.length() in .999f..1.001f })
            assertTrue(
                mesh.vertices.all { it.x in -28f..28f && it.y in -3f..5f && it.z in -28f..28f },
                "$surface",
            )
        }
    }
}
