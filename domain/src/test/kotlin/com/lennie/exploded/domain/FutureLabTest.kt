package com.lennie.exploded.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FutureLabTest {
    @Test
    fun roomGeometryIsBatchedAndFinite() {
        val room = FutureLab()
        assertEquals(FutureLab.Finish.entries.toSet(), room.batches.keys)
        for (mesh in room.batches.values) {
            assertTrue(mesh.vertices.size in 3..65535)
            assertEquals(mesh.vertices.size, mesh.normals.size)
            assertEquals(0, mesh.indices.size % 3)
            assertTrue(mesh.indices.all { it in mesh.vertices.indices })
            assertTrue(mesh.vertices.all { it.maxAbs() <= 8.01f })
            assertTrue(mesh.normals.all { it.length() in .999f..1.001f })
        }
    }
}
