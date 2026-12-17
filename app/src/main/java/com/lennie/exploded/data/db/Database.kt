package com.lennie.exploded.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import com.lennie.exploded.domain.Badge
import com.lennie.exploded.domain.Depth
import com.lennie.exploded.domain.Language
import kotlinx.coroutines.flow.Flow

/**
 * Where a model came from. Curated models ship in the APK and can't be deleted.
 * GENERATED covers new models and remixes (remixes have a parent); SHARED came in by share code.
 */
enum class ModelSource { CURATED, GENERATED, SHARED }

@Entity(
    tableName = "models",
    indices = [
        Index(value = ["prompt_hash"], unique = true),
        Index(value = ["last_opened_at_utc", "id"]),
    ],
)
data class ModelEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "title") val title: String,
    @ColumnInfo(name = "prompt") val prompt: String,
    /**
     * Dedupe key. For generated models the SHA-256 of the normalized prompt; for remixes and shared
     * models a hash of their own origin (see RoomModelStore), so they never collide with the original.
     */
    @ColumnInfo(name = "prompt_hash") val promptHash: String,
    @ColumnInfo(name = "spec_json") val specJson: String,
    @ColumnInfo(name = "source") val source: ModelSource,
    @ColumnInfo(name = "schema_version") val schemaVersion: Int,
    /** Display order for curated models; user models use 1000. */
    @ColumnInfo(name = "sort_order") val sortOrder: Int,
    @ColumnInfo(name = "created_at_utc") val createdAtUtc: Long,
    @ColumnInfo(name = "last_opened_at_utc") val lastOpenedAtUtc: Long,
    /** v2: the model this one was remixed from. Lineage only, no foreign key: a remix outlives its parent. */
    @ColumnInfo(name = "parent_id") val parentId: String? = null,
    /** v2: 1 for originals, parent version + 1 for remixes. */
    @ColumnInfo(name = "version", defaultValue = "1") val version: Int = 1,
)

