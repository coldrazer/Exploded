package com.lennie.exploded.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LibraryTest {
    @Test
    fun materialsStayWithinMeshAndRoomBounds() {
        val library = Library()
        assertEquals(Library.Surface.entries.toSet(), library.batches.keys)
        for ((surface, mesh) in library.batches) {
            assertTrue(mesh.vertices.size in 3..65535, "$surface has ${mesh.vertices.size} vertices")
            assertEquals(mesh.vertices.size, mesh.normals.size)
            assertEquals(0, mesh.indices.size % 3)
            assertTrue(mesh.indices.all { it in mesh.vertices.indices })
            assertTrue(mesh.normals.all { it.length() in .999f..1.001f })
            assertTrue(
                mesh.vertices.all { it.x in -13f..13f && it.y in -.2f..7.5f && it.z in -13f..13f },
                "$surface",
            )
        }
    }
}
