package com.lennie.exploded.state

import com.lennie.exploded.data.AiResult
import com.lennie.exploded.data.FailKind
import com.lennie.exploded.data.GenerateResult
import com.lennie.exploded.data.db.ModelSource
import com.lennie.exploded.domain.AskAnswer
import com.lennie.exploded.domain.Badge
import com.lennie.exploded.domain.ChallengeEngine
import com.lennie.exploded.domain.Comparison
import com.lennie.exploded.domain.Depth
import com.lennie.exploded.domain.FailureChain
import com.lennie.exploded.domain.FailureLink
import com.lennie.exploded.domain.Language
import com.lennie.exploded.domain.PartText
import com.lennie.exploded.domain.QuizText
import com.lennie.exploded.domain.SceneSpec
import com.lennie.exploded.domain.StreamPreview
import com.lennie.exploded.domain.TextOverlay
import com.lennie.exploded.domain.TourBuilder
import com.lennie.exploded.domain.ViewMode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The 20 add-ons at the state layer, over fakes. One section per add-on. */
@OptIn(ExperimentalCoroutinesApi::class)
class AddOnStoreTest {

    private val Harness.s: UiState get() = store.state.value
    private val Harness.spec: SceneSpec get() = s.model!!.spec

    // ---- 1. living mechanism ----

    @Test
    fun `motion toggles only on models that move and resets per model`() = runTest {
        val h = harness(extra = listOf("spark_plug"))
        h.store.view.toggleMotion()
        assertTrue(h.s.view.motionOn)
        h.store.view.setMotionSpeed(9f)
        assertEquals(ViewController.MAX_SPEED, h.s.view.motionSpeed)
        h.store.view.setMotionSpeed(Float.NaN)
        assertEquals(1f, h.s.view.motionSpeed)
        h.store.openModel("spark_plug")
        runCurrent()
        assertFalse(h.s.view.motionOn)
        h.store.view.toggleMotion()
        assertFalse(h.s.view.motionOn)
    }

    // ---- 2. ask the part ----

    @Test
    fun `asking about a part shows the answer and lights up mentioned parts`() = runTest {
        val h = harness()
        h.ai.ask = AiResult.Ok(AskAnswer("The fan pulls in air.", listOf("fan", "lp_compressor")))
        h.store.selectPart("fan")
        h.store.parts.setQuestion("why so big?")
        h.store.parts.ask()
        assertTrue(h.s.ask.loading)
        runCurrent()
        assertEquals("The fan pulls in air.", h.s.ask.answer?.answer)
        assertEquals(setOf("fan", "lp_compressor"), h.s.highlight)
        assertFalse(h.s.ask.offline)
    }

    @Test
    fun `offline asks fall back to the part's own text, other failures show the message`() = runTest {
        val h = harness()
        h.store.selectPart("fan")
        h.store.parts.setQuestion("why so big?")
        h.store.parts.ask()
        runCurrent()
        assertTrue(h.s.ask.offline)
        assertTrue(h.s.ask.answer!!.answer.startsWith(h.spec.parts.first { it.id == "fan" }.function))

        h.ai.ask = AiResult.Failed(FailKind.RATE_LIMITED, "Daily limit reached.")
        h.store.parts.ask()
        runCurrent()
        assertEquals("Daily limit reached.", h.s.ask.error)
    }

    @Test
    fun `short questions are rejected locally and late answers for another part are dropped`() = runTest {
        val h = harness()
        h.store.selectPart("fan")
        h.store.parts.setQuestion("w")
        h.store.parts.ask()
        assertNotNull(h.s.ask.error)
        assertTrue(h.ai.calls.isEmpty())

        h.ai.delayMs = 1_000
        h.ai.ask = AiResult.Ok(AskAnswer("About the fan."))
        h.store.parts.setQuestion("what does it do?")
        h.store.parts.ask()
        runCurrent()
        h.store.selectPart("shaft")
        advanceTimeBy(2_000)
        runCurrent()
        assertNull(h.s.ask.answer)
    }

    // ---- 3. what-if failure chain ----

