package com.lennie.exploded.state

import com.lennie.exploded.domain.TimeDial
import org.junit.Assert.assertEquals
import org.junit.Test

class TimeDialTest {
    @Test fun reverseFreezeWrapAndCompare() {
        val dial = TimeDial("fan", .1f, 0, -1f)
        val frozen = dial.play(0f, 500000000, 2f)
        assertEquals(.85f, frozen.cycle(900000000, 2f), .0001f)
        assertEquals(.855f, frozen.play(.01f, 0, 2f).cycle(1000000000, 2f), .0001f)
        assertEquals(.85f, frozen.step(1).step(-1).position, .0001f)
        val marks = frozen.capture(true, .3f).capture(false, .7f)
        assertEquals(.3f, marks.a)
        assertEquals(.7f, marks.b)
    }
}
