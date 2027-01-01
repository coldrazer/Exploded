package com.lennie.exploded.state

import com.lennie.exploded.domain.BridgeBay
import com.lennie.exploded.domain.PoseEngine
import com.lennie.exploded.domain.SuspensionBridge
import com.lennie.exploded.domain.ViewMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class BridgeExhibitTest {
    private val bridge = TestSpecs.load("golden_gate")

    @Test fun freeViewPreservesAssemblyAndSeparatesDeckLayers() {
        val home = PoseEngine.poses(bridge, ViewMode.Free(0f))
        assertEquals(home, SuspensionBridge.arrange(bridge, home))
        val open = SuspensionBridge.arrange(bridge, PoseEngine.poses(bridge, ViewMode.Free(1f)))
        val positions = open.associate { it.partId to it.position.y }
        val layers = listOf("cables", "hangers", "truck", "deck", "truss", "anchors")
        assertTrue(layers.map(positions::getValue).zipWithNext().all { (a, b) -> a > b })
        assertEquals(SuspensionBridge.spacing("towers"), SuspensionBridge.spacing("piers"))
        assertEquals(SuspensionBridge.spacing("towers"), SuspensionBridge.spacing("saddles"))
    }

    @Test fun pairedHalvesAndBayUseFiniteUploadableMeshes() {
        val meshes = BridgeBay.layers().values.toMutableList()
        for (part in bridge.parts.filter { SuspensionBridge.pivot(it.id) > 0f }) {
            for (side in listOf(-1, 1)) {
                val layers = SuspensionBridge.layers(part.id, side)
                assertTrue(layers.isNotEmpty())
                meshes.addAll(layers.values)
            }
        }
        meshes.forEach { mesh ->
            assertTrue(mesh.vertices.size in 3..65535)
            assertTrue(mesh.vertices.all { it.length().isFinite() })
            assertTrue(mesh.indices.all { it in mesh.vertices.indices })
            assertTrue(mesh.normals.all { abs(it.length() - 1f) < .001f })
        }
    }
}
