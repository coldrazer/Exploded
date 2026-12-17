package com.lennie.exploded.domain

/** Narrated tour (add-on 13): one stop per narration line, each driving what the model shows. */
data class TourStop(
    val text: String,
    /** Assembly step to show, or null for free explode. */
    val stepIndex: Int?,
    val partIds: List<String>,
    /** Free-mode explode fraction when [stepIndex] is null. */
    val explode: Float?,
)

object TourBuilder {

    /** Average narration pace used when no speech engine reports progress. */
    const val WORDS_PER_SECOND = 2.6f
    private const val FUNCTION_CHARS = 160

    /** Claude's tour when the spec has a valid one, otherwise a tour built from the steps. */
    fun build(spec: SceneSpec): List<TourStop> {
        spec.tour?.takeIf { it.size >= SpecLimits.TOUR_MIN }?.let { authored ->
            val ids = spec.parts.map { it.id }.toSet()
            return authored.map { s ->
                TourStop(
                    text = s.text,
                    stepIndex = s.stepIndex?.takeIf { it in spec.steps.indices },
                    partIds = s.partIds.filter { it in ids },
                    explode = s.explode?.let { PoseEngine.sanitizeFraction(it) },
                )
            }
        }
        val byId = spec.parts.associateBy { it.id }
        val stops = mutableListOf<TourStop>()
        stops += TourStop("${spec.title}. ${spec.summary}", null, emptyList(), 0f)
        stops += TourStop(
            "It's made of ${spec.parts.size} parts. Here they are, pulled apart along the way they come off.",
            null,
            emptyList(),
            1f,
        )
        spec.steps.forEachIndexed { k, step ->
            val lead = step.partIds.firstNotNullOfOrNull { byId[it] }
            val detail = lead?.let { " The ${it.name.lowercase()}: ${shorten(it.function)}" }.orEmpty()
            stops += TourStop("Step ${k + 1}. ${step.caption}$detail", k, step.partIds, null)
        }
        stops += TourStop(
            "That's the ${spec.title.lowercase()}. Open the quiz to see what stuck.",
            null,
            emptyList(),
            PoseEngine.sanitizeFraction(0.35f),
        )
        return stops
    }

    fun secondsFor(text: String): Float {
        val words = text.trim().split(Regex("\\s+")).count { it.isNotEmpty() }
        return maxOf(3f, words / WORDS_PER_SECOND + 1f)
    }

    private fun shorten(text: String): String =
        if (text.length <= FUNCTION_CHARS) text else text.take(FUNCTION_CHARS).substringBeforeLast(' ') + "…"
}
