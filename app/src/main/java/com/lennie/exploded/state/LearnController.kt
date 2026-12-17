package com.lennie.exploded.state

import com.lennie.exploded.data.LearningStore
import com.lennie.exploded.data.LoadResult
import com.lennie.exploded.data.LoadedModel
import com.lennie.exploded.data.ModelStore
import com.lennie.exploded.domain.Badge
import com.lennie.exploded.domain.Leitner
import kotlinx.coroutines.launch

/** Mastery and review (add-on 14): Leitner review of missed questions, badges, mastered count. */
class LearnController internal constructor(
    private val host: StoreHost,
    private val learning: LearningStore,
    private val models: ModelStore,
) {

    internal fun onModelShown(model: LoadedModel) {
        host.scope.launch {
            val badges = learning.badges(model.id)
            val best = learning.bestChallenge(model.id)
            if (host.current.model?.id != model.id) return@launch
            host.update { it.copy(learn = it.learn.copy(badges = badges, bestChallenge = best)) }
            refreshCounts()
        }
    }

    fun refresh() {
        host.scope.launch { refreshCounts() }
    }

    private suspend fun refreshCounts() {
        val due = learning.dueCount(host.now())
        val mastered = learning.masteredCount()
        host.update { it.copy(learn = it.learn.copy(dueCount = due, mastered = mastered)) }
    }

    /** Every missed question enters review; questions already in review move up a box when right. */
    internal fun onQuizSubmitted(model: LoadedModel, answers: List<Int?>, score: Int) {
        host.scope.launch {
            val now = host.now()
            model.spec.quiz.forEachIndexed { i, q ->
                val correct = answers.getOrNull(i) == q.answerIndex
                val existing = learning.reviewItem(model.id, i)
                if (correct && existing == null) return@forEachIndexed
                learning.putReview(model.id, i, Leitner.onAnswer(existing, model.id, i, correct, now))
            }
            if (score == model.spec.quiz.size) award(model.id, Badge.QUIZ_PERFECT) else refreshCounts()
        }
    }

    /** Awards [badge] on [modelId]; new badges get a sound and a toast, a third one says "mastered". */
    internal suspend fun award(modelId: String, badge: Badge) {
        if (learning.award(modelId, badge)) {
            val badges = learning.badges(modelId)
            if (host.current.model?.id == modelId) host.update { it.copy(learn = it.learn.copy(badges = badges)) }
            host.sound(SoundKind.BADGE)
            host.toast(
                if (Badge.mastered(
                        badges,
                    )
                ) {
                    "Mastered! All three badges on this model."
                } else {
                    "Badge earned: ${badge.label}"
                },
            )
        }
        refreshCounts()
    }

    fun startReview() {
        host.scope.launch {
            val due = learning.dueReviews(host.now(), REVIEW_BATCH)
            val specs = HashMap<String, LoadedModel?>()
            val cards = due.mapNotNull { item ->
                val model = specs.getOrPut(item.modelId) { (models.load(item.modelId) as? LoadResult.Ok)?.model }
                val quiz = model?.spec?.quiz?.getOrNull(item.questionIndex) ?: return@mapNotNull null
                ReviewCard(item, model.spec.title, quiz)
            }
            host.update { it.copy(panel = SidePanel.LEARN, learn = it.learn.copy(review = ReviewSession(cards))) }
        }
    }

    fun answerReview(option: Int) {
        val session = host.current.learn.review ?: return
        val card = session.card ?: return
        if (session.chosen != null || option !in card.quiz.options.indices) return
        val correct = option == card.quiz.answerIndex
        host.update {
            it.copy(
                learn = it.learn.copy(
                    review = session.copy(chosen = option, correct = session.correct + if (correct) 1 else 0),
                ),
            )
        }
        host.sound(if (correct) SoundKind.SUCCESS else SoundKind.WRONG)
        host.scope.launch {
            val next = Leitner.onAnswer(card.item, card.item.modelId, card.item.questionIndex, correct, host.now())
            learning.putReview(card.item.modelId, card.item.questionIndex, next)
        }
    }

    fun nextReview() {
        val session = host.current.learn.review ?: return
        if (session.chosen == null && !session.finished) return
        host.update { it.copy(learn = it.learn.copy(review = session.copy(index = session.index + 1, chosen = null))) }
        if (session.index + 1 >= session.cards.size) refresh()
    }

    fun endReview() {
        host.update { it.copy(learn = it.learn.copy(review = null)) }
        refresh()
    }

    companion object {
        const val REVIEW_BATCH = 10
    }
}
