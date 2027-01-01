package com.lennie.exploded.state

import com.lennie.exploded.domain.PoseEngine
import com.lennie.exploded.domain.Quat4
import com.lennie.exploded.domain.RotorMeshes
import com.lennie.exploded.domain.Turbofan
import com.lennie.exploded.domain.Vec3
import com.lennie.exploded.domain.ViewMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class TurbofanTest {
    @Test
    fun explodedPartsFitIndividualCellsAtHomeOrientation() {
        val spec = TestSpecs.load("jet_engine")
        val home = PoseEngine.poses(spec, ViewMode.Free(0f))
        assertEquals(home, Turbofan.arrange(spec, home))
        assertEquals(28, spec.parts.size)
        assertEquals(spec.parts.map { it.id }.sorted(), spec.steps.flatMap { it.partIds }.sorted())
        val tray = Turbofan.arrange(spec, PoseEngine.poses(spec, ViewMode.Free(1f)))
        val view = Quat4.axisAngle(Vec3(1f, 0f, 0f), Turbofan.PITCH) *
            Quat4.axisAngle(Vec3(0f, 1f, 0f), Turbofan.YAW)
        val center = PoseEngine.fit(spec, 1f).center
        Turbofan.present(tray, 1f).forEachIndexed { index, pose ->
            val p = view.rotate(pose.position - center)
            assertEquals((index % 7 - 3) * .164f * .924f, p.x, .0001f)
            assertEquals((1.5f - index / 7) * .154f + .01f, p.y, .0001f)
            val rotation = view * pose.rotation
            val size = Turbofan.scale(pose.partId, 1f)
            for (layer in RotorMeshes.layers(spec.id, spec.parts[index]).values) {
                val points = layer.vertices.map { rotation.rotate(it) * size }
                val w = points.maxOf { abs(it.x) }
                val h = points.maxOf { abs(it.y) }
                assertTrue("${pose.partId} width $w height $h", w < .0757f && h < .077f)
            }
        }
    }
}
