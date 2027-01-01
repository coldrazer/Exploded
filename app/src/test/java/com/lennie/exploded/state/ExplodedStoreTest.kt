package com.lennie.exploded.state

import com.lennie.exploded.data.AiResult
import com.lennie.exploded.data.GenerateResult
import com.lennie.exploded.data.db.ModelSource
import com.lennie.exploded.domain.SceneSpec
import com.lennie.exploded.domain.ViewMode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ExplodedStoreTest {

    private fun spec(id: String): SceneSpec = TestSpecs.load(id)

    @Test
    fun `start loads the library and opens the jet engine assembled`() = runTest {
        val h = harness()
        val s = h.store.state.value
        assertTrue(s.libraryLoaded)
        assertEquals(2, s.library.size)
        assertEquals("jet_engine", s.model?.id)
        assertEquals(ViewMode.Free(0f), s.mode)
        assertTrue(s.showOnboarding)
    }

    @Test
    fun `explode slider clamps and disables animation`() = runTest {
        val h = harness()
        h.store.setExplode(1.7f)
        assertEquals(1f, h.store.state.value.explode)
        assertFalse(h.store.state.value.animate)
        h.store.setExplode(Float.NaN)
        assertEquals(0f, h.store.state.value.explode)
    }

    @Test
    fun `steps move forward and back within range and exit restores the slider value`() = runTest {
        val h = harness()
        h.store.setExplode(0.6f)
        h.store.enterSteps()
        assertEquals(ViewMode.Step(0), h.store.state.value.mode)
        h.store.previousStep()
        assertEquals(ViewMode.Step(0), h.store.state.value.mode)
        repeat(20) { h.store.nextStep() }
        val last = h.store.state.value.model!!.spec.steps.size - 1
        assertEquals(ViewMode.Step(last), h.store.state.value.mode)
        h.store.exitSteps()
        assertEquals(ViewMode.Free(0.6f), h.store.state.value.mode)
    }

    @Test
    fun `selecting a part toggles and unknown ids are ignored`() = runTest {
        val h = harness()
        h.store.selectPart("fan")
        assertEquals("fan", h.store.state.value.selectedPartId)
        h.store.selectPart("fan")
        assertNull(h.store.state.value.selectedPartId)
        h.store.selectPart("not_a_part")
        assertNull(h.store.state.value.selectedPartId)
    }

    @Test
    fun `short prompt shows an inline error and never calls the generator`() = runTest {
        val h = harness()
        h.store.setPrompt("ab")
        h.store.submitPrompt()
        assertNotNull(h.store.state.value.promptError)
        assertTrue(h.gen.calls.isEmpty())
    }

    @Test
    fun `a storage failure ends every progress state and a retry works`() = runTest {
        val h = harness(extra = listOf("golden_gate"))
        h.gen.next = GenerateResult.Ok(spec("dc_motor"), cached = false, repaired = false)
        h.ai.remix = GenerateResult.Ok(spec("dc_motor"), cached = false, repaired = false)
        h.ai.openShare = AiResult.Ok(spec("dc_motor"))
        h.models.broken = true

        h.store.openModel("golden_gate")
        runCurrent()
        assertNull(h.store.state.value.loadingModelId)
        assertNotNull(h.store.state.value.modelError)

        h.store.remix.setInstruction("make it electric")
        h.store.remix.submit()
        h.store.share.setInput("7KQM4P")
        h.store.share.open()
        runCurrent()
        assertFalse(h.store.state.value.remix.running)
        assertNotNull(h.store.state.value.remix.error)
        assertFalse(h.store.state.value.share.opening)
        assertNotNull(h.store.state.value.share.error)

        h.store.setPrompt("How does an electric motor turn?")
        h.store.submitPrompt()
        runCurrent()
        assertTrue((h.store.state.value.generation as Generation.Failed).retryable)
        h.models.broken = false
        h.store.retryGeneration()
        runCurrent()
        assertEquals(Generation.Idle, h.store.state.value.generation)
        assertEquals("dc_motor", h.store.state.value.model?.spec?.id)
    }

    @Test
    fun `successful generation saves the model and opens it`() = runTest {
        val h = harness(GenerateResult.Ok(spec("padlock"), cached = false, repaired = false))
        h.store.setPrompt("How does a padlock work?")
        h.store.submitPrompt()
        runCurrent()
        val s = h.store.state.value
        assertEquals(Generation.Idle, s.generation)
        assertEquals("Pin tumbler padlock", s.model?.spec?.title)
        assertTrue(s.model!!.id.startsWith("gen_"))
        assertEquals("", s.prompt)
    }

    @Test
    fun `a prompt asked before opens the saved copy without a network call`() = runTest {
        val h = harness()
        h.store.setPrompt("  how does a FLASHLIGHT work? ")
        h.store.submitPrompt()
        runCurrent()
        assertEquals("flashlight", h.store.state.value.model?.id)
        assertTrue(h.gen.calls.isEmpty())
    }

    @Test
    fun `double submit is ignored while a generation is running`() = runTest {
        val h = harness(GenerateResult.Ok(spec("padlock"), cached = false, repaired = false))
        h.store.setPrompt("How does a padlock work?")
        h.store.submitPrompt()
        h.store.submitPrompt()
        runCurrent()
        assertEquals(1, h.gen.calls.size)
    }

    @Test
    fun `offline failure is retryable and retry reuses the idempotency key`() = runTest {
        val h = harness(GenerateResult.Offline)
        h.store.setPrompt("How does a toaster work?")
        h.store.submitPrompt()
        runCurrent()
        val failed = h.store.state.value.generation as Generation.Failed
        assertTrue(failed.retryable)
        h.gen.next = GenerateResult.Ok(spec("padlock"), cached = false, repaired = false)
        h.store.retryGeneration()
        runCurrent()
        assertEquals(h.gen.calls[0].second, h.gen.calls[1].second)
        assertEquals(Generation.Idle, h.store.state.value.generation)
    }

    @Test
    fun `refusals, limits and pauses are not retryable and keep the message`() = runTest {
        listOf(
            GenerateResult.Refused("nope"),
            GenerateResult.RateLimited("limit"),
            GenerateResult.Paused("paused"),
            GenerateResult.InvalidPrompt("bad"),
        ).forEach { result ->
            val h = harness(result)
            h.store.setPrompt("How does a toaster work?")
            h.store.submitPrompt()
            runCurrent()
            val failed = h.store.state.value.generation as Generation.Failed
            assertFalse(failed.retryable)
        }
    }

    @Test
    fun `not configured build explains that the Library still works`() = runTest {
        val h = harness(GenerateResult.NotConfigured, configured = false)
        assertFalse(h.store.state.value.generationConfigured)
        h.store.setPrompt("How does a toaster work?")
        h.store.submitPrompt()
        runCurrent()
        val failed = h.store.state.value.generation as Generation.Failed
        assertTrue(failed.message.contains("Library"))
    }

    @Test
    fun `deleting a generated model hides it, undo restores it, otherwise it is deleted after the window`() = runTest {
        val h = harness()
        h.models.add("gen_a", ModelSource.GENERATED, spec("padlock"))
        runCurrent()
        h.store.deleteModel("gen_a")
        assertFalse(h.store.state.value.visibleLibrary.any { it.id == "gen_a" })
        assertEquals("gen_a", h.store.state.value.toast?.undoModelId)
        h.store.undoDelete("gen_a")
        advanceTimeBy(10_000)
        runCurrent()
        assertTrue(h.models.deleted.isEmpty())
        assertTrue(h.store.state.value.visibleLibrary.any { it.id == "gen_a" })

        h.store.deleteModel("gen_a")
        advanceTimeBy(5_001)
        runCurrent()
        assertEquals(listOf("gen_a"), h.models.deleted)
        assertNull(h.store.state.value.toast)
    }

    @Test
    fun `curated models cannot be deleted`() = runTest {
        val h = harness()
        h.store.deleteModel("jet_engine")
        advanceTimeBy(10_000)
        runCurrent()
        assertTrue(h.models.deleted.isEmpty())
        assertNull(h.store.state.value.toast)
    }

    @Test
    fun `quiz requires every answer, scores, records and can be retaken`() = runTest {
        val h = harness()
        h.store.openQuiz()
        runCurrent()
        val quiz = h.store.state.value.model!!.spec.quiz
        h.store.answer(0, quiz[0].answerIndex)
        h.store.submitQuiz()
        assertFalse(h.store.state.value.quiz!!.submitted)
        h.store.answer(1, quiz[1].answerIndex)
        h.store.answer(2, (quiz[2].answerIndex + 1) % 4)
        h.store.submitQuiz()
        runCurrent()
        val q = h.store.state.value.quiz!!
        assertTrue(q.submitted)
        assertEquals(2, q.score)
        assertEquals(listOf("jet_engine" to 2), h.models.quizScores)
        h.store.answer(0, 3)
        assertEquals(quiz[0].answerIndex, h.store.state.value.quiz!!.answers[0])
        h.store.retakeQuiz()
        assertFalse(h.store.state.value.quiz!!.submitted)
        assertTrue(h.store.state.value.quiz!!.answers.all { it == null })
    }

    @Test
    fun `opening a missing model shows an error and keeps the current one`() = runTest {
        val h = harness()
        h.store.openModel("ghost")
        runCurrent()
        assertEquals("jet_engine", h.store.state.value.model?.id)
        assertNotNull(h.store.state.value.modelError)
    }

    @Test
    fun `onboarding, mute and reduced motion persist to preferences`() = runTest {
        val h = harness()
        h.store.dismissOnboarding()
        h.store.toggleMute()
        h.store.toggleReducedMotion()
        assertTrue(h.prefs.onboardingSeen)
        assertTrue(h.prefs.muted)
        assertTrue(h.prefs.reducedMotion)
        assertFalse(h.store.state.value.showOnboarding)
    }

    @Test
    fun `subject environment follows the five featured models`() = runTest {
        val mode = harness().store.state.value.environment
        assertEquals(EnvironmentMode.SUBJECT, mode)
        assertEquals(Backdrop.HANGAR, mode.backdrop("jet_engine"))
        assertEquals(Backdrop.BAY, mode.backdrop("golden_gate"))
        assertEquals(Backdrop.ELECTRONICS, mode.backdrop("computer"))
        assertEquals(Backdrop.RECORDING, mode.backdrop("song"))
        assertEquals(Backdrop.LIBRARY, mode.backdrop("paper"))
        assertEquals(Backdrop.LAB, mode.backdrop("custom"))
    }

    @Test
    fun `fixed environments persist across subjects and restarts`() = runTest {
        val h = harness()
        h.store.setEnvironment(EnvironmentMode.LAB)
        h.store.openModel("flashlight")
        runCurrent()
        assertEquals(Backdrop.LAB, h.store.state.value.environment.backdrop("flashlight"))
        h.store.setEnvironment(EnvironmentMode.INFINITY)
        val restarted = harness(prefs = h.prefs)
        assertEquals(Backdrop.INFINITY, restarted.store.state.value.environment.backdrop("jet_engine"))
        restarted.store.setEnvironment(EnvironmentMode.SUBJECT)
        assertEquals(EnvironmentMode.SUBJECT, h.prefs.environment)
    }
}
