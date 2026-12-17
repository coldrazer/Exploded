package com.lennie.exploded.state

import com.lennie.exploded.domain.JointSolver
import com.lennie.exploded.domain.PoseEngine
import com.lennie.exploded.domain.Vec3
import com.lennie.exploded.domain.ViewMode
import org.junit.Assert.assertTrue
import org.junit.Test

class JointTest {
    @Test fun sweepAndThreeJointTypes() {
        val x = Vec3(1f, 0f, 0f)
        assertTrue(JointSolver.limit(Vec3.ZERO, x, x * .5f, .1f) in 0.39f..0.4f)
        assertTrue(JointSolver.limit(Vec3.ZERO, x, x * 2f, .1f) == 1f)
        val s = TestSpecs.load("computer")
        val poses = PoseEngine.poses(s, ViewMode.Free(0f))
        for (p in s.parts.filter { it.id in setOf("memory", "cover", "cpu") }) {
            val home = poses.first { it.partId == p.id }
            val target = home.position + x * .03f
            val joint = JointSolver.guide(p, home, home, target, home.rotation, 1f)
            assertTrue(joint.cue != null)
            if (p.id == "cover") assertTrue(joint.rotation != home.rotation)
            if (p.id == "memory") assertTrue(joint.position == home.position)
            val screw = JointSolver.guide(p.copy(name = "Threads"), home, home, target, home.rotation, 1f)
            assertTrue(screw.rotation != home.rotation)
        }
    }
}
