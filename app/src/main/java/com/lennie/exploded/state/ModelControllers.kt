package com.lennie.exploded.state

import com.lennie.exploded.data.AiResult
import com.lennie.exploded.data.AiService
import com.lennie.exploded.data.FailKind
import com.lennie.exploded.data.GenerateResult
import com.lennie.exploded.data.LoadResult
import com.lennie.exploded.data.ModelStore
import com.lennie.exploded.domain.Comparison
import com.lennie.exploded.domain.PromptRules
import com.lennie.exploded.domain.ShareCode
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Remix (add-on 4): "make it electric" turns the open model into a new, saved variant. */
class RemixController internal constructor(
    private val host: StoreHost,
    private val ai: AiService,
    private val models: ModelStore,
) {
    private var remixJob: Job? = null

    internal fun cancel() {
        remixJob?.cancel()
        host.update { it.copy(remix = RemixState()) }
    }

    fun setInstruction(text: String) =
        host.update { it.copy(remix = it.remix.copy(instruction = text.take(INSTRUCTION_CAP), error = null)) }

    fun submit() {
        val s = host.current
        val model = s.model ?: return
        if (s.remix.running) return
        val instruction = s.remix.instruction.trim()
        when (val check = PromptRules.check(instruction)) {
            is PromptRules.Check.Rejected -> {
                host.update { it.copy(remix = it.remix.copy(error = check.message)) }
                return
            }
            is PromptRules.Check.Ok -> Unit
        }
        host.update { it.copy(remix = it.remix.copy(running = true, error = null)) }
        val onFailure = {
            host.update {
                it.copy(remix = it.remix.copy(running = false, error = "Couldn't save the remix. Try again."))
            }
        }
        remixJob = host.scope.launchOrRecover(onFailure) {
            val message: String? = when (val r = ai.remix(model.spec, instruction)) {
                is GenerateResult.Ok -> {
                    val saved = models.saveRemix(r.spec, model, instruction)
                    host.update { it.copy(remix = RemixState()) }
                    host.open(saved)
                    host.toast("Saved \"${r.spec.title}\" as version ${saved.version}")
                    null
                }
                is GenerateResult.Refused -> r.message
                is GenerateResult.InvalidPrompt -> r.message
                is GenerateResult.RateLimited -> r.message
                is GenerateResult.Paused -> r.message
                is GenerateResult.Failed -> r.message
                GenerateResult.Offline -> "You're offline. Remix needs a connection."
                GenerateResult.NotConfigured -> "Remix isn't set up in this build."
            }
            if (message != null) host.update { it.copy(remix = it.remix.copy(running = false, error = message)) }
        }
    }

    companion object {
        const val INSTRUCTION_CAP = 200
    }
}

/** Share codes (add-on 15): a 6-character code anyone with EXPLODED can open for 90 days. */
class ShareController internal constructor(
    private val host: StoreHost,
    private val ai: AiService,
    private val models: ModelStore,
) {
    fun create() {
        val s = host.current
        val model = s.model ?: return
        if (s.share.creating) return
        host.update { it.copy(share = it.share.copy(creating = true, error = null, code = null)) }
        host.scope.launch {
            val r = ai.share(model.spec)
            if (host.current.model?.id != model.id) return@launch
            host.update {
                when (r) {
                    is AiResult.Ok -> it.copy(share = it.share.copy(creating = false, code = r.value))
                    is AiResult.Failed -> it.copy(share = it.share.copy(creating = false, error = r.message))
                }
            }
        }
    }

    fun setInput(text: String) = host.update {
        it.copy(
            share = it.share.copy(input = text.take(INPUT_CAP), error = null),
        )
    }

    private var openJob: Job? = null

    internal fun cancelOpen() {
        openJob?.cancel()
        host.update { it.copy(share = it.share.copy(opening = false)) }
    }

    fun open() {
        val s = host.current
        if (s.share.opening) return
        val code = ShareCode.normalize(s.share.input)
        if (code == null) {
            host.update {
                it.copy(
                    share = it.share.copy(error = "Codes are ${ShareCode.LENGTH} letters and numbers, like 7KQ-M4P."),
                )
            }
            return
        }
        host.update { it.copy(share = it.share.copy(opening = true, error = null)) }
        val onFailure = {
            host.update {
                it.copy(share = it.share.copy(opening = false, error = "Couldn't save that model. Try again."))
            }
        }
        openJob = host.scope.launchOrRecover(onFailure) {
            // Opened before? It's in the Library, no network needed.
            val local = models.findShared(code)
            if (local != null) {
                models.touch(local.id)
                host.update { it.copy(share = it.share.copy(opening = false, input = "")) }
                host.open(local)
                return@launchOrRecover
            }
            when (val r = ai.openShare(code)) {
                is AiResult.Ok -> {
                    val saved = models.saveShared(r.value, code)
                    host.update { it.copy(share = it.share.copy(opening = false, input = "")) }
                    host.open(saved)
                    host.toast("Added \"${r.value.title}\" to your Library")
                }
                is AiResult.Failed -> {
                    val message = if (r.kind == FailKind.NOT_FOUND) NOT_FOUND else r.message
                    host.update { it.copy(share = it.share.copy(opening = false, error = message)) }
                }
            }
        }
    }

    internal fun reset() = host.update { it.copy(share = it.share.copy(code = null, creating = false, error = null)) }

    private companion object {
        const val INPUT_CAP = 12
        const val NOT_FOUND = "No model with that code. Codes last 90 days."
    }
}

/** Compare mode (add-on 16): a second model beside the first, with what they share and how they differ. */
class CompareController internal constructor(
    private val host: StoreHost,
    private val ai: AiService,
    private val models: ModelStore,
) {
    private var job: Job? = null

    fun pick(otherId: String) {
        val s = host.current
        val model = s.model ?: return
        if (otherId == model.id) return
        job?.cancel()
        host.update { it.copy(compare = CompareState(loadingId = otherId, loading = true)) }
        job = host.scope.launch {
            val other = (models.load(otherId) as? LoadResult.Ok)?.model
            if (other == null) {
                host.update { it.copy(compare = CompareState(error = "That model couldn't be opened.")) }
                return@launch
            }
            // Facts first, instantly and offline; Claude's comparison replaces them when it arrives.
            host.update {
                val facts = Comparison.offline(model.spec, other.spec)
                it.copy(compare = CompareState(other = other, comparison = facts, loading = true))
            }
            val r = ai.compare(model.spec, other.spec)
            if (host.current.model?.id != model.id || host.current.compare.other?.id != other.id) return@launch
            host.update {
                when (r) {
                    is AiResult.Ok -> it.copy(compare = it.compare.copy(comparison = r.value, loading = false))
                    is AiResult.Failed -> it.copy(
                        compare = it.compare.copy(loading = false, error = if (r.isOffline()) null else r.message),
                    )
                }
            }
        }
    }

    fun clear() {
        job?.cancel()
        host.update { it.copy(compare = CompareState()) }
    }
}
