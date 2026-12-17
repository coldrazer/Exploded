package com.lennie.exploded.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lennie.exploded.data.db.ExplodedDatabase
import com.lennie.exploded.data.db.ModelEntity
import com.lennie.exploded.data.db.ModelSource
import com.lennie.exploded.data.db.QuizAttemptEntity
import com.lennie.exploded.domain.Badge
import com.lennie.exploded.domain.Depth
import com.lennie.exploded.domain.Language
import com.lennie.exploded.domain.Leitner
import com.lennie.exploded.domain.TextOverlay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Runs on the PICO emulator (./gradlew connectedDebugAndroidTest). Real SQLite, no mocked DAOs. */
@RunWith(AndroidJUnit4::class)
class ModelDaoTest {

    private lateinit var db: ExplodedDatabase
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, ExplodedDatabase::class.java).build()
    }

    @After
    fun tearDown() = db.close()

    private fun row(id: String, source: ModelSource, opened: Long, order: Int = 0) = ModelEntity(
        id = id,
        title = id,
        prompt = "prompt $id",
        promptHash = "hash_$id",
        specJson = "{}",
        source = source,
        schemaVersion = 1,
        sortOrder = order,
        createdAtUtc = 0L,
        lastOpenedAtUtc = opened,
    )

    @Test
    fun seedingTheRealAssetsIsIdempotentAndLoadsFeaturedSubjects() = runTest {
        val seeder = CuratedSeeder(context.assets, db)
        db.models().insertIgnore(row("language_model", ModelSource.CURATED, 0))
        assertEquals(24, seeder.seed())
        assertTrue(db.models().observeLibrary(100).first().none { it.id == "language_model" })
        assertTrue(db.models().get("language_model") != null)
        assertEquals(24, seeder.seed())
        val store = RoomModelStore(db)
        listOf("jet_engine", "golden_gate", "computer", "song", "paper").forEach {
            assertTrue(store.load(it) is LoadResult.Ok)
        }
    }

    @Test
    fun anAppUpdateRefreshesStaleCuratedRowsAndKeepsTheirBadges() = runTest {
        val seeder = CuratedSeeder(context.assets, db)
        seeder.seed()
        val learning = RoomLearningStore(db)
        learning.award("jet_engine", Badge.TOUR_DONE)
        db.models().refreshCurated("jet_engine", "Old", "old", "old_hash", "{}", 1, 0)
        assertEquals(24, seeder.seed())
        val store = RoomModelStore(db)
        val jet = (store.load("jet_engine") as LoadResult.Ok).model
        assertTrue(jet.spec.motion != null)
        assertEquals(setOf(Badge.TOUR_DONE), learning.badges("jet_engine"))
    }

    @Test
    fun libraryListsUserModelsFirstNewestFirstThenCuratedInOrder() = runTest {
        val dao = db.models()
        dao.insertIgnore(row("curated_b", ModelSource.CURATED, 0, order = 1))
        dao.insertIgnore(row("curated_a", ModelSource.CURATED, 0, order = 0))
        dao.upsert(row("gen_old", ModelSource.GENERATED, 100))
        dao.upsert(row("shr_new", ModelSource.SHARED, 200))
        val ids = dao.observeLibrary(50).first().map { it.id }
        assertEquals(listOf("shr_new", "gen_old", "curated_a", "curated_b"), ids)
        assertEquals(2, dao.observeLibrary(2).first().size)
    }

    @Test
    fun libraryRowsCountBadges() = runTest {
        db.models().upsert(row("gen", ModelSource.GENERATED, 1))
        val learning = RoomLearningStore(db)
        assertTrue(learning.award("gen", Badge.QUIZ_PERFECT))
        assertFalse(learning.award("gen", Badge.QUIZ_PERFECT))
        assertEquals(1, db.models().observeLibrary(10).first().single().badges)
    }

    @Test
    fun curatedRowsCannotBeDeletedAndQuizAttemptsCascade() = runTest {
        val dao = db.models()
        dao.insertIgnore(row("curated", ModelSource.CURATED, 0))
        dao.upsert(row("gen", ModelSource.GENERATED, 1))
        db.quiz().insert(QuizAttemptEntity(modelId = "gen", score = 2, takenAtUtc = 1))
        assertEquals(0, dao.deleteUserModel("curated"))
        assertEquals(1, dao.deleteUserModel("gen"))
        assertNull(db.quiz().bestScore("gen"))
        assertEquals(1, dao.curatedCount())
    }

    @Test
    fun userModelsAreTrimmedToTheNewestForty() = runTest {
        val dao = db.models()
        repeat(
            45,
        ) { i ->
            dao.insertUserModelTrimmed(
                row("gen_$i", ModelSource.GENERATED, i.toLong()),
                keep = RoomModelStore.MAX_USER_MODELS,
            )
        }
        assertEquals(RoomModelStore.MAX_USER_MODELS, dao.userModelCount())
        assertNull(dao.get("gen_0"))
    }

    @Test
    fun remixesAndSharesGetTheirOwnRowsAndLineage() = runTest {
        CuratedSeeder(context.assets, db).seed()
        val store = RoomModelStore(db)
        val parent = (store.load("flashlight") as LoadResult.Ok).model
        val remix = store.saveRemix(parent.spec.copy(title = "Big flashlight"), parent, "make it bigger")
        assertEquals("flashlight", remix.parentId)
        assertEquals(2, remix.version)
        assertEquals(remix.id, store.saveRemix(parent.spec, parent, "  Make it BIGGER ").id)
        val shared = store.saveShared(parent.spec, "7KQM4P")
        assertEquals(ModelSource.SHARED, shared.source)
        assertEquals(shared.id, store.findShared("7kqm4p")?.id)
        assertTrue(store.deleteUserModel(shared.id))
        assertFalse(store.deleteUserModel("flashlight"))
    }

    @Test
    fun textsReviewsAndChallengesRoundTripAndCascade() = runTest {
        db.models().upsert(row("gen", ModelSource.GENERATED, 1))
        val texts = RoomTextStore(db)
        val overlay = TextOverlay(Depth.KID, Language.ES, "T", "S", emptyList(), emptyList(), emptyList())
        texts.saveOverlay("gen", overlay)
        assertEquals(overlay, texts.overlay("gen", Depth.KID, Language.ES))
        assertNull(texts.overlay("gen", Depth.KID, Language.FR))
        val learning = RoomLearningStore(db, clock = { 5_000L })
        learning.putReview("gen", 1, Leitner.Item("gen", 1, 1, 1_000L))
        assertEquals(1, learning.dueCount(2_000L))
        assertEquals(0, learning.dueCount(500L))
        learning.recordChallenge("gen", 900, 12, 1)
        learning.recordChallenge("gen", 700, 30, 3)
        assertEquals(900, learning.bestChallenge("gen"))
        learning.putReview("gen", 1, null)
        assertEquals(0, learning.dueCount(2_000L))
        listOf(Badge.QUIZ_PERFECT, Badge.CHALLENGE_DONE, Badge.TOUR_DONE).forEach { learning.award("gen", it) }
        assertEquals(1, learning.masteredCount())
        db.models().deleteUserModel("gen")
        assertNull(texts.overlay("gen", Depth.KID, Language.ES))
        assertNull(learning.bestChallenge("gen"))
        assertEquals(0, learning.masteredCount())
    }

    @Test
    fun promptHashIgnoresCaseAndWhitespace() {
        val a = RoomModelStore.promptHash("How does a jet engine work?")
        val b = RoomModelStore.promptHash("  how does a JET engine work? ")
        assertEquals(a, b)
    }
}
