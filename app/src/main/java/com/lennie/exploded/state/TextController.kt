package com.lennie.exploded.state

import android.util.Log
import com.lennie.exploded.data.AiResult
import com.lennie.exploded.data.AiService
import com.lennie.exploded.data.TextStore
import com.lennie.exploded.domain.Depth
import com.lennie.exploded.domain.Language
import com.lennie.exploded.domain.Overlays
import com.lennie.exploded.domain.TextOverlay
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Explanation depth (add-on 5) and language (add-on 20). Rewrites are fetched once per model,
 * depth and language, checked against the model, then kept in Room so they work offline after.
 */
class TextController internal constructor(
    private val host: StoreHost,
    private val ai: AiService,
    private val texts: TextStore,
    private val prefs: Preferences,
) {
    private var job: Job? = null

    fun setDepth(depth: Depth) {
        if (host.current.texts.depth == depth) return
        prefs.depth = depth
        host.update { it.copy(texts = it.texts.copy(depth = depth)) }
        reload()
    }

    fun setLanguage(language: Language) {
        if (host.current.texts.language == language) return
        prefs.language = language
        host.update { it.copy(texts = it.texts.copy(language = language)) }
        reload()
    }

    internal fun reload() {
        job?.cancel()
        val s = host.current
        val model = s.model ?: return
        val depth = s.texts.depth
        val language = s.texts.language
        if (depth == Depth.STUDENT && language == Language.EN) {
            host.update { it.copy(shownSpec = model.spec, texts = it.texts.copy(loading = false, error = null)) }
            return
        }
        host.update { it.copy(texts = it.texts.copy(loading = true, error = null)) }
        job = host.scope.launch {
            var error: String? = null
            val overlay: TextOverlay? = texts.overlay(model.id, depth, language)?.takeIf {
                Overlays.validate(model.spec, it).isEmpty()
            }
                ?: when (val r = ai.rewrite(model.spec, depth, language)) {
                    is AiResult.Ok -> r.value.also { texts.saveOverlay(model.id, it) }
                    is AiResult.Failed -> {
                        Log.i(TAG, "rewrite unavailable: ${r.kind}")
                        error = "Showing the original text. ${r.message}"
                        null
                    }
                }
            val now = host.current
            if (now.model?.id != model.id || now.texts.depth != depth || now.texts.language != language) return@launch
            host.update {
                it.copy(
                    shownSpec = Overlays.apply(model.spec, overlay),
                    texts = it.texts.copy(loading = false, error = error),
                )
            }
        }
    }

    private companion object {
        const val TAG = "EXPLODED/texts"
    }
}
