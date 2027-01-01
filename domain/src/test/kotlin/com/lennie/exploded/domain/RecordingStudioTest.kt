package com.lennie.exploded.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RecordingStudioTest {
    @Test
    fun materialsStayWithinMeshAndRoomBounds() {
        val studio = RecordingStudio()
        assertEquals(RecordingStudio.Surface.entries.toSet(), studio.batches.keys)
        for ((surface, mesh) in studio.batches) {
            assertTrue(mesh.vertices.size in 3..65535, "$surface has ${mesh.vertices.size} vertices")
            assertEquals(mesh.vertices.size, mesh.normals.size)
            assertEquals(0, mesh.indices.size % 3)
            assertTrue(mesh.indices.all { it in mesh.vertices.indices })
            assertTrue(mesh.normals.all { it.length() in .999f..1.001f })
            assertTrue(
                mesh.vertices.all { it.x in -5f..8f && it.y in -.2f..4.1f && it.z in -5f..8f },
                "$surface",
            )
        }
    }
}
