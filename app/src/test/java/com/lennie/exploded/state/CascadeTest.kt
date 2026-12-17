package com.lennie.exploded.state

import com.lennie.exploded.domain.Cascade
import com.lennie.exploded.domain.PoseEngine
import com.lennie.exploded.domain.ViewMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CascadeTest {
    @Test fun rewindEverySequence() {
        for (id in Cascade.cases.keys) {
            val poses = PoseEngine.poses(TestSpecs.load(id), ViewMode.Free(0f))
            for (i in 0..3) {
                val f = Cascade(id).seek(i, true)
                assertEquals(i, poses.zip(f.deform(poses, .1f)).count { it.first != it.second })
                assertEquals(poses, f.seek(-1).deform(poses, .3f))
                assertTrue(f.running == (i < 3))
            }
        }
        assertEquals(listOf(0, 100, 0, 0), Cascade("song").seek(3).mix().levels)
    }
}
