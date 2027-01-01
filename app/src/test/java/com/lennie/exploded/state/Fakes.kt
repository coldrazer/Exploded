package com.lennie.exploded.state

import com.lennie.exploded.data.AiResult
import com.lennie.exploded.data.AiService
import com.lennie.exploded.data.FailKind
import com.lennie.exploded.data.GenerateResult
import com.lennie.exploded.data.Generator
import com.lennie.exploded.data.LearningStore
import com.lennie.exploded.data.LoadResult
import com.lennie.exploded.data.LoadedModel
import com.lennie.exploded.data.ModelStore
import com.lennie.exploded.data.TextStore
import com.lennie.exploded.data.db.LibraryRow
import com.lennie.exploded.data.db.ModelSource
import com.lennie.exploded.domain.AskAnswer
import com.lennie.exploded.domain.Badge
import com.lennie.exploded.domain.Comparison
import com.lennie.exploded.domain.Depth
import com.lennie.exploded.domain.FailureChain
import com.lennie.exploded.domain.Language
import com.lennie.exploded.domain.Leitner
import com.lennie.exploded.domain.ParseResult
import com.lennie.exploded.domain.Part
import com.lennie.exploded.domain.PromptRules
import com.lennie.exploded.domain.SceneSpec
import com.lennie.exploded.domain.SpecParser
import com.lennie.exploded.domain.TextOverlay
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import java.io.File

/** Curated specs from the app's assets, parsed and validated like the app does. */
object TestSpecs {
    fun load(id: String): SceneSpec {
        val here = File(System.getProperty("user.dir") ?: ".")
        val file = listOf(
            File(here, "src/main/assets/curated/$id.json"),
            File(here, "app/src/main/assets/curated/$id.json"),
        ).first {
            it.exists()
        }
        return (SpecParser.parse(file.readText()) as ParseResult.Ok).spec
    }
}

class FakeModels : ModelStore {
    val rows = MutableStateFlow<List<LibraryRow>>(emptyList())
    val stored = LinkedHashMap<String, LoadedModel>()
    private val keys = HashMap<String, String>()
    val deleted = mutableListOf<String>()
    val quizScores = mutableListOf<Pair<String, Int>>()

    /** Set to make every load and save throw, like SQLite on a full disk. */
    var broken = false
    private fun checkStorage() = check(!broken) { "disk full" }

    fun add(
        id: String,
        source: ModelSource,
        spec: SceneSpec = TestSpecs.load(
            id,
        ),
        key: String = PromptRules.normalize(spec.prompt),
        parentId: String? = null,
        version: Int = 1,
    ): LoadedModel {
        checkStorage()
        val model = LoadedModel(id, source, spec, parentId, version)
        stored[id] = model
        keys[key] = id
        val row = LibraryRow(id, spec.title, source, 0L, rows.value.size, parentId)
        rows.value = rows.value.filterNot { it.id == id } + row
        return model
    }

    override fun library(): Flow<List<LibraryRow>> = rows
    val loadDelay = mutableMapOf<String, Long>()

    override suspend fun load(id: String): LoadResult {
        delay(loadDelay[id] ?: 0)
        checkStorage()
        return stored[id]?.let { LoadResult.Ok(it) } ?: LoadResult.Missing
    }
    override suspend fun findByPrompt(prompt: String): LoadedModel? =
        keys[PromptRules.normalize(prompt)]?.let { stored[it] }
    override suspend fun saveGenerated(spec: SceneSpec, prompt: String): LoadedModel =
        add("gen_${stored.size}", ModelSource.GENERATED, spec.copy(prompt = prompt), PromptRules.normalize(prompt))
    override suspend fun saveRemix(spec: SceneSpec, parent: LoadedModel, instruction: String): LoadedModel = add(
        "gen_${stored.size}",
        ModelSource.GENERATED,
        spec,
        "remix|${parent.id}|${PromptRules.normalize(instruction)}",
        parent.id,
        parent.version + 1,
    )
    override suspend fun saveShared(spec: SceneSpec, code: String): LoadedModel =
        add("shr_${stored.size}", ModelSource.SHARED, spec, "share|$code")
    override suspend fun findShared(code: String): LoadedModel? = keys["share|$code"]?.let { stored[it] }
    override suspend fun touch(id: String) = Unit
    override suspend fun deleteUserModel(id: String): Boolean {
        if (stored[id]?.source == ModelSource.CURATED || stored[id] == null) return false
        deleted += id
        stored.remove(id)
        rows.value = rows.value.filterNot { it.id == id }
        return true
    }
    override suspend fun recordQuiz(modelId: String, score: Int) {
        quizScores += modelId to score
    }
    override suspend fun bestScore(modelId: String): Int? =
        quizScores.filter { it.first == modelId }.maxOfOrNull { it.second }
}

