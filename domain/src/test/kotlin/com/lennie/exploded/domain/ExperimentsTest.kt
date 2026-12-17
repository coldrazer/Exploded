package com.lennie.exploded.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ExperimentsTest {
    @Test fun bothSpoolsBalanceAtEveryOperatingPoint() {
        for (throttle in 25..100 step 5) for (ratio in 1..8) for (eta in 80..94 step 2) {
            val e = Engine(throttle, ratio, eta)
            assertEquals(e.high - e.low, e.burner - e.hpt, 1e-8)
            assertEquals(e.low - e.fan + (ratio + 1) * (e.fan - 288), e.hpt - e.lpt, 1e-8)
            if (e.exitRatio <= 1) {
                assertEquals(null, e.thrust)
                assertEquals(0.0, e.core)
            } else {
                val thrust = requireNotNull(e.thrust)
                assertTrue(thrust.isFinite() && thrust > 0)
            }
        }
    }

    @Test fun pressureRiseCostsMoreAtLowEfficiency() {
        assertTrue(Engine(efficiency = 80).high > Engine(efficiency = 94).high)
        assertTrue(requireNotNull(Engine(100).thrust) > requireNotNull(Engine(25).thrust))
        assertEquals(null, Engine(55, 8, 80).thrust)
    }

    @Test fun frameThroughputIsSetBySlowestStage() {
        assertEquals("cpu", Workload(drawCalls = 8000).limit)
        assertEquals("gpu", Workload(pixels = 2160).limit)
        assertEquals("ssd", Workload(stream = 60).limit)
        assertEquals("memory", Workload(channels = 1).limit)
        assertEquals(50.0, Workload(stream = 60).fps)
    }

    @Test fun allHeadsRespectCausalityAndNormalize() {
        for (local in listOf(true, false)) for (q in 0..4) {
            val d = Decoder(local = local, query = q)
            assertEquals(1.0, d.weights[q].sum(), 1e-10)
            assertTrue(d.weights[q].drop(q + 1).all { it == 0.0 })
            assertTrue(d.copy(causal = false).weights[q].all { it > 0.0 })
            assertEquals(1.0, d.probs.sum(), 1e-10)
        }
    }

    @Test fun temperatureChangesSamplingButNotAttention() {
        val cool = Decoder(temperature = 2)
        val warm = cool.copy(temperature = 20)
        assertTrue(cool.entropy < warm.entropy)
        assertEquals(cool.weights, warm.weights)
        assertEquals("mat", warm.words[warm.best])
        val dog = warm.copy(dog = true)
        assertEquals("bed", dog.words[dog.best])
    }

    @Test fun phaseNullConservesMassAndIsIndependentOfInitialBassShift() {
        val original = Study().analyze(Score())
        assertEquals(13, original.coverage)
        assertEquals(6, original.collisions)
        for (n in 0..15) {
            val e = Study(shift = n).analyze(Score())
            assertEquals(original.distribution, e.distribution)
            assertEquals(4096, e.distribution.sum())
            assertTrue(e.tail in 0.0..1.0)
        }
    }

    @Test fun deletingCoincidentNotesDoesNotCreateGaps() {
        val score = Score().toggle(2, 0)
        val edited = Study().analyze(score)
        assertEquals(13, edited.coverage)
        assertEquals(18, edited.counts.sum())
        assertEquals(Score(), score.toggle(2, 0))
        assertEquals(14, Study(excluded = 0).analyze(score).counts.sum())
    }

    @Test fun silentAndDensePatternsAreSupported() {
        val silent = Score(tracks = List(4) { 0 })
        val dense = Score(tracks = List(4) { 65535 })
        assertEquals(1.0, Study().analyze(silent).tail)
        assertEquals(4096, Study().analyze(dense).distribution[16])
        Afterglow.pattern.keys.forEachIndexed { r, id ->
            assertTrue(Afterglow.render(id, 8000, silent.starts(r)).all { it == 0.toShort() })
            assertTrue(Afterglow.render(id, 8000, dense.starts(r)).any { it != 0.toShort() })
        }
    }

    @Test fun stereoGainsHonorSoloPanAndMute() {
        val mix = Score(pans = listOf(-100, 0, 100, 0), levels = listOf(50, 0, 100, 100))
        assertEquals(.5f to 0f, mix.gains(0))
        assertEquals(0f to 0f, mix.gains(1))
        assertEquals(0f to 1f, mix.gains(2))
        assertEquals(0f to 0f, mix.copy(solo = 2).gains(3))
    }
}
