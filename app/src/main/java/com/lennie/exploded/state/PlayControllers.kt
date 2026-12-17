package com.lennie.exploded.state

import com.lennie.exploded.data.LearningStore
import com.lennie.exploded.domain.Badge
import com.lennie.exploded.domain.ChallengeEngine
import com.lennie.exploded.domain.ChallengeEngine.Outcome
import com.lennie.exploded.domain.Language
import com.lennie.exploded.domain.TourBuilder
import com.lennie.exploded.domain.ViewMode
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Reassembly challenge (add-on 8): rebuild the model by selecting parts in assembly order. */
class ChallengeController internal constructor(
    private val host: StoreHost,
    private val learning: LearningStore,
    private val learn: LearnController,
) {
    val active: Boolean get() = host.current.challenge != null

    fun start() {
        val s = host.current
        val model = s.model ?: return
        if (model.spec.steps.isEmpty()) return
        val state = ChallengeEngine.start(model.spec, host.now())
        host.update {
            it.copy(
                challenge = ChallengeUi(state, best = it.learn.bestChallenge),
                mode = ViewMode.Challenge(state.placed, emptySet()),
                animate = true,
                selectedPartId = null,
                highlight = emptySet(),
                tour = null,
                whatIf = null,
                view = it.view.copy(pulls = emptyMap(), cutaway = null),
            )
        }
        host.sound(SoundKind.STEP)
    }

    internal fun select(partId: String) {
        val ui = host.current.challenge ?: return
        val model = host.current.model ?: return
        val now = host.now()
        val (next, outcome) = ChallengeEngine.select(ui.state, partId, now)
        val material = model.spec.parts.firstOrNull { it.id == partId }?.colorToken
        when (outcome) {
            Outcome.CORRECT -> host.sound(SoundKind.PLACE, material)
            Outcome.STEP_COMPLETE -> host.sound(SoundKind.STEP, material)
            Outcome.FINISHED -> host.sound(SoundKind.SUCCESS, material)
            Outcome.WRONG -> host.sound(SoundKind.WRONG, material)
            Outcome.ALREADY_PLACED, Outcome.IGNORED -> Unit
        }
        val score = if (outcome == Outcome.FINISHED) ChallengeEngine.score(next, now) else null
        host.update {
            it.copy(
                challenge = ui.copy(
                    state = next,
                    last = outcome,
                    score = score,
                    stars = score?.let(ChallengeEngine::stars),
                    best = if (score != null) maxOf(score, ui.best ?: 0) else ui.best,
                ),
                mode = ViewMode.Challenge(next.placed, ChallengeEngine.hints(next)),
                animate = true,
            )
        }
        if (score != null) {
            host.scope.launch {
                learning.recordChallenge(model.id, score, ChallengeEngine.elapsedSeconds(next, now), next.mistakes)
                host.update {
                    it.copy(
                        learn = it.learn.copy(bestChallenge = maxOf(score, it.learn.bestChallenge ?: 0)),
                    )
                }
                learn.award(model.id, Badge.CHALLENGE_DONE)
            }
        }
    }

    fun quit() {
        if (!active) return
        host.update { it.copy(challenge = null, mode = ViewMode.Free(it.explode), animate = true) }
    }
}

/** Speech for the narrated tour. Android's TextToSpeech in the app; a fake in tests. */
interface Narrator {
    /** Speaks [text] and returns when it ends. False when speech isn't available, so captions pace the tour. */
    suspend fun speak(text: String, language: Language): Boolean

    fun stop()
}

/** Narrated tour (add-on 13): each stop drives the explode, the step and the glowing parts. */
class TourController internal constructor(
    private val host: StoreHost,
    private val narrator: Narrator,
    private val learn: LearnController,
    private val gapMs: Long = GAP_MS,
) {
    private var job: Job? = null

    fun start() {
        val s = host.current
        val spec = s.shownSpec ?: s.model?.spec ?: return
        if (s.challenge != null) return
        val stops = TourBuilder.build(spec)
        if (stops.isEmpty()) return
        host.update {
            it.copy(
                tour = TourUi(stops, 0, playing = true),
                selectedPartId = null,
                whatIf = null,
                view = it.view.copy(pulls = emptyMap()),
            )
        }
        play(0)
    }

    fun pause() {
        val tour = host.current.tour ?: return
        job?.cancel()
        narrator.stop()
        host.update { it.copy(tour = tour.copy(playing = false, speaking = false)) }
    }

    fun resume() {
        val tour = host.current.tour ?: return
        if (tour.playing) return
        host.update { it.copy(tour = tour.copy(playing = true)) }
        play(tour.index)
    }

    fun next() = jump(+1)
    fun previous() = jump(-1)

    private fun jump(delta: Int) {
        val tour = host.current.tour ?: return
        val index = (tour.index + delta).coerceIn(0, tour.stops.size - 1)
        if (index == tour.index) return
        job?.cancel()
        narrator.stop()
        if (tour.playing) {
            play(index)
        } else {
            host.update { it.copy(tour = tour.copy(index = index)) }
            applyStop(index)
        }
    }

    fun stop() {
        job?.cancel()
        narrator.stop()
        if (host.current.tour == null) return
        host.update { it.copy(tour = null, highlight = emptySet(), mode = ViewMode.Free(it.explode), animate = true) }
    }

    private fun play(from: Int) {
        job?.cancel()
        job = host.scope.launch {
            val modelId = host.current.model?.id
            var i = from
            while (true) {
                val tour = host.current.tour ?: return@launch
                if (i >= tour.stops.size) break
                host.update { it.copy(tour = it.tour?.copy(index = i)) }
                applyStop(i)
                val stop = tour.stops[i]
                val s = host.current
                val spoke = if (s.muted) {
                    false
                } else {
                    host.update { it.copy(tour = it.tour?.copy(speaking = true)) }
                    narrator.speak(stop.text, s.texts.language)
                }
                host.update { it.copy(tour = it.tour?.copy(speaking = false)) }
                delay(if (spoke) gapMs else (TourBuilder.secondsFor(stop.text) * 1000).toLong())
                i++
            }
            host.update { it.copy(tour = it.tour?.copy(playing = false, index = it.tour.stops.size - 1)) }
            if (modelId != null) learn.award(modelId, Badge.TOUR_DONE)
        }
    }

    private fun applyStop(index: Int) {
        val stop = host.current.tour?.stops?.getOrNull(index) ?: return
        host.update {
            val step = stop.stepIndex
            val explode = stop.explode
            val mode = when {
                step != null -> ViewMode.Step(step)
                explode != null -> ViewMode.Free(explode)
                else -> it.mode
            }
            it.copy(
                mode = mode,
                explode = (mode as? ViewMode.Free)?.explode ?: it.explode,
                highlight = stop.partIds.toSet(),
                selectedPartId = null,
                animate = true,
            )
        }
        host.sound(SoundKind.STEP)
    }

    companion object {
        const val GAP_MS = 600L
    }
}
