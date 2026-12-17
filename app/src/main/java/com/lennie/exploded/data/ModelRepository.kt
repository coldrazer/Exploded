package com.lennie.exploded.data

import com.lennie.exploded.data.db.AchievementEntity
import com.lennie.exploded.data.db.ChallengeResultEntity
import com.lennie.exploded.data.db.ExplodedDatabase
import com.lennie.exploded.data.db.LibraryRow
import com.lennie.exploded.data.db.ModelEntity
import com.lennie.exploded.data.db.ModelSource
import com.lennie.exploded.data.db.QuizAttemptEntity
import com.lennie.exploded.data.db.ReviewItemEntity
import com.lennie.exploded.data.db.TextVariantEntity
import com.lennie.exploded.domain.Badge
import com.lennie.exploded.domain.Depth
import com.lennie.exploded.domain.Language
import com.lennie.exploded.domain.Leitner
import com.lennie.exploded.domain.ParseResult
import com.lennie.exploded.domain.PromptRules
import com.lennie.exploded.domain.SceneSpec
import com.lennie.exploded.domain.SpecLimits
import com.lennie.exploded.domain.SpecParser
import com.lennie.exploded.domain.TextOverlay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import java.util.UUID

/** A model ready to render: its row id plus the parsed, validated spec. */
data class LoadedModel(
    val id: String,
    val source: ModelSource,
    val spec: SceneSpec,
    val parentId: String? = null,
    val version: Int = 1,
)

sealed interface LoadResult {
    data class Ok(val model: LoadedModel) : LoadResult
    data object Missing : LoadResult

    /** Stored JSON no longer parses (for example an older schema). It is kept, but must be regenerated. */
    data class NeedsRegeneration(val id: String, val title: String, val reason: String) : LoadResult
}

/** Library storage contract; the Room implementation is below, tests use a fake. */
interface ModelStore {
    fun library(): Flow<List<LibraryRow>>
    suspend fun load(id: String): LoadResult
    suspend fun findByPrompt(prompt: String): LoadedModel?
    suspend fun saveGenerated(spec: SceneSpec, prompt: String): LoadedModel

    /** Add-on 4: a remix is a new user model that remembers its parent. Same instruction twice returns the same row. */
    suspend fun saveRemix(spec: SceneSpec, parent: LoadedModel, instruction: String): LoadedModel

    /** Add-on 15: a model opened from a share code. Opening the same code twice reuses the row. */
    suspend fun saveShared(spec: SceneSpec, code: String): LoadedModel
    suspend fun findShared(code: String): LoadedModel?
    suspend fun touch(id: String)

    /** Deletes a generated, remixed or shared model. Curated models can't be deleted. */
    suspend fun deleteUserModel(id: String): Boolean
    suspend fun recordQuiz(modelId: String, score: Int)
    suspend fun bestScore(modelId: String): Int?
}

/** Rewritten texts per model, depth and language (add-ons 5 and 20). */
interface TextStore {
    suspend fun overlay(modelId: String, depth: Depth, language: Language): TextOverlay?
    suspend fun saveOverlay(modelId: String, overlay: TextOverlay)
}

/** Review queue, badges and challenge results (add-ons 8 and 14). */
interface LearningStore {
    suspend fun reviewItem(modelId: String, question: Int): Leitner.Item?

    /** Saves [item], or removes the question from review when [item] is null. */
    suspend fun putReview(modelId: String, question: Int, item: Leitner.Item?)
    suspend fun dueReviews(nowMs: Long, limit: Int): List<Leitner.Item>
    suspend fun dueCount(nowMs: Long): Int
    suspend fun badges(modelId: String): Set<Badge>

    /** True when the badge is new. */
    suspend fun award(modelId: String, badge: Badge): Boolean
    suspend fun masteredCount(): Int
    suspend fun recordChallenge(modelId: String, score: Int, seconds: Long, mistakes: Int)
    suspend fun bestChallenge(modelId: String): Int?
}

