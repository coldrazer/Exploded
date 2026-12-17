package com.lennie.exploded.state

import com.lennie.exploded.domain.HandAssembly.Action
import com.lennie.exploded.domain.Mission
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AcademyTest {
    @Test fun requireRealRemovalAndCorrectAnswer() {
        for ((id, c) in Mission.cases) {
            val m = Mission(id, true, 0)
            assertTrue(TestSpecs.load(id).parts.any { it.id == c.target })
            assertTrue(!m.handle(c.target, Action.SNAP, 1).repaired)
            val repaired = m.handle(c.target, Action.PARK, 1).handle(c.target, Action.SNAP, 2)
            assertTrue(!repaired.assess(c.correct, 60000).complete)
            assertTrue(!repaired.assess((c.correct+1)%3, 400).complete)
            assertTrue(repaired.assess(c.correct, 500).complete)
        }
    }

    @Test fun repairBadgePersists() = runTest {
        val prefs = FakePrefs()
        val s = harness(prefs = prefs).store
        s.openModel("jet_engine")
        runCurrent()
        s.startMission(false)
        s.onModelGesture("jet_engine", "fan", Action.PARK)
        s.onModelGesture("jet_engine", "fan", Action.SNAP)
        s.answerMission(1)
        assertTrue("jet_engine/guided" in prefs.awards)
        assertTrue(harness(prefs = prefs).store.state.value.awards == prefs.awards)
    }
}
