package com.lennie.exploded.domain

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Explanation depth (add-on 5). */
@Serializable
enum class Depth(val label: String) {
    @SerialName("kid")
    KID("Kid"),

    @SerialName("student")
    STUDENT("Student"),

    @SerialName("engineer")
    ENGINEER("Engineer"),
}

/** Languages a model's text can be rewritten into (add-on 20). UI chrome stays English. */
@Serializable
enum class Language(val code: String, val label: String) {
    @SerialName("en")
    EN("en", "English"),

    @SerialName("es")
    ES("es", "Español"),

    @SerialName("fr")
    FR("fr", "Français"),

    @SerialName("de")
    DE("de", "Deutsch"),

    @SerialName("ja")
    JA("ja", "日本語"),

    @SerialName("zh")
    ZH("zh", "中文"),
}

/**
 * A rewrite of every reader-facing string in a spec, at a [Depth] and in a [Language].
 * Geometry, ids, step membership and quiz answers never change, so an overlay can't break a model.
 */
@Serializable
data class TextOverlay(
    val depth: Depth,
    val language: Language,
    val title: String,
    val summary: String,
    val parts: List<PartText>,
    val steps: List<String>,
    val quiz: List<QuizText>,
)

@Serializable
data class PartText(val id: String, val name: String, val function: String, val failureEffect: String)

@Serializable
data class QuizText(val question: String, val options: List<String>, val explanation: String)

object Overlays {

    /** Problems that make an overlay unusable for [spec]; empty means it can be applied. */
    fun validate(spec: SceneSpec, overlay: TextOverlay): List<SpecIssue> {
        val issues = mutableListOf<SpecIssue>()
        val ids = spec.parts.map { it.id }.toSet()
        if (overlay.parts.map { it.id }.toSet() != ids) {
            issues += SpecIssue("parts", "must cover exactly the spec's parts")
        }
        if (overlay.steps.size != spec.steps.size) issues += SpecIssue("steps", "must have ${spec.steps.size} captions")
        if (overlay.quiz.size != spec.quiz.size) issues += SpecIssue("quiz", "must have ${spec.quiz.size} items")
        overlay.quiz.forEachIndexed { i, q ->
            if (q.options.size != SpecLimits.QUIZ_OPTIONS) issues += SpecIssue("quiz[$i].options", "needs 4 options")
        }
        // Applying must still produce a valid spec (length limits, blank checks).
        if (issues.isEmpty()) {
            SpecValidator.validate(applyUnchecked(spec, overlay)).let { issues += it }
        }
        return issues
    }

    /** Returns [spec] with the overlay's text, or [spec] unchanged if the overlay doesn't fit. */
    fun apply(spec: SceneSpec, overlay: TextOverlay?): SceneSpec {
        if (overlay == null) return spec
        return if (validate(spec, overlay).isEmpty()) applyUnchecked(spec, overlay) else spec
    }

    private fun applyUnchecked(spec: SceneSpec, o: TextOverlay): SceneSpec {
        val byId = o.parts.associateBy { it.id }
        return spec.copy(
            title = o.title,
            summary = o.summary,
            parts = spec.parts.map { p ->
                byId[p.id]?.let { t ->
                    p.copy(name = t.name, function = t.function, failureEffect = t.failureEffect)
                } ?: p
            },
            steps = spec.steps.mapIndexed { i, s -> s.copy(caption = o.steps.getOrElse(i) { s.caption }) },
            quiz = spec.quiz.mapIndexed { i, q ->
                o.quiz.getOrNull(i)?.let { t ->
                    q.copy(question = t.question, options = t.options, explanation = t.explanation)
                } ?: q
            },
            // Authored tour text is in the original language; the app rebuilds the tour from the overlay.
            tour = if (o.language == Language.EN && o.depth == Depth.STUDENT) spec.tour else null,
        )
    }
}

/** Compact, size-bounded model context sent with ask, what-if, rewrite and compare requests. */
object ContextBuilder {

    @Serializable
    data class PartContext(
        val id: String,
        val name: String,
        val primitive: Primitive,
        val function: String,
        val failureEffect: String? = null,
        val parentId: String? = null,
        val step: Int? = null,
    )

    @Serializable
    data class ModelContext(
        val title: String,
        val summary: String,
        val parts: List<PartContext>,
        val steps: List<String>,
        val focusPartId: String? = null,
    )

    private const val SHORT = 160
    private val json = Json { explicitNulls = false }