class RoomModelStore(
    private val db: ExplodedDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
) : ModelStore {

    override fun library(): Flow<List<LibraryRow>> = db.models().observeLibrary(LIBRARY_LIMIT)

    override suspend fun load(id: String): LoadResult {
        val row = db.models().get(id) ?: return LoadResult.Missing
        if (row.schemaVersion != SpecLimits.SCHEMA_VERSION) {
            return LoadResult.NeedsRegeneration(row.id, row.title, "saved with an older format")
        }
        return when (val parsed = withContext(Dispatchers.Default) { SpecParser.parse(row.specJson) }) {
            is ParseResult.Ok -> LoadResult.Ok(LoadedModel(row.id, row.source, parsed.spec, row.parentId, row.version))
            is ParseResult.Invalid -> LoadResult.NeedsRegeneration(row.id, row.title, parsed.issues.first().toString())
            is ParseResult.Malformed -> LoadResult.NeedsRegeneration(row.id, row.title, parsed.reason)
        }
    }

    override suspend fun findByPrompt(prompt: String): LoadedModel? = findByKey(promptHash(prompt))

    override suspend fun findShared(code: String): LoadedModel? = findByKey(sharedKey(code))

    private suspend fun findByKey(key: String): LoadedModel? {
        val row = db.models().getByPromptHash(key) ?: return null
        return (load(row.id) as? LoadResult.Ok)?.model
    }

    override suspend fun saveGenerated(spec: SceneSpec, prompt: String): LoadedModel =
        saveUserModel(spec, promptHash(prompt), ModelSource.GENERATED, parentId = null, version = 1)

    override suspend fun saveRemix(spec: SceneSpec, parent: LoadedModel, instruction: String): LoadedModel =
        saveUserModel(spec, remixKey(parent.id, instruction), ModelSource.GENERATED, parent.id, parent.version + 1)

    override suspend fun saveShared(spec: SceneSpec, code: String): LoadedModel =
        saveUserModel(spec, sharedKey(code), ModelSource.SHARED, parentId = null, version = 1)

    private suspend fun saveUserModel(
        spec: SceneSpec,
        key: String,
        source: ModelSource,
        parentId: String?,
        version: Int,
    ): LoadedModel {
        val now = clock()
        val existing = db.models().getByPromptHash(key)
        val prefix = if (source == ModelSource.SHARED) "shr" else "gen"
        val id = existing?.id ?: "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        db.models().insertUserModelTrimmed(
            ModelEntity(
                id = id,
                title = spec.title,
                prompt = spec.prompt,
                promptHash = key,
                specJson = SpecParser.encode(spec),
                source = source,
                schemaVersion = spec.schemaVersion,
                sortOrder = USER_SORT_ORDER,
                createdAtUtc = existing?.createdAtUtc ?: now,
                lastOpenedAtUtc = now,
                parentId = parentId,
                version = version,
            ),
            keep = MAX_USER_MODELS,
        )
        return LoadedModel(id, source, spec, parentId, version)
    }

    override suspend fun touch(id: String) = db.models().touch(id, clock())

    override suspend fun deleteUserModel(id: String): Boolean = db.models().deleteUserModel(id) > 0

    override suspend fun recordQuiz(modelId: String, score: Int) {
        db.quiz().insert(QuizAttemptEntity(modelId = modelId, score = score, takenAtUtc = clock()))
    }

    override suspend fun bestScore(modelId: String): Int? = db.quiz().bestScore(modelId)

    companion object {
        const val LIBRARY_LIMIT = 60
        const val MAX_USER_MODELS = 40
        const val USER_SORT_ORDER = 1000

        fun promptHash(prompt: String): String = sha256(PromptRules.normalize(prompt))

        fun remixKey(parentId: String, instruction: String): String =
            sha256("remix|$parentId|${PromptRules.normalize(instruction)}")

        fun sharedKey(code: String): String = sha256("share|${code.uppercase()}")

        private fun sha256(text: String): String =
            MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}

class RoomTextStore(
    private val db: ExplodedDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
) : TextStore {
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun overlay(modelId: String, depth: Depth, language: Language): TextOverlay? {
        val row = db.texts().get(modelId, depth, language) ?: return null
        return try {
            json.decodeFromString(TextOverlay.serializer(), row.overlayJson)
        } catch (e: SerializationException) {
            null
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    override suspend fun saveOverlay(modelId: String, overlay: TextOverlay) {
        db.texts().upsert(
            TextVariantEntity(
                modelId = modelId,
                depth = overlay.depth,
                language = overlay.language,
                overlayJson = json.encodeToString(TextOverlay.serializer(), overlay),
                createdAtUtc = clock(),
            ),
        )
    }
}

class RoomLearningStore(
    private val db: ExplodedDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
) : LearningStore {

    override suspend fun reviewItem(modelId: String, question: Int): Leitner.Item? =
        db.learning().review(modelId, question)?.toItem()

    override suspend fun putReview(modelId: String, question: Int, item: Leitner.Item?) {
        if (item == null) {
            db.learning().deleteReview(modelId, question)
        } else {
            db.learning().upsertReview(ReviewItemEntity(item.modelId, item.questionIndex, item.box, item.dueAtMs))
        }
    }

    override suspend fun dueReviews(nowMs: Long, limit: Int): List<Leitner.Item> =
        db.learning().due(nowMs, limit.coerceIn(1, MAX_REVIEW_BATCH)).map { it.toItem() }

    override suspend fun dueCount(nowMs: Long): Int = db.learning().dueCount(nowMs)

    override suspend fun badges(modelId: String): Set<Badge> = db.learning().badges(modelId).toSet()

    override suspend fun award(modelId: String, badge: Badge): Boolean =
        db.learning().insertBadge(AchievementEntity(modelId, badge, clock())) != -1L

    override suspend fun masteredCount(): Int = db.learning().masteredCount(Badge.entries.size)

    override suspend fun recordChallenge(modelId: String, score: Int, seconds: Long, mistakes: Int) {
        db.learning().insertChallenge(
            ChallengeResultEntity(
                modelId = modelId,
                score = score,
                seconds = seconds,
                mistakes = mistakes,
                finishedAtUtc = clock(),
            ),
        )
    }

    override suspend fun bestChallenge(modelId: String): Int? = db.learning().bestChallenge(modelId)

    private fun ReviewItemEntity.toItem() = Leitner.Item(modelId, questionIndex, box, dueAtUtc)

    companion object {
        const val MAX_REVIEW_BATCH = 20
    }
}