    @Test
    fun `a failure chain reveals one link at a time with a sound each`() = runTest {
        val h = harness()
        val links = listOf(FailureLink("fan", "Stops."), FailureLink("lp_compressor", "Starves."))
        h.ai.whatIf = AiResult.Ok(FailureChain("No thrust.", links))
        val sounds = sounds(h)
        h.store.selectPart("fan")
        h.store.parts.whatIf()
        runCurrent()
        assertEquals(1, h.s.whatIf!!.revealed)
        assertEquals(listOf("fan"), h.s.failedParts)
        advanceTimeBy(PartAiController.REVEAL_MS + 1)
        assertEquals(listOf("fan", "lp_compressor"), h.s.failedParts)
        assertEquals(2, sounds.count { it.kind == SoundKind.WRONG })
        h.store.parts.clearWhatIf()
        assertTrue(h.s.failedParts.isEmpty())
    }

    @Test
    fun `offline what-if builds the chain from the model and reduced motion shows it at once`() = runTest {
        val h = harness()
        h.store.toggleReducedMotion()
        h.store.selectPart("shaft")
        h.store.parts.whatIf()
        runCurrent()
        val w = h.s.whatIf!!
        assertTrue(w.chain!!.offline)
        assertEquals("shaft", w.chain!!.links.first().partId)
        assertEquals(w.chain!!.links.size, w.revealed)
    }

    // ---- 4. remix ----

    @Test
    fun `a remix is saved as a new version with its parent and opened`() = runTest {
        val h = harness()
        h.ai.remix = GenerateResult.Ok(TestSpecs.load("rocket_engine"), cached = false, repaired = false)
        h.store.remix.setInstruction("make it electric")
        h.store.remix.submit()
        runCurrent()
        val m = h.s.model!!
        assertEquals("jet_engine", m.parentId)
        assertEquals(2, m.version)
        assertEquals(RemixState(), h.s.remix)
        assertTrue(h.s.toast!!.message.contains("version 2"))
    }

    @Test
    fun `remix rejects blank instructions and reports offline`() = runTest {
        val h = harness()
        h.store.remix.setInstruction("x")
        h.store.remix.submit()
        assertNotNull(h.s.remix.error)
        assertTrue(h.ai.calls.isEmpty())
        h.store.remix.setInstruction("add a second stage")
        h.store.remix.submit()
        runCurrent()
        assertTrue(h.s.remix.error!!.contains("offline"))
        assertEquals("jet_engine", h.s.model!!.id)
    }

    // ---- 5 and 20. depth and language ----

    private fun overlayFor(spec: SceneSpec, depth: Depth, language: Language) = TextOverlay(
        depth = depth,
        language = language,
        title = "Motor a reacción",
        summary = "Un motor.",
        parts = spec.parts.map { PartText(it.id, "n_${it.id}", "f", "x") },
        steps = spec.steps.map { "paso" },
        quiz = spec.quiz.map { QuizText("¿q?", listOf("a", "b", "c", "d"), "e") },
    )

    @Test
    fun `changing depth or language rewrites the text, keeps geometry, and caches the rewrite`() = runTest {
        val h = harness()
        h.ai.rewrite = { spec, d, l -> AiResult.Ok(overlayFor(spec, d, l)) }
        h.store.texts.setLanguage(Language.ES)
        assertTrue(h.s.texts.loading)
        runCurrent()
        assertEquals("Motor a reacción", h.s.shownSpec!!.title)
        assertEquals(h.spec.parts.map { it.position }, h.s.shownSpec!!.parts.map { it.position })
        assertEquals(Language.ES, h.prefs.language)
        // Reopening uses the saved rewrite, no second call.
        h.store.openModel("flashlight")
        runCurrent()
        h.store.openModel("jet_engine")
        runCurrent()
        assertEquals(2, h.ai.calls.count { it == "rewrite" })
        assertEquals("Motor a reacción", h.s.shownSpec!!.title)
        // Back to the defaults shows the original without a call.
        h.store.texts.setLanguage(Language.EN)
        assertEquals(h.spec, h.s.shownSpec)
    }

    @Test
    fun `a failed or misfit rewrite keeps the original text and says why`() = runTest {
        val h = harness()
        h.store.texts.setDepth(Depth.KID)
        runCurrent()
        assertEquals(h.spec, h.s.shownSpec)
        assertTrue(h.s.texts.error!!.startsWith("Showing the original text"))
        assertEquals(Depth.KID, h.prefs.depth)
    }

    // ---- 6. streaming build ----

