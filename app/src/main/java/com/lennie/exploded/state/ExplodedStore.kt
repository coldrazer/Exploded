package com.lennie.exploded.state

import android.util.Log
import com.lennie.exploded.data.AiService
import com.lennie.exploded.data.GenerateResult
import com.lennie.exploded.data.Generator
import com.lennie.exploded.data.LearningStore
import com.lennie.exploded.data.LoadResult
import com.lennie.exploded.data.LoadedModel
import com.lennie.exploded.data.ModelStore
import com.lennie.exploded.data.TextStore
import com.lennie.exploded.data.db.ModelSource
import com.lennie.exploded.domain.Anatomy
import com.lennie.exploded.domain.Bench
import com.lennie.exploded.domain.Cascade
import com.lennie.exploded.domain.ColorToken
import com.lennie.exploded.domain.Detail
import com.lennie.exploded.domain.Diagnosis
import com.lennie.exploded.domain.FaultLab
import com.lennie.exploded.domain.Gauge
import com.lennie.exploded.domain.GeometryLint
import com.lennie.exploded.domain.HandAssembly
import com.lennie.exploded.domain.Mission
import com.lennie.exploded.domain.PoseEngine
import com.lennie.exploded.domain.PromptRules
import com.lennie.exploded.domain.QuizScoring
import com.lennie.exploded.domain.RepairPhase
import com.lennie.exploded.domain.StreamPreview
import com.lennie.exploded.domain.TimeDial
import com.lennie.exploded.domain.UserAsset
import com.lennie.exploded.domain.ViewMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Single source of UI state. Every user action is a method here or on one of the feature
 * controllers it owns; Compose only renders [state]. No Android UI imports, so it is unit tested
 * with fakes (ExplodedStoreTest, AddOnStoreTest).
 */
