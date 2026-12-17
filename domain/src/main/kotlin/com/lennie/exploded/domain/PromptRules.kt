package com.lennie.exploded.domain

/** Rules for user prompts, shared in spirit with proxy/src/prompt.ts. */
object PromptRules {

    sealed interface Check {
        data class Ok(val normalized: String) : Check
        data class Rejected(val message: String) : Check
    }

    private val whitespace = Regex("\\s+")

    /** Lowercased, trimmed, whitespace collapsed: the cache key input. */
    fun normalize(prompt: String): String = prompt.trim().replace(whitespace, " ").lowercase()

    fun check(prompt: String): Check {
        val trimmed = prompt.trim().replace(whitespace, " ")
        return when {
            trimmed.length < SpecLimits.PROMPT_MIN ->
                Check.Rejected("Ask about an object, like \"How does a jet engine work?\"")
            trimmed.length > SpecLimits.PROMPT_MAX ->
                Check.Rejected("Keep it under ${SpecLimits.PROMPT_MAX} characters.")
            trimmed.any { it.isISOControl() } ->
                Check.Rejected("Remove control characters from the question.")
            else -> Check.Ok(normalize(trimmed))
        }
    }
}

object QuizScoring {
    /** Number of correct answers; unanswered (null) or out-of-range answers score zero. */
    fun score(quiz: List<QuizItem>, answers: List<Int?>): Int =
        quiz.indices.count { i -> answers.getOrNull(i) == quiz[i].answerIndex }
}
