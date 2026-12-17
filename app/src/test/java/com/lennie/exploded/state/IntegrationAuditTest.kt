package com.lennie.exploded.state

import com.lennie.exploded.domain.Bench
import com.lennie.exploded.domain.Cascade
import com.lennie.exploded.domain.Fields
import com.lennie.exploded.domain.Gauge
import com.lennie.exploded.domain.HandAssembly.Action
import com.lennie.exploded.domain.Mission
import com.lennie.exploded.domain.MotionEngine
import com.lennie.exploded.domain.PoseEngine
import com.lennie.exploded.domain.RotorMeshes
import com.lennie.exploded.domain.TimeDial
import com.lennie.exploded.domain.UserAsset
import com.lennie.exploded.domain.ViewMode
import com.lennie.exploded.ui.renderInputs
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class IntegrationAuditTest {
    @Test fun canceledGripsAndReopenedRepairs() = runTest {
        val s = harness().store
        s.openModel("jet_engine")
        runCurrent()
        s.startMission(false)
        s.onModelGesture("jet_engine", "shaft", Action.NONE)
        assertEquals(0, s.state.value.training?.mistakes)
        for (action in listOf(Action.PARK, Action.SNAP, Action.PARK)) {
            s.onModelGesture("jet_engine", "fan", action)
        }
        s.answerMission(1)
        assertFalse(requireNotNull(s.state.value.training).complete)
        s.onModelGesture("jet_engine", "fan", Action.SNAP)
        s.answerMission(1)
        assertTrue(requireNotNull(s.state.value.training).complete)
    }

    @Test fun canceledGripDoesNotAudition() = runTest {
        val s = harness().store
        val a = UserAsset.fromText("first,second")
        s.studio(true)
        s.displayAsset(a)
        s.onModelGesture(a.spec.id, "piece_0", Action.NONE)
        assertEquals(null, s.state.value.assetPart)
    }

    @Test fun instructorRemembersLastOpenedPart() = runTest {
        val s = harness().store
        s.openModel("jet_engine")
        runCurrent()
        s.onModelGesture("jet_engine", "fan", Action.OPEN)
        s.backInside(0)
        s.showPanel(SidePanel.MODEL)
        assertEquals("fan", s.state.value.lessonPart?.id)
    }

    @Test fun leavingTimeControlsReleasesTransport() = runTest {
        val s = harness(extra = listOf("song")).store
        s.openModel("song")
        runCurrent()
        s.showPanel(SidePanel.MODEL)
        s.setDial(TimeDial("song", .5f, 0))
        assertTrue(s.state.value.dial != null)
        s.showPanel(SidePanel.LAB)
        assertEquals(null, s.state.value.dial)
    }

    @Test fun backgroundSilencesEverySongSource() = runTest {
        val s = harness(extra = listOf("song")).store
        s.openModel("song")
        runCurrent()
        s.openInside("bass")
        if (s.state.value.detail?.running == false)s.playDetail()
        s.pauseSong()
        assertEquals(false, s.state.value.detail?.running)
        s.backInside(0)
        s.showPanel(SidePanel.MODEL)
        s.simulate(Cascade("song", 1, true))
        s.pauseSong()
        assertEquals(null, s.state.value.simulation)
        assertFalse(s.state.value.view.motionOn)
    }

    @Test fun eachStepVisitsExactlyOneFrame() {
        for (direction in listOf(1, -1)) {
            var d = TimeDial("jet_engine", 0f, 0)
            repeat(240) { i ->
                d = d.step(direction)
                assertEquals(Math.floorMod((i + 1) * direction, 240), TimeDial.frame(d.position))
            }
        }
    }

    @Test fun caliperMatchesMachinedRings() {
        val combustor = TestSpecs.load("jet_engine").parts.single { it.id == "combustor" }
        val layers = RotorMeshes.layers("jet_engine", combustor)
        val box = requireNotNull(Gauge.bounds(layers.values))
        assertTrue(box.size.y >= .076f)
        assertTrue(box.size.y > Gauge.size(combustor).y)
    }

    @Test fun timelineCoversBothSidesAndWrapsAtCompleteTurns() {
        val bridge = TestSpecs.load("golden_gate")
        val rest = PoseEngine.poses(bridge, ViewMode.Free(0f))
        fun truck(phase: Float) = MotionEngine.apply(bridge, rest, phase * TimeDial.turns(bridge.id))
            .single { it.partId == "truck" }.position.x
        assertEquals(.70f, truck(.25f) - truck(.75f), .001f)
        for (id in listOf("jet_engine", "computer", "golden_gate")) {
            for (driver in requireNotNull(TestSpecs.load(id).motion).drivers) {
                val turns = TimeDial.turns(id) * driver.ratio
                assertEquals(kotlin.math.round(turns), turns, .0001f)
            }
        }
        assertEquals(2.5f, TimeDial.duration("song"), .001f)
    }

    @Test fun stalePickerCannotReplaceAnotherAssembly() = runTest {
        val s = harness().store
        val old = UserAsset.fromText("old,ignored")
        val current = UserAsset.fromText("new,active")
        s.studio(true)
        val first = s.beginImport()
        s.studio(false)
        s.studio(true)
        s.displayAsset(old, first)
        assertEquals(null, s.state.value.asset)
        val second = s.beginImport()
        s.displayAsset(current)
        s.displayAsset(old, second)
        assertEquals(current, s.state.value.asset)
    }

    @Test fun songFaultCanBeSilencedDuringPlayback() = runTest {
        val s = harness(extra = listOf("song")).store
        s.openModel("song")
        runCurrent()
        s.showPanel(SidePanel.MODEL)
        s.simulate(Cascade("song", 1, true))
        assertTrue(s.state.value.songRequested)
        s.view.toggleMotion()
        assertFalse(s.state.value.songRequested)
        s.simulate(requireNotNull(s.state.value.simulation).seek(2))
        assertFalse(s.state.value.songRequested)
        s.view.toggleMotion()
        assertTrue(s.state.value.songRequested)
        s.simulate(null)
        assertFalse(s.state.value.songRequested)
    }

    @Test fun allSubjectsCanChangeToolsAndReturnToExplore() = runTest {
        val s = harness(extra = Bench.subjects.filter { it != "jet_engine" }, configured = false).store
        for (id in Bench.subjects) {
            s.openModel(id)
            runCurrent()
            s.showPanel(SidePanel.MODEL)
            s.togglePhysics()
            val part = Mission.cases.getValue(id).target
            s.onModelGesture(id, part, Action.PARK)
            s.instructor.edit("Explain the function")
            s.instructor.ask()
            runCurrent()
            assertTrue(s.state.value.lesson.text.isNotBlank())
            assertTrue(part in s.state.value.lesson.highlights)
            for (layer in Fields.options(id)) {
                s.setLayer(layer)
                val input = renderInputs(s.state.value, null)
                assertEquals(layer, input.overlay?.name)
                assertTrue(input.handsEnabled)
                assertTrue(input.physical)
            }
            s.measure(Gauge(id))
            s.onModelGesture(id, part, Action.OPEN)
            assertEquals(listOf(part), s.state.value.ruler?.ids)
            s.setDial(TimeDial(id, .25f, 0))
            s.simulate(Cascade(id, 3))
            val fault = renderInputs(s.state.value, null)
            assertFalse(fault.handsEnabled)
            assertEquals(3, fault.failed.size)
            assertEquals(null, fault.overlay)
            assertEquals(null, fault.gauge)
            assertEquals(null, fault.dial)
            s.simulate(null)
            s.togglePhysics()
            s.showPanel(SidePanel.LAB)
            s.onModelGesture(id, part, Action.OPEN)
            val detail = requireNotNull(s.state.value.detail)
            s.setDial(TimeDial(detail.scene.id, .1f, 0))
            assertTrue(renderInputs(s.state.value, null).dial != null)
            s.backInside(0)
            val root = renderInputs(s.state.value, null)
            assertEquals(id, root.spec?.id)
            assertEquals(null, root.dial)
            assertTrue(root.handsEnabled)
        }
    }

    @Test fun repairAtDeadlineCannotEarnBadgeButRetryCan() = runTest {
        val s = harness().store
        fun repair() {
            s.startMission(true)
            s.onModelGesture("jet_engine", "fan", Action.PARK)
            s.onModelGesture("jet_engine", "fan", Action.SNAP)
        }
        repair()
        advanceTimeBy(60000)
        s.answerMission(1)
        assertTrue(s.state.value.awards.isEmpty())
        assertTrue(requireNotNull(s.state.value.training).expired(s.missionTime()))
        repair()
        advanceTimeBy(59999)
        s.answerMission(1)
        assertTrue("jet_engine/timed" in s.state.value.awards)
    }
}