@Entity(
    tableName = "quiz_attempts",
    foreignKeys = [
        ForeignKey(
            entity = ModelEntity::class,
            parentColumns = ["id"],
            childColumns = ["model_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["model_id"])],
)
data class QuizAttemptEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "model_id") val modelId: String,
    @ColumnInfo(name = "score") val score: Int,
    @ColumnInfo(name = "taken_at_utc") val takenAtUtc: Long,
)

/** v2: a model's text rewritten for a depth and language (add-ons 5 and 20). */
@Entity(
    tableName = "text_variants",
    primaryKeys = ["model_id", "depth", "language"],
    foreignKeys = [
        ForeignKey(
            entity = ModelEntity::class,
            parentColumns = ["id"],
            childColumns = ["model_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class TextVariantEntity(
    @ColumnInfo(name = "model_id") val modelId: String,
    @ColumnInfo(name = "depth") val depth: Depth,
    @ColumnInfo(name = "language") val language: Language,
    @ColumnInfo(name = "overlay_json") val overlayJson: String,
    @ColumnInfo(name = "created_at_utc") val createdAtUtc: Long,
)

/** v2: a missed quiz question in a Leitner box (add-on 14). */
@Entity(
    tableName = "review_items",
    primaryKeys = ["model_id", "question_index"],
    foreignKeys = [
        ForeignKey(
            entity = ModelEntity::class,
            parentColumns = ["id"],
            childColumns = ["model_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["due_at_utc"])],
)
data class ReviewItemEntity(
    @ColumnInfo(name = "model_id") val modelId: String,
    @ColumnInfo(name = "question_index") val questionIndex: Int,
    @ColumnInfo(name = "box") val box: Int,
    @ColumnInfo(name = "due_at_utc") val dueAtUtc: Long,
)

/** v2: badges earned per model (add-on 14). */
@Entity(
    tableName = "achievements",
    primaryKeys = ["model_id", "badge"],
    foreignKeys = [
        ForeignKey(
            entity = ModelEntity::class,
            parentColumns = ["id"],
            childColumns = ["model_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class AchievementEntity(
    @ColumnInfo(name = "model_id") val modelId: String,
    @ColumnInfo(name = "badge") val badge: Badge,
    @ColumnInfo(name = "earned_at_utc") val earnedAtUtc: Long,
)

/** v2: finished reassembly challenges (add-on 8). */
@Entity(
    tableName = "challenge_results",
    foreignKeys = [
        ForeignKey(
            entity = ModelEntity::class,
            parentColumns = ["id"],
            childColumns = ["model_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["model_id", "score"])],
)
data class ChallengeResultEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "model_id") val modelId: String,
    @ColumnInfo(name = "score") val score: Int,
    @ColumnInfo(name = "seconds") val seconds: Long,
    @ColumnInfo(name = "mistakes") val mistakes: Int,
    @ColumnInfo(name = "finished_at_utc") val finishedAtUtc: Long,
)

/** A Library row without the spec body, so the list query stays light. */
data class LibraryRow(
    val id: String,
    val title: String,
    val source: ModelSource,
    @ColumnInfo(name = "last_opened_at_utc") val lastOpenedAtUtc: Long,
    @ColumnInfo(name = "sort_order") val sortOrder: Int,
    @ColumnInfo(name = "parent_id") val parentId: String? = null,
    /** Number of badges earned on this model, 0..3. */
    @ColumnInfo(name = "badges") val badges: Int = 0,
)

/** A curated row's stored JSON, compared with the APK asset on each launch. */
data class CuratedJson(
    val id: String,
    @ColumnInfo(name = "spec_json") val specJson: String,
)

@Dao
interface ModelDao {

    /** User models newest-opened first, then curated in their shipped order. Bounded. */
    @Query(
        """
        SELECT m.id, m.title, m.source, m.last_opened_at_utc, m.sort_order, m.parent_id,
            (SELECT COUNT(*) FROM achievements a WHERE a.model_id = m.id) AS badges
        FROM models m
        WHERE NOT (m.source = 'CURATED' AND m.id = 'language_model')
        ORDER BY CASE m.source WHEN 'CURATED' THEN 1 ELSE 0 END, m.last_opened_at_utc DESC, m.sort_order ASC, m.id ASC
        LIMIT :limit
        """,
    )
    fun observeLibrary(limit: Int): Flow<List<LibraryRow>>

    @Query("SELECT * FROM models WHERE id = :id LIMIT 1")
    suspend fun get(id: String): ModelEntity?

    @Query("SELECT * FROM models WHERE prompt_hash = :hash LIMIT 1")
    suspend fun getByPromptHash(hash: String): ModelEntity?

    @Query("SELECT COUNT(*) FROM models WHERE source = 'CURATED' AND id != 'language_model'")
    suspend fun curatedCount(): Int

    @Query("SELECT id, spec_json FROM models WHERE source = 'CURATED'")
    suspend fun curatedJson(): List<CuratedJson>

    /**
     * Brings a curated row up to the APK's version in place. An UPDATE, never REPLACE, so badges,
     * reviews, rewrites and quiz history that hang off the row survive an app update.
     */
    @Query(
        """
        UPDATE models SET title = :title, prompt = :prompt, prompt_hash = :promptHash, spec_json = :specJson,
            schema_version = :schemaVersion, sort_order = :sortOrder
        WHERE id = :id AND source = 'CURATED'
        """,
    )
    suspend fun refreshCurated(
        id: String,
        title: String,
        prompt: String,
        promptHash: String,
        specJson: String,
        schemaVersion: Int,
        sortOrder: Int,
    ): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(model: ModelEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(model: ModelEntity)

    @Query("UPDATE models SET last_opened_at_utc = :at WHERE id = :id")
    suspend fun touch(id: String, at: Long)

    /** Only user models (generated, remixed, shared) can be deleted; curated rows are protected in SQL too. */
    @Query("DELETE FROM models WHERE id = :id AND source != 'CURATED'")
    suspend fun deleteUserModel(id: String): Int

    @Query("SELECT COUNT(*) FROM models WHERE source != 'CURATED'")
    suspend fun userModelCount(): Int

    @Query(
        """
        DELETE FROM models WHERE source != 'CURATED' AND id NOT IN (
            SELECT id FROM models WHERE source != 'CURATED' ORDER BY last_opened_at_utc DESC LIMIT :keep
        )
        """,
    )
    suspend fun trimUserModels(keep: Int): Int

    /**
     * Saves a user model and trims the oldest beyond [keep]. Note: REPLACE deletes and reinserts the
     * row, which cascades to its children, so callers only use this for new rows or regenerations.
     */
    @Transaction
    suspend fun insertUserModelTrimmed(model: ModelEntity, keep: Int) {
        upsert(model)
        trimUserModels(keep)
    }
}

@Dao
interface QuizDao {
    @Insert
    suspend fun insert(attempt: QuizAttemptEntity): Long

    @Query("SELECT MAX(score) FROM quiz_attempts WHERE model_id = :modelId")
    suspend fun bestScore(modelId: String): Int?
}

@Dao
interface TextDao {
    @Query("SELECT * FROM text_variants WHERE model_id = :modelId AND depth = :depth AND language = :language LIMIT 1")
    suspend fun get(modelId: String, depth: Depth, language: Language): TextVariantEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(variant: TextVariantEntity)

    @Query("SELECT COUNT(*) FROM text_variants WHERE model_id = :modelId")
    suspend fun countFor(modelId: String): Int
}

@Dao
interface LearningDao {
    @Query("SELECT * FROM review_items WHERE model_id = :modelId AND question_index = :question LIMIT 1")
    suspend fun review(modelId: String, question: Int): ReviewItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReview(item: ReviewItemEntity)

    @Query("DELETE FROM review_items WHERE model_id = :modelId AND question_index = :question")
    suspend fun deleteReview(modelId: String, question: Int): Int

    @Query(
        """
        SELECT * FROM review_items WHERE due_at_utc <= :now AND model_id != 'language_model'
        ORDER BY due_at_utc ASC, model_id ASC, question_index ASC LIMIT :limit
        """,
    )
    suspend fun due(now: Long, limit: Int): List<ReviewItemEntity>

    @Query("SELECT COUNT(*) FROM review_items WHERE due_at_utc <= :now AND model_id != 'language_model'")
    suspend fun dueCount(now: Long): Int

    @Query("SELECT badge FROM achievements WHERE model_id = :modelId")
    suspend fun badges(modelId: String): List<Badge>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertBadge(achievement: AchievementEntity): Long

    @Query(
        """
        SELECT COUNT(*) FROM (
            SELECT model_id FROM achievements GROUP BY model_id HAVING COUNT(DISTINCT badge) >= :all
        )
        """,
    )
    suspend fun masteredCount(all: Int): Int

    @Insert
    suspend fun insertChallenge(result: ChallengeResultEntity): Long

    @Query("SELECT MAX(score) FROM challenge_results WHERE model_id = :modelId")
    suspend fun bestChallenge(modelId: String): Int?
}

@Database(
    entities = [
        ModelEntity::class,
        QuizAttemptEntity::class,
        TextVariantEntity::class,
        ReviewItemEntity::class,
        AchievementEntity::class,
        ChallengeResultEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class ExplodedDatabase : RoomDatabase() {
    abstract fun models(): ModelDao
    abstract fun quiz(): QuizDao
    abstract fun texts(): TextDao
    abstract fun learning(): LearningDao

    companion object {
        const val NAME = "exploded.db"
    }
}
