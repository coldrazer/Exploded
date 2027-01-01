package com.lennie.exploded.state

import com.lennie.exploded.domain.HandAssembly
import com.lennie.exploded.domain.Quat4
import com.lennie.exploded.domain.TrayLayout
import com.lennie.exploded.domain.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TrayTest {
    @Test fun layoutRoundTripsAndRejectsCrossSubjectLoads() {
        val spec = TestSpecs.load("jet_engine")
        val h = HandAssembly(spec)
        h.arrange(HandAssembly.Frame(Quat4.IDENTITY, 1f, Vec3.ZERO, .4f), true)
        val layout = h.snapshot(.4f to .1f)
        assertEquals(spec.parts.size, layout.loose.map { it.position }.distinct().size)
        assertNull(TrayLayout.read("bad", spec))
        assertNull(TrayLayout.read(layout.encode(), TestSpecs.load("song")))
        val other = HandAssembly(spec)
        other.restore(requireNotNull(TrayLayout.read(layout.encode(), spec)))
        assertEquals(layout, other.snapshot(.4f to .1f))
    }
}