    @Test
    fun `streamed parts build a live preview, then the finished model replaces it`() = runTest {
        val padlock = TestSpecs.load("padlock")
        val h = harness(GenerateResult.Ok(padlock, cached = false, repaired = false))
        h.gen.streamParts = padlock.parts.take(4)
        h.gen.streamDelayMs = 100
        h.store.setPrompt("How does a padlock work?")
        h.store.submitPrompt()
        runCurrent()
        advanceTimeBy(250)
        val running = h.s.generation as Generation.Running
        assertEquals(2, running.streamed.size)
        assertEquals(StreamPreview.PREVIEW_ID, h.s.streamPreview!!.id)
        finishAll()
        assertNull(h.s.streamPreview)
        assertEquals(padlock.title, h.s.model!!.spec.title)
    }

    // ---- 7. hands-on disassembly ----

    @Test
    fun `pulls clamp to the part's travel, release on demand, and only work in free view`() = runTest {
        val h = harness()
        h.store.view.setPull("fan", 50f)
        val pulled = h.s.view.pulls["fan"]!!
        assertTrue(pulled > 0f && pulled < 50f)
        assertFalse(h.s.animate)
        h.store.view.setPull("fan", -1f)
        assertNull(h.s.view.pulls["fan"])
        h.store.view.setPull("fan", 0.1f)
        h.store.view.releasePulls()
        assertTrue(h.s.view.pulls.isEmpty())
        h.store.enterSteps()
        h.store.view.setPull("fan", 0.1f)
        assertTrue(h.s.view.pulls.isEmpty())
        h.store.view.togglePullMode()
        assertTrue(h.s.view.pullMode)
    }

    // ---- 8. reassembly challenge ----

    @Test
    fun `the challenge places parts in step order, hints after misses, then scores and awards`() = runTest {
        val h = harness()
        h.store.challenge.start()
        val c = h.s.challenge!!
        assertTrue(h.s.mode is ViewMode.Challenge)
        val steps = c.state.steps
        val wrong = steps[1].first()
        repeat(2) { h.store.selectPart(wrong) }
        assertEquals(ChallengeEngine.Outcome.WRONG, h.s.challenge!!.last)
        assertEquals(steps[0] - c.state.placed, (h.s.mode as ViewMode.Challenge).hints)
        steps.forEach { step -> step.forEach { h.store.selectPart(it) } }
        runCurrent()
        val done = h.s.challenge!!
        assertTrue(done.state.finished)
        assertNotNull(done.score)
        assertEquals(1, h.learning.challenges.size)
        assertTrue(Badge.CHALLENGE_DONE in h.s.learn.badges)
        assertEquals(done.score, h.s.learn.bestChallenge)
        h.store.challenge.quit()
        assertNull(h.s.challenge)
        assertEquals(ViewMode.Free(h.s.explode), h.s.mode)
    }

    @Test
    fun `the slider and steps are locked during a challenge`() = runTest {
        val h = harness()
        h.store.challenge.start()
        h.store.setExplode(0.9f)
        h.store.enterSteps()
        assertTrue(h.s.mode is ViewMode.Challenge)
    }

    // ---- 9. cutaway ----

    @Test
    fun `cutaway toggles at the middle and clamps`() = runTest {
        val h = harness()
        h.store.view.setCutaway(0.3f)
        assertNull(h.s.view.cutaway)
        h.store.view.toggleCutaway()
        assertEquals(ViewController.DEFAULT_CUT, h.s.view.cutaway)
        h.store.view.setCutaway(4f)
        assertEquals(1f, h.s.view.cutaway)
        h.store.view.toggleCutaway()
        assertNull(h.s.view.cutaway)
    }

    // ---- 10. tabletop ----

    @Test
    fun `tabletop goes searching, then placed on a real or virtual table, and can fail back to off`() = runTest {
        val h = harness()
        h.store.view.tabletopPlaced(true)
        assertEquals(Tabletop.OFF, h.s.view.tabletop)
        h.store.view.requestTabletop()
        assertEquals(Tabletop.SEARCHING, h.s.view.tabletop)
        h.store.view.tabletopPlaced(false)
        assertEquals(Tabletop.VIRTUAL_TABLE, h.s.view.tabletop)
        h.store.view.exitTabletop()
        h.store.view.requestTabletop()
        h.store.view.tabletopFailed()
        assertEquals(Tabletop.OFF, h.s.view.tabletop)
        assertNotNull(h.s.toast)
    }

    // ---- 11 and 12. life size and labels ----

    @Test
    fun `life size needs a real size, labels persist across models`() = runTest {
        val h = harness(extra = listOf("spark_plug"))
        h.store.view.toggleLifeSize()
        assertTrue(h.s.view.lifeSize)
        h.store.view.toggleLabels()
        assertTrue(h.prefs.labels)
        h.store.openModel("flashlight")
        runCurrent()
        assertFalse(h.s.view.lifeSize)
        assertTrue(h.s.view.labels)
    }

