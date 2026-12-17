package com.lennie.exploded.state

import com.lennie.exploded.data.AiResult
import com.lennie.exploded.domain.AskAnswer
import com.lennie.exploded.domain.HandAssembly
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class InstructorTest {
    @Test fun instructorTracksTheLastGripAndNestedSelection() = runTest {
        val h = harness()
        val store = h.store
        store.openModel("jet_engine")
        runCurrent()
        store.onModelGesture("jet_engine", "fan", HandAssembly.Action.PARK)
        assertEquals("fan", store.state.value.lessonPart?.id)
        h.ai.ask = AiResult.Ok(AskAnswer("An axial fan.", listOf("shaft")))
        store.instructor.edit("What moves it?")
        store.instructor.ask()
        runCurrent()
        assertTrue("shaft" in store.state.value.lesson.highlights)
        store.openInside("fan")
        assertTrue(store.state.value.lesson.text.isEmpty())
    }

    @Test fun notesStayAvailableOffline() = runTest {
        val store = harness(configured = false).store
        store.openModel("jet_engine")
        runCurrent()
        store.instructor.edit("What if it fails?")
        store.instructor.ask()
        runCurrent()
        val s = store.state.value
        assertEquals(s.lessonPart?.failureEffect, s.lesson.text)
    }
}