class ExplodedStore(
    private val scope: CoroutineScope,
    private val models: ModelStore,
    private val generator: Generator,
    ai: AiService,
    textStore: TextStore,
    learning: LearningStore,
    narrator: Narrator,
    private val prefs: Preferences,
    private val clock: () -> Long = System::currentTimeMillis,
    private val undoWindowMs: Long = 5_000L,
    private val missionClock: () -> Long = { System.nanoTime() / 1_000_000 },
    private val newKey: () -> String = { UUID.randomUUID().toString() },
) {
    private val _state = MutableStateFlow(
        UiState(
            awards = prefs.awards,
            solved = prefs.solved,
            generationConfigured = generator.configured,
            showOnboarding = !prefs.onboardingSeen,
            muted = prefs.muted,
            environment = prefs.environment,
            reducedMotion = prefs.reducedMotion,
            texts = TextState(depth = prefs.depth, language = prefs.language),
            a11y = A11y(colorblind = prefs.colorblind, textScale = prefs.textScale, captions = prefs.captions),
            view = ViewOptions(labels = prefs.labels),
        ),
    )
    val state: StateFlow<UiState> = _state.asStateFlow()

    private val _sounds =
        MutableSharedFlow<SoundEvent>(extraBufferCapacity = 8, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val sounds: SharedFlow<SoundEvent> = _sounds.asSharedFlow()

    private var modelJob: Job? = null
    private var quizJob: Job? = null
    private var libraryJob: Job? = null
    private var generationJob: Job? = null
    private val deleteJobs = HashMap<String, Job>()
    private var toastSeq = 0L

    private val host = object : StoreHost {
        override val scope: CoroutineScope get() = this@ExplodedStore.scope
        override val current: UiState get() = _state.value
        override fun update(f: (UiState) -> UiState) = _state.update(f)
        override fun sound(kind: SoundKind, material: ColorToken?) {
            _sounds.tryEmit(SoundEvent(kind, material))
        }
        override fun now(): Long = clock()
        override fun toast(message: String) = _state.update { it.copy(toast = Toast(++toastSeq, message)) }
        override fun open(model: LoadedModel) = show(model)
    }

    val instructor = Instructor(host, ai, narrator)
    val parts = PartAiController(host, ai)
    val texts = TextController(host, ai, textStore, prefs)
    val learn = LearnController(host, learning, models)
    val challenge = ChallengeController(host, learning, learn)
    val tour = TourController(host, narrator, learn)
    val remix = RemixController(host, ai, models)
    val share = ShareController(host, ai, models)
    val compare = CompareController(host, ai, models)
    val view = ViewController(host, prefs)

    fun start() {
        libraryJob?.cancel()
        libraryJob = scope.launch {
            try {
                models.library().collect { rows ->
                    _state.update { it.copy(library = rows, libraryLoaded = true, libraryError = null) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: RuntimeException) {
                // SQLiteException and friends: show a Retry instead of crashing.
                Log.e(TAG, "library query failed", e)
                _state.update { it.copy(libraryLoaded = true, libraryError = "Couldn't read the Library.") }
            }
        }
        openModel(DEFAULT_MODEL_ID)
        learn.refresh()
    }

    // ---- models ----

    fun openModel(id: String) = loadModel(id, false)

    fun startCase(id: String) {
        if (FaultLab.forModel(id) == null) return
        dismissOnboarding()
        loadModel(id, true)
    }

    private fun loadModel(id: String, diagnosing: Boolean) {
        modelJob?.cancel()
        generationJob?.cancel()
        remix.cancel()
        share.cancelOpen()
        _state.update { it.copy(generation = Generation.Idle, streamPreview = null) }
        _state.update { it.copy(loadingModelId = id, modelError = null) }
        val onFailure = {
            _state.update { it.copy(loadingModelId = null, modelError = "Couldn't open that model. Try again.") }
        }
        modelJob = scope.launchOrRecover(onFailure) {
            when (val r = models.load(id)) {
                is LoadResult.Ok -> {
                    models.touch(id)
                    show(r.model, diagnosing)
                }
                LoadResult.Missing -> _state.update {
                    it.copy(loadingModelId = null, modelError = "That model is no longer in your Library.")
                }
                is LoadResult.NeedsRegeneration -> _state.update {
                    it.copy(
                        loadingModelId = null,
                        modelError = "\"${r.title}\" was saved in an older format. Ask for it again to rebuild it.",
                        prompt = r.title,
                        panel = SidePanel.BUILD,
                    )
                }
            }
        }
    }

    private fun show(model: LoadedModel, diagnosing: Boolean = false) {
        quizJob?.cancel()
        val opensAssembled = model.id in setOf("computer", "golden_gate", "jet_engine", "song", "paper")
        val spread = if (opensAssembled && !diagnosing) 0f else DEFAULT_EXPLODE
        val fault = FaultLab.forModel(model.id)?.takeIf { diagnosing && model.source == ModelSource.CURATED }
        tour.stop()
        _state.update {
            it.copy(
                model = model,
                studio = false, asset = null, assetPart = null,
                mission = null,
                gauge = null,
                timeline = null,
                handled = null,
                instruction = Lesson(),
                layer = null,
                cascade = null,
                trail = emptyList(),
                diagnosis = fault?.let { case -> Diagnosis(case) },
                panel = if (fault != null || it.panel in listOf(SidePanel.LEARN, SidePanel.EXPERIMENT)) {
                    SidePanel.LAB
                } else {
                    it.panel
                },
                shownSpec = model.spec,
                quality = GeometryLint.check(model.spec),
                loadingModelId = null,
                modelError = null,
                mode = ViewMode.Free(spread),
                explode = spread,
                animate = true,
                selectedPartId = null,
                highlight = emptySet(),
                quiz = null,
                challenge = null,
                tour = null,
                streamPreview = null,
                learn = it.learn.copy(badges = emptySet(), bestChallenge = null),
            )
        }
        view.resetForModel()
        if (fault != null) {
            _state.update {
                it.copy(view = it.view.copy(motionOn = !it.reducedMotion, labels = false, tabletop = Tabletop.OFF))
            }
        } else {
            _state.update { it.copy(view = it.view.copy(labels = prefs.labels)) }
        }
        parts.reset()
        share.reset()
        compare.clear()
        texts.reload()
        learn.onModelShown(model)
        _sounds.tryEmit(SoundEvent(SoundKind.ASSEMBLED))
    }

    fun revealClue() = _state.update { it.copy(diagnosis = it.diagnosis?.copy(clueVisible = true)) }

    fun testPart() {
        val s = _state.value
        val lab = s.diagnosis ?: return
        val id = s.selectedPartId ?: return
        if (lab.phase != RepairPhase.INSPECT || id in lab.ruledOut) return
        val next = lab.test(id)
        val found = next.phase == RepairPhase.LOCATED
        _state.update { it.copy(diagnosis = next) }
        host.sound(if (found) SoundKind.PLACE else SoundKind.WRONG)
    }

    fun repair() {
        val lab = _state.value.diagnosis ?: return
        if (lab.phase != RepairPhase.LOCATED) return
        prefs.solved = _state.value.solved + lab.fault.modelId
        _state.update {
            it.copy(
                diagnosis = lab.restore(),
                solved = prefs.solved,
                selectedPartId = null,
                highlight = emptySet(),
                explode = 0f,
                mode = ViewMode.Free(0f),
                animate = true,
                view = it.view.copy(motionOn = !it.reducedMotion, pulls = emptyMap(), pullMode = false, labels = false),
            )
        }
        host.sound(SoundKind.SUCCESS)
    }

    fun exitCase() {
        modelJob?.cancel()
        _state.update {
            it.copy(
                diagnosis = null,
                selectedPartId = null,
                loadingModelId = null,
                panel = SidePanel.LAB,
                mode = ViewMode.Free(DEFAULT_EXPLODE),
                explode = DEFAULT_EXPLODE,
                view = it.view.copy(motionOn = false, labels = prefs.labels, pulls = emptyMap(), pullMode = false),
                animate = true,
            )
        }
    }

    // ---- explode and steps ----

    fun simulate(value: Cascade?) = _state.update {
        it.copy(cascade = value, timeline = null, gauge = null)
    }

    fun measure(gauge: Gauge?) = _state.update { it.copy(gauge = gauge) }

    fun setDial(dial: TimeDial?) = _state.update { it.copy(timeline = dial) }

    fun setLayer(name: String?) = _state.update { it.copy(layer = name) }

    fun togglePhysics() = _state.update { it.copy(physical = !it.physical) }

    fun setExplode(value: Float) {
        if (challenge.active) return
        if (_state.value.tour != null) tour.stop()
        val f = PoseEngine.sanitizeFraction(value)
        _state.update {
            it.copy(
                explode = f,
                mode = ViewMode.Free(f),
                animate = false,
                layoutRevision = it.layoutRevision + 1,
            )
        }
    }

    fun snap(fraction: Float) {
        setExplode(fraction)
        _state.update { it.copy(animate = true, view = it.view.copy(pulls = emptyMap())) }
    }

    fun enterSteps() {
        val model = _state.value.model ?: return
        if (model.spec.steps.isEmpty() || challenge.active) return
        tour.stop()
        parts.reset()
        _state.update {
            it.copy(
                mode = ViewMode.Step(0),
                animate = true,
                selectedPartId = null,
                view = it.view.copy(pulls = emptyMap()),
            )
        }
        _sounds.tryEmit(SoundEvent(SoundKind.STEP))
    }

    fun nextStep() = moveStep(+1)
    fun previousStep() = moveStep(-1)

    private fun moveStep(delta: Int) {
        val s = _state.value
        val model = s.model ?: return
        val current = s.stepIndex ?: return
        val next = PoseEngine.clampStep(model.spec, current + delta)
        if (next == current) return
        _state.update { it.copy(mode = ViewMode.Step(next), animate = true) }
        _sounds.tryEmit(SoundEvent(SoundKind.STEP))
    }

    fun exitSteps() {
        _state.update { it.copy(mode = ViewMode.Free(it.explode), animate = true) }
    }

    // ---- selection ----

    fun startMission(timed: Boolean) {
        val s = _state.value
        val id = s.model?.id ?: return
        if (id !in Mission.cases || !s.directHands)return
        snap(1f)
        _state.update {
            it.copy(
                panel = SidePanel.LEARN,
                selectedPartId = null,
                layer = null,
                gauge = null,
                timeline = null,
                mission = Mission(id, timed, missionClock()),
            )
        }
    }
    fun exitMission() = _state.update { it.copy(mission = null) }
    fun answerMission(option: Int) {
        val active = _state.value.training ?: return
        val next = active.assess(option, missionClock())
        if (next.complete && !active.complete) {
            prefs.awards = prefs.awards + next.badge
            host.sound(SoundKind.SUCCESS)
        }
        _state.update { it.copy(mission = next, awards = prefs.awards) }
    }
    fun missionTime() = missionClock()

    fun studio(open: Boolean) {
        _state.update {
            it.copy(
                studio = open,
                importRequest = it.importRequest + 1,
                asset = null,
                assetPart = null,
                gauge = null,
                timeline = null,
                layer = null,
            )
        }
    }
    fun beginImport(): Long {
        _state.update { it.copy(importRequest = it.importRequest + 1) }
        return _state.value.importRequest
    }

    fun displayAsset(asset: UserAsset, request: Long = beginImport()) {
        _state.update {
            if (it.studio && it.importRequest == request) {
                it.copy(asset = asset, assetPart = null, assetSpread = 0f, importRequest = request + 1)
            } else {
                it
            }
        }
    }
    fun choosePiece(id: String) {
        _state.update { s ->
            if (s.asset?.spec?.parts?.any { it.id == id } == true) {
                s.copy(
                    assetPart = id,
                    audition = s.audition + 1,
                )
            } else {
                s
            }
        }
    }
    fun spreadAsset(amount: Float) {
        _state.update { it.copy(assetSpread = amount.coerceIn(0f, 1f), layoutRevision = it.layoutRevision + 1) }
    }

    fun onModelGesture(sceneId: String, partId: String, action: HandAssembly.Action) {
        if (action == HandAssembly.Action.NONE) return
        val s = _state.value
        if (s.studio) {
            if (s.asset?.spec?.id == sceneId) choosePiece(partId)
            return
        }
        val detail = s.detail
        val scene = detail?.scene ?: s.model?.spec ?: return
        if (!s.directHands || scene.id != sceneId || scene.parts.none { it.id == partId }) return
        s.training?.let { mission ->
            val next = mission.handle(partId, action, missionClock())
            _state.update { it.copy(mission = next) }
            if (next.repaired && !mission.repaired)host.sound(SoundKind.PLACE)
            return
        }
        if (action == HandAssembly.Action.OPEN) {
            s.ruler?.let {
                measure(it.pick(partId))
                return
            }
        }
        val index = scene.parts.indexOfFirst { it.id == partId }
        if (index < 0) return
        if (action in setOf(HandAssembly.Action.PARK, HandAssembly.Action.TURN, HandAssembly.Action.SNAP)) {
            if (detail == null) _state.update { it.copy(handled = partId) } else focusInside(index)
        }
        when (action) {
            HandAssembly.Action.OPEN -> if (detail == null) {
                if (s.selectedPartId != partId) selectPart(partId)
                openInside(partId)
            } else {
                focusInside(index)
                if (detail.node.children[index].children.isEmpty()) {
                    host.toast("Finest level · " + scene.parts[index].name)
                } else {
                    descend()
                }
            }
            HandAssembly.Action.UP -> if (detail != null) backInside(s.trail.size - 1) else selectPart(partId)
            HandAssembly.Action.SNAP -> host.sound(SoundKind.PLACE, scene.parts[index].colorToken)
            else -> Unit
        }
    }

    fun openInside(partId: String) {
        val s = _state.value
        val model = s.model ?: return
        if (!s.canDrill || s.detail != null) return
        val part = model.spec.parts.find { it.id == partId } ?: return
        val content = Anatomy.section(model.id, part) ?: return
        _state.update {
            it.copy(
                handled = partId,
                timeline = null,
                gauge = null,
                trail = listOf(
                    Detail(
                        "${model.id}_$partId",
                        content,
                        running = !s.reducedMotion && (model.id != "song" || s.view.motionOn),
                    ),
                ),
            )
        }
        host.sound(SoundKind.STEP)
    }

    fun focusInside(index: Int) = _state.update { s ->
        val d = s.detail ?: return@update s
        if (index !in d.node.children.indices) return@update s
        s.copy(trail = s.trail.dropLast(1) + d.copy(selected = index))
    }

    fun descend() {
        val d = _state.value.detail ?: return
        if (d.focus.children.isEmpty()) return
        val next = Detail("${d.key}_${d.selected}", d.focus, running = d.running, slow = d.slow)
        _state.update { it.copy(trail = it.trail + next, timeline = null, gauge = null) }
        host.sound(SoundKind.STEP)
    }

    fun playDetail(speed: Boolean = false) = _state.update { s ->
        val d = s.detail ?: return@update s
        val next = if (speed) d.copy(slow = !d.slow) else d.copy(running = !d.running)
        s.copy(trail = s.trail.dropLast(1) + next)
    }

    fun toggleDetailFocus() = _state.update { s ->
        val d = s.detail ?: return@update s
        s.copy(trail = s.trail.dropLast(1) + d.copy(close = !d.close))
    }

    fun detailSpread(value: Float) = _state.update { s ->
        val d = s.detail ?: return@update s
        val f = PoseEngine.sanitizeFraction(value)
        s.copy(
            layoutRevision = if (d.close) s.layoutRevision else s.layoutRevision + 1,
            trail = s.trail.dropLast(1) + if (d.close) d.copy(zoom = f) else d.copy(spread = f),
        )
    }

    fun backInside(level: Int) = _state.update { s ->
        s.copy(
            trail = s.trail.take(level.coerceIn(0, s.trail.size)),
            timeline = null,
            gauge = null,
        )
    }

    fun selectPart(partId: String?) {
        val s = _state.value
        val model = s.model ?: return
        s.detail?.let { d ->
            focusInside(d.scene.parts.indexOfFirst { it.id == partId })
            return
        }
        val part = partId?.let { id -> model.spec.parts.firstOrNull { it.id == id } }
        s.experiment?.let { b ->
            val stations = when (model.id) {
                "golden_gate" -> b.bridge.stations
                "jet_engine" -> b.engine.stations
                else -> b.pc.stations
            }
            stations.indexOfFirst { it.id == partId }.takeIf { it >= 0 }?.let { probe(it) }
            return
        }
        if (s.diagnosis != null && s.diagnosis.phase != RepairPhase.INSPECT) return
        if (challenge.active) {
            if (part != null) challenge.select(part.id)
            return
        }
        if (s.tour?.playing == true && part != null) tour.pause()
        val next = if (s.selectedPartId == part?.id) null else part?.id
        if (next != s.selectedPartId) parts.reset()
        _state.update {
            it.copy(
                handled = part?.id ?: it.handled,
                selectedPartId = next,
                panel = if (next != null) SidePanel.LAB else it.panel,
            )
        }
        if (part != null) _sounds.tryEmit(SoundEvent(SoundKind.SELECT, part.colorToken))
    }

    fun clearSelection() {
        if (_state.value.selectedPartId == null) return
        parts.reset()
        _state.update { it.copy(selectedPartId = null) }
    }

    // ---- generation ----

    fun setPrompt(text: String) = _state.update { it.copy(prompt = text.take(PROMPT_INPUT_CAP), promptError = null) }

    fun submitPrompt() {
        val s = _state.value
        if (s.generation is Generation.Running) return // double-submit guard
        when (val check = PromptRules.check(s.prompt)) {
            is PromptRules.Check.Rejected -> _state.update { it.copy(promptError = check.message) }
            is PromptRules.Check.Ok -> runGeneration(s.prompt.trim(), newKey())
        }
    }

    fun retryGeneration() {
        val failed = _state.value.generation as? Generation.Failed ?: return
        runGeneration(failed.prompt, failed.key)
    }

    fun dismissGenerationError() = _state.update { it.copy(generation = Generation.Idle) }

    private fun runGeneration(prompt: String, key: String) {
        generationJob?.cancel()
        modelJob?.cancel()
        _state.update {
            it.copy(
                loadingModelId = null,
                generation = Generation.Running(prompt, key, clock()),
                promptError = null,
                streamPreview = null,
            )
        }
        val onFailure = {
            val message = "Couldn't save that model. Check your storage and try again."
            val failed = Generation.Failed(prompt, key, message, true)
            _state.update { it.copy(generation = failed, streamPreview = null) }
        }
        generationJob = scope.launchOrRecover(onFailure) {
            // Asked before? Open the saved copy, no network needed.
            models.findByPrompt(prompt)?.let { saved ->
                models.touch(saved.id)
                _state.update { it.copy(generation = Generation.Idle, prompt = "") }
                show(saved)
                return@launchOrRecover
            }
            // Parts arrive on a network thread; the update is atomic and only applies to this run.
            val result = generator.generateStreaming(prompt, key) { part ->
                _state.update { s ->
                    val running = s.generation as? Generation.Running
                    if (running == null || running.key != key) {
                        s
                    } else {
                        val streamed = running.streamed + part
                        s.copy(
                            generation = running.copy(streamed = streamed),
                            streamPreview = StreamPreview.spec(prompt, streamed),
                        )
                    }
                }
            }
            val failure: Pair<String, Boolean>? = when (result) {
                is GenerateResult.Ok -> {
                    val saved = models.saveGenerated(result.spec, prompt)
                    _state.update { it.copy(generation = Generation.Idle, prompt = "") }
                    show(saved)
                    null
                }
                is GenerateResult.Refused -> result.message to false
                is GenerateResult.InvalidPrompt -> result.message to false
                is GenerateResult.RateLimited -> result.message to false
                is GenerateResult.Paused -> result.message to false
                is GenerateResult.Failed -> result.message to true
                GenerateResult.Offline -> "You're offline. Library models still work; try again when connected." to true
                GenerateResult.NotConfigured ->
                    "New models aren't set up in this build. All 24 Library models work offline." to false
            }
            if (failure != null) {
                _state.update {
                    val failed = Generation.Failed(prompt, key, failure.first, failure.second)
                    it.copy(generation = failed, streamPreview = null)
                }
            }
        }
    }

    // ---- delete with undo ----

    fun deleteModel(id: String) {
        val row = _state.value.library.firstOrNull { it.id == id } ?: return
        if (row.source == ModelSource.CURATED) return
        val toast = Toast(++toastSeq, "Deleted \"${row.title}\"", undoModelId = id)
        _state.update { it.copy(pendingDeletes = it.pendingDeletes + id, toast = toast) }
        deleteJobs[id]?.cancel()
        deleteJobs[id] = scope.launch {
            delay(undoWindowMs)
            models.deleteUserModel(id)
            deleteJobs.remove(id)
            _state.update { s ->
                s.copy(
                    pendingDeletes = s.pendingDeletes - id,
                    toast = if (s.toast?.id == toast.id) null else s.toast,
                )
            }
            if (_state.value.model?.id == id) openModel(DEFAULT_MODEL_ID)
        }
    }

    fun undoDelete(id: String) {
        deleteJobs.remove(id)?.cancel()
        _state.update { it.copy(pendingDeletes = it.pendingDeletes - id, toast = null) }
    }

    fun dismissToast() = _state.update { it.copy(toast = null) }

    // ---- quiz ----

    fun openQuiz() {
        val model = _state.value.model ?: return
        _state.update { it.copy(panel = SidePanel.LEARN) }
        learn.refresh()
        if (_state.value.quiz?.modelId == model.id) return
        quizJob?.cancel()
        quizJob = scope.launch {
            val best = models.bestScore(model.id)
            if (_state.value.model?.id != model.id) return@launch
            _state.update {
                it.copy(
                    quiz = QuizState(
                        model.id,
                        List(model.spec.quiz.size) { null },
                        submitted = false,
                        score = null,
                        best = best,
                    ),
                )
            }
        }
    }

    fun answer(question: Int, option: Int) {
        _state.update { s ->
            val q = s.quiz ?: return@update s
            if (q.submitted || question !in q.answers.indices) return@update s
            s.copy(quiz = q.copy(answers = q.answers.toMutableList().also { it[question] = option }))
        }
    }

    fun submitQuiz() {
        val s = _state.value
        val model = s.model ?: return
        val q = s.quiz ?: return
        if (q.modelId != model.id || q.submitted || q.answers.any { it == null }) return
        val score = QuizScoring.score(model.spec.quiz, q.answers)
        _state.update { it.copy(quiz = q.copy(submitted = true, score = score, best = maxOf(score, q.best ?: 0))) }
        _sounds.tryEmit(SoundEvent(if (score == model.spec.quiz.size) SoundKind.SUCCESS else SoundKind.STEP))
        scope.launch { models.recordQuiz(model.id, score) }
        learn.onQuizSubmitted(model, q.answers, score)
    }

    fun retakeQuiz() {
        val q = _state.value.quiz ?: return
        _state.update { it.copy(quiz = q.copy(answers = q.answers.map { null }, submitted = false, score = null)) }
    }

    // ---- panels and settings ----

    fun adjust(change: (Bench) -> Bench) {
        _state.update { if (it.experiment == null) it else it.copy(bench = change(it.bench)) }
    }

    fun probe(index: Int) {
        val current = _state.value
        val model = current.model?.id
        // A spatial event can arrive after switching to a chart with fewer colliders.
        val count = when (model) {
            "golden_gate" -> 9
            "song" -> 64
            "paper" -> if (current.bench.study.histogram) 17 else 16
            "jet_engine" -> current.bench.engine.stations.size
            "computer" -> 9
            else -> 0
        }
        if (index !in 0 until count) return
        adjust { b ->
            when (model) {
                "song" -> b.copy(row = index / 16, column = index % 16, score = b.score.toggle(index / 16, index % 16))
                "paper" -> b.copy(column = index)
                else -> b.copy(station = index)
            }
        }
    }

    fun showPanel(panel: SidePanel) {
        if (panel != SidePanel.LEARN)exitMission()
        measure(null)
        setDial(null)
        if (_state.value.cascade != null) simulate(null)
        if (_state.value.detail != null) backInside(0)
        if (panel == SidePanel.EXPERIMENT) {
            val current = _state.value
            if (!current.freeExplore || current.model?.id !in Bench.subjects ||
                current.diagnosis != null || current.streamPreview != null || current.experiment != null
            ) {
                return
            }
            compare.clear()
            parts.reset()
            _state.update {
                it.copy(
                    panel = panel,
                    selectedPartId = null,
                    bench = it.bench.copy(station = 0, column = 0, row = 0, isolate = false),
                    view = it.view.copy(
                        pulls = emptyMap(),
                        pullMode = false,
                        cutaway = null,
                        lifeSize = false,
                        motionOn = if (it.model?.id == "song") {
                            it.view.motionOn
                        } else {
                            !it.reducedMotion && it.model?.spec?.motion != null
                        },
                    ),
                )
            }
            return
        }
        if (_state.value.diagnosis != null && panel != SidePanel.LAB) exitCase()
        clearSelection()
        if (panel == SidePanel.LEARN) openQuiz() else _state.update { it.copy(panel = panel) }
    }

    fun dismissOnboarding() {
        prefs.onboardingSeen = true
        _state.update { it.copy(showOnboarding = false) }
    }

    fun reportSkipped(count: Int) = host.toast("The renderer skipped $count parts. Try another model.")

    fun audioUnavailable() {
        pauseSong()
        host.toast("Audio output unavailable. Try playing again.")
    }

    fun pauseSong() {
        instructor.stop()
        tour.pause()
        _state.update { s ->
            val quiet = if (s.asset?.audio != null) s.copy(assetPart = null) else s
            if (s.model?.id == "song") {
                quiet.copy(
                    cascade = null,
                    view = s.view.copy(motionOn = false),
                    trail = s.trail.map { it.copy(running = false) },
                )
            } else {
                quiet
            }
        }
    }

    fun toggleMute() {
        val v = !_state.value.muted
        prefs.muted = v
        _state.update { it.copy(muted = v) }
    }

    fun walkRoom(walk: RoomWalk?) {
        _state.update { it.copy(roomWalk = walk) }
    }

    fun setEnvironment(mode: EnvironmentMode) {
        prefs.environment = mode
        _state.update { it.copy(environment = mode, roomWalk = null) }
    }

    fun toggleReducedMotion() {
        val v = !_state.value.reducedMotion
        prefs.reducedMotion = v
        _state.update { it.copy(reducedMotion = v) }
    }

    private companion object {
        const val TAG = "EXPLODED/state"
        const val PROMPT_INPUT_CAP = 240
    }
}
