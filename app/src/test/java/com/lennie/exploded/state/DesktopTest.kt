package com.lennie.exploded.state

import com.lennie.exploded.domain.Bench
import com.lennie.exploded.domain.Desktop
import com.lennie.exploded.domain.Fields
import com.lennie.exploded.domain.MotionEngine
import com.lennie.exploded.domain.PoseEngine
import com.lennie.exploded.domain.Vec3
import com.lennie.exploded.domain.ViewMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopTest {
    private val pc = TestSpecs.load("computer")
    private val home = PoseEngine.poses(pc, ViewMode.Free(0f))

    @Test fun freeViewSeparatesNinePartsAndPreservesIndividualPulls() {
        assertEquals(home, Desktop.arrange(pc, home))
        val mode = ViewMode.Free(1f)
        val spread = Desktop.arrange(pc, PoseEngine.poses(pc, mode))
        val pulled = Desktop.arrange(pc, PoseEngine.poses(pc, mode, mapOf("ssd" to .02f)))
        assertEquals(9, spread.map { it.position }.distinct().size)
        assertEquals(1.6f, Desktop.exhibitScale(1f), .0001f)
        assertEquals(Desktop.displayScale(pc, home), Desktop.exhibitScale(0f), .0001f)
        spread.zip(pulled).forEach { (a, b) ->
            val movement = (a.position - b.position).length()
            assertEquals(if (a.partId == "ssd") .02f else 0f, movement, .0001f)
        }
        val fan = Desktop.present(spread, 1f).single { it.partId == "fan" }
        val axis = fan.rotation.rotate(Vec3(0f, 1f, 0f))
        assertTrue(axis.z > .8f)
    }

    @Test fun guidedAssemblyKeepsRoomForScatteredChallengeParts() {
        val scales = (0..20).map { step ->
            Desktop.displayScale(pc, PoseEngine.poses(pc, ViewMode.Free(step / 20f)))
        }
        assertTrue(scales.first() >= 2f)
        assertTrue(scales.zipWithNext().all { (a, b) -> a > b })
        assertEquals(1f, scales.last(), .0001f)
        val challenge = PoseEngine.poses(pc, ViewMode.Challenge(emptySet()))
        assertEquals(1f, Desktop.displayScale(pc, challenge), .0001f)
    }

    @Test fun intakeStaysAxialAndRotorsClearTheirBezels() {
        val fan = MotionEngine.apply(pc, home, .25f).single { it.partId == "fan" }
        val axis = fan.rotation.rotate(Vec3(0f, 1f, 0f))
        assertEquals(1f, axis.x, .0001f)
        assertEquals(3, Desktop.fans("gpu").size)
        assertEquals(3, Desktop.fans("tray").size)
        for (f in Desktop.fans("gpu") + Desktop.fans("tray")) {
            val rotor = Desktop.rotor(f.radiusMm)
            assertTrue(rotor.vertices.size in 3..65535)
            assertTrue(rotor.vertices.all { it.copy(z = 0f).length() < (f.radiusMm + 1) * .001f })
            assertTrue(rotor.normals.all { it.length() in .999f..1.001f })
        }
    }

    @Test fun airflowStartsAtIntakeAndExitsThroughRoof() {
        val points = Fields.field("Case airflow", Bench()).markers(home, 0f)
        assertEquals(home.single { it.partId == "fan" }.position, points.first())
        assertTrue(points.last().y > .22f)
    }
}
