package com.lennie.exploded.state

import com.lennie.exploded.data.AiResult
import com.lennie.exploded.data.AiService
import com.lennie.exploded.domain.AskAnswer
import com.lennie.exploded.domain.FailureChain
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Ask the part (add-on 2) and what-if failure chains (add-on 3), both about the selected part. */
class PartAiController internal constructor(
    private val host: StoreHost,
    private val ai: AiService,
    private val revealMs: Long = REVEAL_MS,
) {
    private var askJob: Job? = null
    private var whatIfJob: Job? = null

    fun setQuestion(text: String) = host.update {
        it.copy(ask = it.ask.copy(question = text.take(QUESTION_CAP), error = null))
    }

    fun ask() {
        val s = host.current
        val model = s.model ?: return
        val partId = s.selectedPartId ?: return
        val spec = s.shownSpec ?: model.spec
        val part = spec.parts.firstOrNull { it.id == partId } ?: return
        if (s.ask.loading) return
        val question = s.ask.question.trim()
        if (question.length < MIN_QUESTION) {
            host.update { it.copy(ask = it.ask.copy(error = "Ask a question about the ${part.name.lowercase()}.")) }
            return
        }
        host.update { it.copy(ask = AskState(partId, question, loading = true), highlight = emptySet()) }
        askJob?.cancel()
        askJob = host.scope.launch {
            val result = ai.ask(spec, partId, question)
            // The user may have moved on to another part or model while waiting.
            val now = host.current
            if (now.model?.id != model.id || now.selectedPartId != partId) return@launch
            when (result) {
                is AiResult.Ok -> host.update {
                    it.copy(
                        ask = it.ask.copy(loading = false, answer = result.value, offline = false),
                        highlight = result.value.mentionedPartIds.toSet(),
                    )
                }
                is AiResult.Failed -> if (result.isOffline()) {
                    val fallback = AskAnswer("${part.function} ${part.failureEffect}".take(AskAnswer.ANSWER_MAX))
                    host.update { it.copy(ask = it.ask.copy(loading = false, answer = fallback, offline = true)) }
                } else {
                    host.update { it.copy(ask = it.ask.copy(loading = false, error = result.message)) }
                }
            }
        }
    }

    /** Traces how a failure of the selected part spreads, then reveals the chain one link at a time. */
    fun whatIf(scenario: String? = null) {
        val s = host.current
        val model = s.model ?: return
        val partId = s.selectedPartId ?: return
        val spec = s.shownSpec ?: model.spec
        if (s.whatIf?.loading == true) return
        host.update { it.copy(whatIf = WhatIfState(partId, loading = true)) }
        whatIfJob?.cancel()
        whatIfJob = host.scope.launch {
            val result = ai.whatIf(spec, partId, scenario)
            if (host.current.model?.id != model.id || host.current.whatIf?.partId != partId) return@launch
            val chain: FailureChain? = when (result) {
                is AiResult.Ok -> result.value
                is AiResult.Failed -> if (result.isOffline()) FailureChain.offline(spec, partId) else null
            }
            if (chain == null) {
                val message = (result as AiResult.Failed).message
                host.update { it.copy(whatIf = it.whatIf?.copy(loading = false, error = message)) }
                return@launch
            }
            val instant = host.current.reducedMotion
            host.update {
                val revealed = if (instant) chain.links.size else 0
                it.copy(whatIf = it.whatIf?.copy(loading = false, chain = chain, revealed = revealed))
            }
            if (instant) return@launch
            for (i in 1..chain.links.size) {
                host.update { it.copy(whatIf = it.whatIf?.copy(revealed = i)) }
                val failing = chain.links[i - 1].partId
                host.sound(SoundKind.WRONG, spec.parts.firstOrNull { p -> p.id == failing }?.colorToken)
                delay(revealMs)
            }
        }
    }

    fun clearWhatIf() {
        whatIfJob?.cancel()
        host.update { it.copy(whatIf = null) }
    }

    /** Selection changed or a new model opened: answers belong to the old part. */
    internal fun reset() {
        askJob?.cancel()
        whatIfJob?.cancel()
        host.update {
            it.copy(
                ask = AskState(),
                whatIf = null,
                highlight = if (it.tour != null) it.highlight else emptySet(),
            )
        }
    }

    companion object {
        const val QUESTION_CAP = 200
        const val MIN_QUESTION = 3
        const val REVEAL_MS = 1_100L
    }
}