class FakeGenerator(var next: GenerateResult, override val configured: Boolean = true) : Generator {
    val calls = mutableListOf<Pair<String, String>>()
    var streamParts: List<Part> = emptyList()
    var streamDelayMs = 0L

    override suspend fun generate(prompt: String, idempotencyKey: String): GenerateResult {
        calls += prompt to idempotencyKey
        return next
    }

    override suspend fun generateStreaming(
        prompt: String,
        idempotencyKey: String,
        onPart: (Part) -> Unit,
    ): GenerateResult {
        calls += prompt to idempotencyKey
        streamParts.forEach { part ->
            if (streamDelayMs > 0) delay(streamDelayMs)
            onPart(part)
        }
        if (streamDelayMs > 0) delay(streamDelayMs)
        return next
    }
}

/** Every add-on call answers from a field the test sets; calls are logged by name. */
class FakeAi(override val configured: Boolean = true) : AiService {
    val calls = mutableListOf<String>()
    var delayMs = 0L
    var ask: AiResult<AskAnswer> = AiResult.Failed(FailKind.OFFLINE, "offline")
    var whatIf: AiResult<FailureChain> = AiResult.Failed(FailKind.OFFLINE, "offline")
    var rewrite: (
        SceneSpec,
        Depth,
        Language,
    ) -> AiResult<TextOverlay> = { _, _, _ -> AiResult.Failed(FailKind.OFFLINE, "offline") }
    var compare: AiResult<Comparison> = AiResult.Failed(FailKind.OFFLINE, "offline")
    var remix: GenerateResult = GenerateResult.Offline
    var share: AiResult<String> = AiResult.Failed(FailKind.OFFLINE, "offline")
    var openShare: AiResult<SceneSpec> = AiResult.Failed(FailKind.NOT_FOUND, "missing")

    private suspend fun <T> log(name: String, value: T): T {
        calls += name
        if (delayMs > 0) delay(delayMs)
        return value
    }

    override suspend fun ask(spec: SceneSpec, partId: String, question: String): AiResult<AskAnswer> = log("ask", ask)
    override suspend fun whatIf(spec: SceneSpec, partId: String, scenario: String?): AiResult<FailureChain> =
        log("whatIf", whatIf)
    override suspend fun rewrite(spec: SceneSpec, depth: Depth, language: Language): AiResult<TextOverlay> =
        log("rewrite", rewrite.invoke(spec, depth, language))
    override suspend fun compare(a: SceneSpec, b: SceneSpec): AiResult<Comparison> = log("compare", compare)
    override suspend fun remix(spec: SceneSpec, instruction: String): GenerateResult = log("remix", remix)
    override suspend fun share(spec: SceneSpec): AiResult<String> = log("share", share)
    override suspend fun openShare(code: String): AiResult<SceneSpec> = log("openShare", openShare)
}

class FakeTexts : TextStore {
    val saved = HashMap<Triple<String, Depth, Language>, TextOverlay>()
    override suspend fun overlay(modelId: String, depth: Depth, language: Language): TextOverlay? =
        saved[Triple(modelId, depth, language)]
    override suspend fun saveOverlay(modelId: String, overlay: TextOverlay) {
        saved[Triple(modelId, overlay.depth, overlay.language)] = overlay
    }
}

