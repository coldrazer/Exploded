package com.lennie.exploded.domain

/** Mastery and review (add-on 14): Leitner boxes for missed quiz questions, plus badges. */
object Leitner {

    /** Days until a question in box n (1-based) is due again. Box 1 is due immediately. */
    val INTERVAL_DAYS = intArrayOf(0, 1, 3, 7, 21)
    const val MAX_BOX = 5
    private const val DAY_MS = 86_400_000L

    data class Item(val modelId: String, val questionIndex: Int, val box: Int, val dueAtMs: Long)

    /**
     * Result of answering a question. A wrong answer (re)enters box 1, due now. A right answer on a
     * question already in review moves it up a box; past the last box it retires (null).
     * A right answer on a question never missed creates nothing.
     */
    fun onAnswer(existing: Item?, modelId: String, questionIndex: Int, correct: Boolean, nowMs: Long): Item? {
        if (!correct) return Item(modelId, questionIndex, 1, nowMs)
        if (existing == null) return null
        val box = existing.box + 1
        if (box > MAX_BOX) return null
        return existing.copy(box = box, dueAtMs = nowMs + INTERVAL_DAYS[box - 1] * DAY_MS)
    }

    fun due(items: List<Item>, nowMs: Long): List<Item> =
        items.filter { it.dueAtMs <= nowMs }.sortedWith(compareBy({ it.dueAtMs }, { it.modelId }, { it.questionIndex }))
}

enum class Badge(val label: String, val symbol: String) {
    QUIZ_PERFECT("Perfect quiz", "★"),
    CHALLENGE_DONE("Rebuilt it", "⚙"),
    TOUR_DONE("Took the tour", "▶"),
    ;

    companion object {
        /** All three badges on a model means it's mastered. */
        fun mastered(badges: Set<Badge>): Boolean = badges.containsAll(entries)
    }
}
