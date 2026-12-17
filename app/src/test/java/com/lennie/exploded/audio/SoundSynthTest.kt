package com.lennie.exploded.audio

import com.lennie.exploded.domain.ColorToken
import com.lennie.exploded.state.SoundKind
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class SoundSynthTest {

    private val rate = SoundSynth.SAMPLE_RATE

    private fun peak(pcm: ShortArray) = pcm.maxOf { abs(it.toInt()) }

    /** Zero crossings per second over the first 50 ms: a cheap brightness measure. */
    private fun brightness(pcm: ShortArray): Float {
        val n = minOf(pcm.size, rate / 20)
        var crossings = 0
        for (i in 1 until n) if ((pcm[i - 1] < 0) != (pcm[i] < 0)) crossings++
        return crossings / (n.toFloat() / rate)
    }

    /** Seconds until the signal stays under 5% of its peak. */
    private fun ringSeconds(pcm: ShortArray): Float {
        val limit = peak(pcm) * 0.05f
        val last = pcm.indexOfLast { abs(it.toInt()) > limit }
        return last.toFloat() / rate
    }

    @Test
    fun `every sound renders, is short, and never clips`() {
        SoundKind.entries.forEach { kind ->
            (ColorToken.entries + listOf(null)).forEach { material ->
                val pcm = SoundSynth.render(kind, material)
                assertTrue("$kind/$material empty", pcm.isNotEmpty())
                assertTrue("$kind/$material too long", pcm.size < rate * 3)
                val p = peak(pcm)
                assertTrue(
                    "$kind/$material peak $p",
                    p in (Short.MAX_VALUE * 0.6f).toInt()..(Short.MAX_VALUE * SoundSynth.PEAK + 1).toInt(),
                )
            }
        }
    }

    @Test
    fun `materials sound like themselves`() {
        val glass = SoundSynth.render(SoundKind.SELECT, ColorToken.GLASS)
        val metal = SoundSynth.render(SoundKind.SELECT, ColorToken.METAL)
        val rubber = SoundSynth.render(SoundKind.SELECT, ColorToken.RUBBER)
        val plastic = SoundSynth.render(SoundKind.SELECT, ColorToken.PLASTIC)
        // Glass pings highest, rubber thuds lowest.
        assertTrue(brightness(glass) > brightness(metal))
        assertTrue(brightness(metal) > brightness(rubber))
        // Glass and metal ring; rubber and plastic stop almost at once.
        assertTrue(ringSeconds(glass) > 0.5f)
        assertTrue(ringSeconds(metal) > 3 * ringSeconds(plastic))
        assertTrue(ringSeconds(rubber) < 0.25f)
    }

    @Test
    fun `rendering is deterministic, so cached and fresh sounds match`() {
        assertArrayEquals(
            SoundSynth.render(SoundKind.PLACE, ColorToken.RUBBER),
            SoundSynth.render(SoundKind.PLACE, ColorToken.RUBBER),
        )
    }

    @Test
    fun `silence stays silent`() {
        assertEquals(0, peak(SoundSynth.toPcm(FloatArray(100))))
    }

    @Test
    fun `the mixer sums overlapping sounds, limits to 16 bits and drops finished ones`() {
        val m = SoundMixer(maxVoices = 2)
        assertFalse(m.active)
        m.add(ShortArray(3) { 30_000 })
        m.add(ShortArray(6) { 10_000 })
        val out = ShortArray(4)
        m.mix(out)
        assertArrayEquals(shortArrayOf(Short.MAX_VALUE, Short.MAX_VALUE, Short.MAX_VALUE, 10_000), out)
        m.mix(out)
        assertArrayEquals(shortArrayOf(10_000, 10_000, 0, 0), out)
        assertFalse(m.active)
        // The oldest voice is dropped past the limit.
        m.add(ShortArray(2) { 1 })
        m.add(ShortArray(2) { 2 })
        m.add(ShortArray(2) { 4 })
        m.mix(out)
        assertEquals(6, out[0].toInt())
    }
}