    fun build(spec: SceneSpec, focusPartId: String? = null, fullText: Boolean = false): ModelContext {
        val step = PoseEngine.stepIndexOf(spec)
        return ModelContext(
            title = spec.title,
            summary = spec.summary,
            parts = spec.parts.map { p ->
                val focus = fullText || p.id == focusPartId
                PartContext(
                    id = p.id,
                    name = p.name,
                    primitive = p.primitive,
                    function = if (focus) p.function else p.function.take(SHORT),
                    failureEffect = if (focus) p.failureEffect else null,
                    parentId = p.parentId,
                    step = step[p.id]?.takeIf { it >= 0 },
                )
            },
            steps = spec.steps.map { it.caption },
            focusPartId = focusPartId?.takeIf { id -> spec.parts.any { it.id == id } },
        )
    }

    fun encode(context: ModelContext): String = json.encodeToString(ModelContext.serializer(), context)
}

/** Answer to "ask the part" (add-on 2). */
@Serializable
data class AskAnswer(val answer: String, val mentionedPartIds: List<String> = emptyList()) {
    fun sanitized(spec: SceneSpec): AskAnswer {
        val ids = spec.parts.map { it.id }.toSet()
        return copy(
            answer = answer.take(ANSWER_MAX),
            mentionedPartIds = mentionedPartIds.filter {
                it in ids
            }.distinct().take(8),
        )
    }

    companion object {
        const val ANSWER_MAX = 600
    }
}

/** What-if failure chain (add-on 3): the order in which a failure spreads. */
@Serializable
data class FailureChain(val summary: String, val links: List<FailureLink>, val offline: Boolean = false) {
    fun sanitized(spec: SceneSpec): FailureChain {
        val ids = spec.parts.map { it.id }.toSet()
        return copy(
            summary = summary.take(280),
            links = links.filter {
                it.partId in ids
            }.distinctBy { it.partId }.take(MAX_LINKS).map { it.copy(effect = it.effect.take(200)) },
        )
    }

    companion object {
        const val MAX_LINKS = 12

        /** No network: the part's own failure effect plus the parts that ride on it. */
        fun offline(spec: SceneSpec, partId: String): FailureChain? {
            val part = spec.parts.firstOrNull { it.id == partId } ?: return null
            val riders = spec.parts.filter { it.parentId == partId }
            return FailureChain(
                summary = part.failureEffect,
                links = listOf(FailureLink(part.id, part.failureEffect)) +
                    riders.map { FailureLink(it.id, "Mounted on the ${part.name.lowercase()}, so it fails with it.") },
                offline = true,
            )
        }
    }
}

@Serializable
data class FailureLink(val partId: String, val effect: String)

/** Compare mode (add-on 16). */
@Serializable
data class Comparison(
    val summary: String,
    val similarities: List<String>,
    val differences: List<String>,
    val offline: Boolean = false,
) {
    companion object {
        /** Facts computable without a model call, used offline. */
        fun offline(a: SceneSpec, b: SceneSpec): Comparison {
            val namesA = a.parts.map { normalizeName(it.name) }.toSet()
            val namesB = b.parts.map { normalizeName(it.name) }.toSet()
            val shared = (namesA intersect namesB).sorted()
            val primsA = a.parts.groupingBy { it.primitive }.eachCount()
            val primsB = b.parts.groupingBy { it.primitive }.eachCount()
            val gearsA = primsA[Primitive.GEAR] ?: 0
            val gearsB = primsB[Primitive.GEAR] ?: 0
            val similarities = buildList {
                if (shared.isNotEmpty()) add("Both have: ${shared.take(6).joinToString(", ")}.")
                if (gearsA > 0 && gearsB > 0) add("Both transmit motion through gears.")
                if ((a.motion != null) && (b.motion != null)) add("Both are moving mechanisms.")
            }
            val differences = buildList {
                add(
                    "${a.title}: ${a.parts.size} parts in ${a.steps.size} steps. " +
                        "${b.title}: ${b.parts.size} parts in ${b.steps.size} steps.",
                )
                if (gearsA != gearsB) add("Gears: ${a.title} has $gearsA, ${b.title} has $gearsB.")
                val ra = a.realSizeMeters
                val rb = b.realSizeMeters
                if (ra != null && rb != null) add("Real size: ${RealScale.describe(ra)} vs ${RealScale.describe(rb)}.")
            }
            return Comparison(
                summary = "${a.title} vs ${b.title}. Connect to get Claude's comparison of how they work.",
                similarities = similarities,
                differences = differences,
                offline = true,
            )
        }

        private fun normalizeName(name: String) = name.lowercase().replace(Regex("\\s*\\d+$"), "").trim()
    }
}

/** Share codes (add-on 15): 6 characters, no lookalikes (0/O, 1/I/L, U). */
object ShareCode {
    const val ALPHABET = "23456789ABCDEFGHJKMNPQRSTVWXYZ"
    const val LENGTH = 6

    /** Uppercases and drops spaces and dashes; null if it can't be a code. */
    fun normalize(input: String): String? {
        val code = input.uppercase().filterNot { it == ' ' || it == '-' }
        return code.takeIf { it.length == LENGTH && it.all { c -> c in ALPHABET } }
    }
}