    // ---- 13. narrated tour ----

    @Test
    fun `the tour speaks each stop, drives the view, and earns a badge at the end`() = runTest {
        val h = harness()
        val stops = TourBuilder.build(h.spec)
        h.store.tour.start()
        runCurrent()
        assertEquals(0, h.s.tour!!.index)
        assertTrue(h.s.tour!!.speaking)
        advanceTimeBy(1_000L + TourController.GAP_MS + 1)
        assertEquals(1, h.s.tour!!.index)
        assertEquals(ViewMode.Free(1f), h.s.mode)
        advanceTimeBy(2 * (1_000L + TourController.GAP_MS))
        assertTrue(h.s.mode is ViewMode.Step)
        finishAll()
        assertEquals(stops.map { it.text }, h.narrator.spoken.map { it.first })
        assertFalse(h.s.tour!!.playing)
        assertTrue(Badge.TOUR_DONE in h.s.learn.badges)
        h.store.tour.stop()
        assertNull(h.s.tour)
        assertTrue(h.s.highlight.isEmpty())
    }

    @Test
    fun `muted or voiceless tours run on captions, and pause, next and the slider take over`() = runTest {
        val h = harness()
        h.narrator.available = false
        h.store.tour.start()
        runCurrent()
        assertFalse(h.s.tour!!.speaking)
        h.store.tour.pause()
        assertFalse(h.s.tour!!.playing)
        h.store.tour.next()
        assertEquals(1, h.s.tour!!.index)
        h.store.tour.resume()
        assertTrue(h.s.tour!!.playing)
        h.store.setExplode(0.2f)
        assertNull(h.s.tour)
        h.store.toggleMute()
        h.narrator.available = true
        h.store.tour.start()
        runCurrent()
        assertTrue(h.narrator.spoken.isEmpty())
    }

    // ---- 14. mastery and review ----

    @Test
    fun `missed questions enter review, a perfect quiz earns a badge, review moves boxes`() = runTest {
        val h = harness()
        h.store.openQuiz()
        runCurrent()
        val quiz = h.spec.quiz
        h.store.answer(0, quiz[0].answerIndex)
        h.store.answer(1, (quiz[1].answerIndex + 1) % 4)
        h.store.answer(2, quiz[2].answerIndex)
        h.store.submitQuiz()
        runCurrent()
        assertEquals(setOf("jet_engine" to 1), h.learning.reviews.keys)
        assertEquals(1, h.s.learn.dueCount)

        h.store.learn.startReview()
        runCurrent()
        val card = h.s.learn.review!!.card!!
        assertEquals(quiz[1].question, card.quiz.question)
        h.store.learn.answerReview(quiz[1].answerIndex)
        runCurrent()
        assertEquals(2, h.learning.reviews["jet_engine" to 1]!!.box)
        h.store.learn.nextReview()
        runCurrent()
        assertTrue(h.s.learn.review!!.finished)
        assertEquals(0, h.s.learn.dueCount)
        h.store.learn.endReview()

        h.store.retakeQuiz()
        quiz.forEachIndexed { i, q -> h.store.answer(i, q.answerIndex) }
        h.store.submitQuiz()
        runCurrent()
        assertTrue(Badge.QUIZ_PERFECT in h.s.learn.badges)
        assertEquals(3, h.learning.reviews["jet_engine" to 1]!!.box)
    }

    @Test
    fun `three badges on a model counts as mastered`() = runTest {
        val h = harness()
        h.learning.badges["jet_engine"] = mutableSetOf(Badge.QUIZ_PERFECT, Badge.CHALLENGE_DONE)
        h.store.openModel("jet_engine")
        runCurrent()
        h.store.tour.start()
        finishAll()
        assertEquals(1, h.s.learn.mastered)
        assertTrue(h.s.toast!!.message.startsWith("Mastered"))
    }

    // ---- 15. share codes ----

    @Test
    fun `sharing returns a code and opening one saves it once`() = runTest {
        val h = harness()
        h.ai.share = AiResult.Ok("7KQM4P")
        h.store.share.create()
        runCurrent()
        assertEquals("7KQM4P", h.s.share.code)

        h.ai.openShare = AiResult.Ok(TestSpecs.load("gearbox"))
        h.store.share.setInput("7kq-m4p")
        h.store.share.open()
        runCurrent()
        assertEquals(ModelSource.SHARED, h.s.model!!.source)
        assertEquals("", h.s.share.input)
        h.store.openModel("jet_engine")
        runCurrent()
        h.store.share.setInput("7KQM4P")
        h.store.share.open()
        runCurrent()
        assertEquals(1, h.ai.calls.count { it == "openShare" })
        assertEquals(ModelSource.SHARED, h.s.model!!.source)
    }