class FakeLearning : LearningStore {
    val reviews = LinkedHashMap<Pair<String, Int>, Leitner.Item>()
    val badges = LinkedHashMap<String, MutableSet<Badge>>()
    val challenges = mutableListOf<Triple<String, Int, Int>>()

    override suspend fun reviewItem(modelId: String, question: Int): Leitner.Item? = reviews[modelId to question]
    override suspend fun putReview(modelId: String, question: Int, item: Leitner.Item?) {
        if (item == null) reviews.remove(modelId to question) else reviews[modelId to question] = item
    }
    override suspend fun dueReviews(nowMs: Long, limit: Int): List<Leitner.Item> =
        Leitner.due(reviews.values.toList(), nowMs).take(limit)
    override suspend fun dueCount(nowMs: Long): Int = Leitner.due(reviews.values.toList(), nowMs).size
    override suspend fun badges(modelId: String): Set<Badge> = badges[modelId].orEmpty().toSet()
    override suspend fun award(modelId: String, badge: Badge): Boolean =
        badges.getOrPut(modelId) { mutableSetOf() }.add(badge)
    override suspend fun masteredCount(): Int = badges.values.count { Badge.mastered(it) }
    override suspend fun recordChallenge(modelId: String, score: Int, seconds: Long, mistakes: Int) {
        challenges += Triple(modelId, score, mistakes)
    }
    override suspend fun bestChallenge(modelId: String): Int? =
        challenges.filter { it.first == modelId }.maxOfOrNull { it.second }
}

/** Speaks for [msPerLine] of virtual time; [available] false behaves like a device without a voice. */
class FakeNarrator(var available: Boolean = true, private val msPerLine: Long = 1_000L) : Narrator {
    val spoken = mutableListOf<Pair<String, Language>>()
    var stops = 0
    override suspend fun speak(text: String, language: Language): Boolean {
        if (!available) return false
        spoken += text to language
        delay(msPerLine)
        return true
    }
    override fun stop() {
        stops++
    }
}

class FakePrefs : Preferences {
    override var awards: Set<String> = emptySet()
    override var solved = emptySet<String>()
    override var onboardingSeen = false
    override var muted = false
    override var environment = EnvironmentMode.SUBJECT
    override var reducedMotion = false
    override var depth = Depth.STUDENT
    override var language = Language.EN
    override var colorblind = false
    override var textScale = 1f
    override var captions = true
    override var labels = false
}

data class Harness(
    val store: ExplodedStore,
    val models: FakeModels,
    val gen: FakeGenerator,
    val ai: FakeAi,
    val texts: FakeTexts,
    val learning: FakeLearning,
    val narrator: FakeNarrator,
    val prefs: FakePrefs,
    val clock: () -> Long,
)

/** A started store over fakes, with the jet engine and flashlight curated. Time is the test scheduler's. */
@OptIn(ExperimentalCoroutinesApi::class)
fun TestScope.harness(
    result: GenerateResult = GenerateResult.Offline,
    configured: Boolean = true,
    prefs: FakePrefs = FakePrefs(),
    extra: List<String> = emptyList(),
): Harness {
    val models = FakeModels()
    (listOf("jet_engine", "flashlight") + extra).forEach { models.add(it, ModelSource.CURATED) }
    val gen = FakeGenerator(result, configured)
    val ai = FakeAi(configured)
    val texts = FakeTexts()
    val learning = FakeLearning()
    val narrator = FakeNarrator()
    var key = 0
    val clock = { 1_000L + testScheduler.currentTime }
    val store = ExplodedStore(
        scope = backgroundScope,
        models = models,
        generator = gen,
        ai = ai,
        textStore = texts,
        learning = learning,
        narrator = narrator,
        prefs = prefs,
        clock = clock,
        missionClock = clock,
        undoWindowMs = 5_000L,
        newKey = { "key-${++key}" },
    )
    store.start()
    runCurrent()
    return Harness(store, models, gen, ai, texts, learning, narrator, prefs, clock)
}
