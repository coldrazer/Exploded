package com.lennie.exploded.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ElectronicsLabTest {
    @Test
    fun materialsStayWithinMeshAndRoomBounds() {
        val lab = ElectronicsLab()
        assertEquals(ElectronicsLab.Surface.entries.toSet(), lab.batches.keys)
        for ((surface, mesh) in lab.batches) {
            assertTrue(mesh.vertices.size in 3..65535, "$surface has ${mesh.vertices.size} vertices")
            assertEquals(mesh.vertices.size, mesh.normals.size)
            assertEquals(0, mesh.indices.size % 3)
            assertTrue(mesh.indices.all { it in mesh.vertices.indices })
            assertTrue(mesh.normals.all { it.length() in .999f..1.001f })
            assertTrue(
                mesh.vertices.all { it.x in -5.7f..5.7f && it.y in -.1f..4.01f && it.z in -5.3f..5.3f },
                "$surface",
            )
        }
    }
}