    @Test
    fun `bad and unknown codes explain themselves`() = runTest {
        val h = harness()
        h.store.share.setInput("O0O")
        h.store.share.open()
        assertTrue(h.s.share.error!!.contains("letters and numbers"))
        h.store.share.setInput("ZZZZZZ")
        h.store.share.open()
        runCurrent()
        assertTrue(h.s.share.error!!.contains("90 days"))
    }

    // ---- 16. compare ----

    @Test
    fun `compare shows offline facts first, then Claude's comparison, and clears on a new model`() = runTest {
        val h = harness()
        h.ai.delayMs = 500
        h.ai.compare = AiResult.Ok(Comparison("Both move air.", listOf("Air"), listOf("Size")))
        h.store.compare.pick("flashlight")
        runCurrent()
        assertTrue(h.s.compare.comparison!!.offline)
        assertTrue(h.s.compare.loading)
        advanceTimeBy(600)
        assertEquals("Both move air.", h.s.compare.comparison!!.summary)
        assertFalse(h.s.compare.loading)
        h.store.compare.pick("jet_engine")
        assertEquals("flashlight", h.s.compare.other!!.id)
        h.store.openModel("flashlight")
        runCurrent()
        assertNull(h.s.compare.other)
    }

    @Test
    fun `offline compare keeps the facts without an error`() = runTest {
        val h = harness()
        h.store.compare.pick("flashlight")
        runCurrent()
        assertTrue(h.s.compare.comparison!!.offline)
        assertNull(h.s.compare.error)
    }

    // ---- 17. geometry checker ----

    @Test
    fun `every opened model carries its geometry report`() = runTest {
        val h = harness()
        val q = h.s.quality!!
        assertTrue(q.score >= 60)
        assertTrue(q.issues.none { it.severity.name == "ERROR" })
    }

    // ---- 19. sound by material ----

    @Test
    fun `selecting and placing parts send their material`() = runTest {
        val h = harness()
        val sounds = sounds(h)
        h.store.selectPart("fan")
        runCurrent()
        val fan = h.spec.parts.first { it.id == "fan" }
        assertEquals(SoundEvent(SoundKind.SELECT, fan.colorToken), sounds.last())
        h.store.selectPart(null)
        h.store.challenge.start()
        val first = h.s.challenge!!.state.steps[0].first()
        h.store.selectPart(first)
        val part = h.spec.parts.first { it.id == first }
        assertTrue(sounds.last().kind in setOf(SoundKind.PLACE, SoundKind.STEP))
        assertEquals(part.colorToken, sounds.last().material)
    }

    // ---- 20. accessibility ----

    @Test
    fun `accessibility settings persist and text size snaps to supported steps`() = runTest {
        val h = harness()
        h.store.view.setColorblind(true)
        h.store.view.setCaptions(false)
        h.store.view.setTextScale(1.33f)
        assertTrue(h.prefs.colorblind)
        assertFalse(h.prefs.captions)
        assertEquals(1.4f, h.prefs.textScale)
        assertEquals(A11y(colorblind = true, textScale = 1.4f, captions = false), h.s.a11y)
    }

    @Test
    fun `saved preferences are restored at start`() = runTest {
        val prefs = FakePrefs().apply {
            depth = Depth.ENGINEER
            language = Language.JA
            colorblind = true
            textScale = 1.2f
            labels = true
        }
        val h = harness(prefs = prefs)
        assertEquals(TextState(Depth.ENGINEER, Language.JA, loading = false, error = h.s.texts.error), h.s.texts)
        assertTrue(h.s.a11y.colorblind)
        assertTrue(h.s.view.labels)
    }

    /** Runs every pending background job: advanceUntilIdle ignores backgroundScope, where the store works. */
    private fun TestScope.finishAll() {
        advanceTimeBy(10 * 60_000L)
        runCurrent()
    }

    /** Collects every sound the store emits for the rest of the test. */
    private fun TestScope.sounds(h: Harness): List<SoundEvent> {
        val out = mutableListOf<SoundEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { h.store.sounds.collect { out += it } }
        return out
    }
}
