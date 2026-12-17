package com.lennie.exploded.state

import com.lennie.exploded.data.AiResult
import com.lennie.exploded.data.AiService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

data class Lesson(
    val target: String = "",
    val question: String = "",
    val text: String = "",
    val highlights: Set<String> = emptySet(),
    val pending: Boolean = false,
    val generated: Boolean = false,
)

val UiState.lessonScene get() = detail?.scene ?: shownSpec ?: model?.spec
val UiState.lessonPart get() = lessonScene?.parts?.let { parts ->
    detail?.let { parts[it.selected] } ?: parts.find { it.id == (handled ?: selectedPartId) } ?: parts.firstOrNull()
}
val UiState.lessonKey get() = "${lessonScene?.id}/${lessonPart?.id}"
val UiState.lesson get() = instruction.takeIf { it.target == lessonKey } ?: Lesson(lessonKey)

class Instructor internal constructor(
    private val host: StoreHost,
    private val ai: AiService,
    private val narrator: Narrator,
) {
    private var task: Job? = null
    private var speech: Job? = null
    fun edit(question: String) {
        task?.cancel()
        host.update { it.copy(instruction = Lesson(it.lessonKey, question.take(200))) }
    }
    fun ask() {
        val s = host.current
        val spec = s.lessonScene ?: return
        val part = s.lessonPart ?: return
        val lesson = s.lesson
        val query = lesson.question.trim()
        if (query.length < 3 || lesson.pending) return
        task?.cancel()
        host.update { it.copy(instruction = lesson.copy(pending = true)) }
        task = host.scope.launch {
            val answer = if (ai.configured) {
                val context = spec.copy(
                    title = spec.title.take(60),
                    summary = spec.summary.take(400),
                    steps = spec.steps.take(12).map { it.copy(caption = it.caption.take(160)) },
                    parts = spec.parts.map {
                        it.copy(
                            failureEffect = it.failureEffect.take(280).ifBlank { "See the surrounding assembly." },
                            function = it.function.take(280), name = it.name.take(40),
                        )
                    },
                )
                val prompt = "At ${s.texts.depth.name.lowercase()} level. " + query
                try {
                    (ai.ask(context, part.id, prompt.take(200)) as? AiResult.Ok)?.value
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (e: Exception) {
                    null
                }
            } else {
                null
            }
            ensureActive()
            val offline = when {
                listOf("remove", "fail", "break").any { query.contains(it, true) } ->
                    part.failureEffect.ifBlank { s.detail?.node?.text ?: spec.summary }
                query.contains("flow", true) -> s.detail?.drawing?.instruction ?: spec.summary
                else -> part.function
            }
            host.update {
                if (it.instruction.target != lesson.target) {
                    it
                } else {
                    it.copy(
                        instruction = lesson.copy(
                            text = answer?.answer ?: offline,
                            generated = answer != null,
                            highlights = answer?.mentionedPartIds.orEmpty().toSet() + part.id,
                        ),
                    )
                }
            }
        }
    }
    fun read() {
        val s = host.current
        if (s.muted || s.lesson.text.isBlank()) return
        stop()
        speech = host.scope.launch {
            if (!narrator.speak(s.lesson.text, s.texts.language))host.toast("Speech unavailable. Read the caption.")
        }
    }
    fun stop() {
        if (speech?.isActive == true) narrator.stop()
        speech?.cancel()
    }
}
