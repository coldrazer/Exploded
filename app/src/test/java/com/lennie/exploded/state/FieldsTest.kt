package com.lennie.exploded.state

import com.lennie.exploded.domain.Bench
import com.lennie.exploded.domain.Fields
import com.lennie.exploded.domain.PoseEngine
import com.lennie.exploded.domain.ViewMode
import org.junit.Assert.assertTrue
import org.junit.Test

class FieldsTest {
    @Test fun fieldRoutesTrackTheModel() {
        for (id in Bench.subjects) {
            val poses = PoseEngine.poses(TestSpecs.load(id), ViewMode.Free(.5f))
            for (name in Fields.options(id)) {
                val f = Fields.field(name, Bench())
                assertTrue(f.weights.keys.all { key -> poses.any { it.partId == key } })
                assertTrue(f.markers(poses, .3f).all { it.x.isFinite() })
                assertTrue(f.markers(poses, .3f) != f.markers(poses, .6f))
            }
        }
        assertTrue(Fields.peaks.values.all { it in 1..4000 })
    }
}
