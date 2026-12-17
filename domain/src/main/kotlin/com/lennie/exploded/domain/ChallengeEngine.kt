package com.lennie.exploded.domain

/**
 * Reassembly challenge (add-on 8): every non-base part starts scattered; the player selects the
 * parts of each assembly step in order. Any part of the current step counts; the step completes
 * when all its parts are placed.
 */
object ChallengeEngine {

    const val HINT_AFTER_MISTAKES = 2
    const val BASE_SCORE = 1000
    const val SECONDS_PENALTY = 4
    const val MISTAKE_PENALTY = 60

    data class State(
        val modelId: String,
        /** Part ids per step, in assembly order; empty steps are dropped. */
        val steps: List<Set<String>>,
        val stepIndex: Int,
        val placed: Set<String>,
        val mistakes: Int,
        val mistakesThisStep: Int,
        val startedAtMs: Long,
        val finishedAtMs: Long? = null,
    ) {
        val finished: Boolean get() = finishedAtMs != null
        val totalToPlace: Int get() = steps.sumOf { it.size }
        val placedCount: Int get() = steps.sumOf { s -> s.count { it in placed } }
    }

    enum class Outcome { CORRECT, STEP_COMPLETE, FINISHED, WRONG, ALREADY_PLACED, IGNORED }

    fun start(spec: SceneSpec, nowMs: Long): State {
        val stepped = spec.steps.flatMap { it.partIds }.toSet()
        val base = spec.parts.map { it.id }.filterNot { it in stepped }.toSet()
        val steps = spec.steps.map { it.partIds.toSet() }.filter { it.isNotEmpty() }
        return State(spec.id, steps, 0, base, 0, 0, nowMs, finishedAtMs = if (steps.isEmpty()) nowMs else null)
    }

    fun select(state: State, partId: String, nowMs: Long): Pair<State, Outcome> {
        if (state.finished) return state to Outcome.IGNORED
        if (partId in state.placed) return state to Outcome.ALREADY_PLACED
        val current = state.steps.getOrNull(state.stepIndex) ?: return state to Outcome.IGNORED
        if (partId !in current) {
            if (state.steps.none { partId in it }) return state to Outcome.IGNORED
            val missed = state.copy(mistakes = state.mistakes + 1, mistakesThisStep = state.mistakesThisStep + 1)
            return missed to Outcome.WRONG
        }
        val placed = state.placed + partId
        if (!placed.containsAll(current)) return state.copy(placed = placed) to Outcome.CORRECT
        val next = state.stepIndex + 1
        return if (next >= state.steps.size) {
            val done = state.copy(placed = placed, stepIndex = next, mistakesThisStep = 0, finishedAtMs = nowMs)
            done to Outcome.FINISHED
        } else {
            state.copy(placed = placed, stepIndex = next, mistakesThisStep = 0) to Outcome.STEP_COMPLETE
        }
    }

    /** The unplaced parts of the current step, once the player has missed twice on it. */
    fun hints(state: State): Set<String> {
        if (state.finished || state.mistakesThisStep < HINT_AFTER_MISTAKES) return emptySet()
        return state.steps.getOrNull(state.stepIndex).orEmpty() - state.placed
    }

    fun elapsedSeconds(state: State, nowMs: Long): Long =
        (((state.finishedAtMs ?: nowMs) - state.startedAtMs) / 1000L).coerceAtLeast(0L)

    /** 1000, minus 4 per second and 60 per mistake, floored at 0. */
    fun score(state: State, nowMs: Long): Int =
        (BASE_SCORE - SECONDS_PENALTY * elapsedSeconds(state, nowMs).toInt() - MISTAKE_PENALTY * state.mistakes)
            .coerceAtLeast(0)

    /** 3 stars at 800+, 2 at 500+, else 1 for finishing. */
    fun stars(score: Int): Int = when {
        score >= 800 -> 3
        score >= 500 -> 2
        else -> 1
    }
}
