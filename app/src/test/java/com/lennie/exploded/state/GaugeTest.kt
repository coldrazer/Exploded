package com.lennie.exploded.state

import com.lennie.exploded.domain.Gauge
import com.lennie.exploded.domain.PoseEngine
import com.lennie.exploded.domain.Vec3
import com.lennie.exploded.domain.ViewMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
class GaugeTest {
    @Test fun distancesAndAngles() {
        val x = Vec3(1f, 0f, 0f)
        val y = Vec3(0f, 1f, 0f)
        val zero = Vec3.ZERO
        assertEquals(90f, requireNotNull(Gauge.angle(x, zero, y)), .01f)
        assertNull(Gauge.angle(x, x, x))
        val a = PoseEngine.poses(TestSpecs.load("computer"), ViewMode.Free(0f)).first().copy(position = zero)
        val cube = Vec3(.2f, .2f, .2f)
        assertEquals(.8f, Gauge.gap(a, a.copy(position = x), cube, cube), .001f)
        assertEquals(1, Gauge("s", listOf("a", "b", "c")).pick("d").ids.size)
    }
}
