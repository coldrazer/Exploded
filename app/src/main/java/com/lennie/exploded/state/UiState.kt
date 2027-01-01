package com.lennie.exploded.state

import com.lennie.exploded.data.LoadedModel
import com.lennie.exploded.data.db.LibraryRow
import com.lennie.exploded.domain.AskAnswer
import com.lennie.exploded.domain.Badge
import com.lennie.exploded.domain.Bench
import com.lennie.exploded.domain.Cascade
import com.lennie.exploded.domain.ChallengeEngine
import com.lennie.exploded.domain.ColorToken
import com.lennie.exploded.domain.Comparison
import com.lennie.exploded.domain.Depth
import com.lennie.exploded.domain.Detail
import com.lennie.exploded.domain.Diagnosis
import com.lennie.exploded.domain.FailureChain
import com.lennie.exploded.domain.Fields
import com.lennie.exploded.domain.Gauge
import com.lennie.exploded.domain.GeometryLint
import com.lennie.exploded.domain.Language
import com.lennie.exploded.domain.Leitner
import com.lennie.exploded.domain.Mission
import com.lennie.exploded.domain.Part
import com.lennie.exploded.domain.QuizItem
import com.lennie.exploded.domain.SceneSpec
import com.lennie.exploded.domain.TimeDial
import com.lennie.exploded.domain.TourStop
import com.lennie.exploded.domain.UserAsset
import com.lennie.exploded.domain.ViewMode

/** Side panel tabs. */
enum class SidePanel(val label: String) {
    LAB("Explore"),
    PARTS("Parts"),
    EXPERIMENT("Lab"),
    LIBRARY("Library"),
    BUILD("Build"),
    MODEL("Tools"),
    LEARN("Learn"),
    SETTINGS("Settings"),
}

sealed interface Generation {
    data object Idle : Generation

    /** [streamed] grows as parts arrive over the stream (add-on 6). */
    data class Running(
        val prompt: String,
        val key: String,
        val startedAtMs: Long,
        val streamed: List<Part> = emptyList(),
    ) : Generation

    data class Failed(val prompt: String, val key: String, val message: String, val retryable: Boolean) : Generation
}

data class QuizState(
    val modelId: String,
    val answers: List<Int?>,
    val submitted: Boolean,
    val score: Int?,
    val best: Int?,
)

data class Toast(val id: Long, val message: String, val undoModelId: String? = null)

enum class SoundKind { STEP, ASSEMBLED, SELECT, PLACE, WRONG, SUCCESS, BADGE }

/** A sound to play; [material] lets selection and placement sound like what was touched (add-on 19). */
data class SoundEvent(val kind: SoundKind, val material: ColorToken? = null)

/** Tabletop mode (add-on 10). */
enum class Tabletop { OFF, SEARCHING, ON_TABLE, VIRTUAL_TABLE }

/** How the model is drawn, beyond explode and steps. Reset per model except [labels]. */
data class ViewOptions(
    val motionOn: Boolean = false,
    val motionSpeed: Float = 1f,
    /** Cutaway plane position 0..1, or null when off (add-on 9). */
    val cutaway: Float? = null,
    val labels: Boolean = false,
    val lifeSize: Boolean = false,
    /** Hand pulls per part, meters along its explode axis (add-on 7). */
    val pulls: Map<String, Float> = emptyMap(),
    val tabletop: Tabletop = Tabletop.OFF,
    /** When on, dragging a part pulls it out (add-on 7); when off, dragging turns the model. */
    val pullMode: Boolean = false,
)

/** Accessibility settings (add-on 20). */
data class A11y(
    val colorblind: Boolean = false,
    val textScale: Float = 1f,
    val captions: Boolean = true,
)

/** Ask the part (add-on 2). */
data class AskState(
    val partId: String? = null,
    val question: String = "",
    val loading: Boolean = false,
    val answer: AskAnswer? = null,
    /** True when [answer] came from the model text because the network wasn't available. */
    val offline: Boolean = false,
    val error: String? = null,
)

/** What-if failure chain (add-on 3). [revealed] links play one at a time. */
data class WhatIfState(
    val partId: String,
    val loading: Boolean = false,
    val chain: FailureChain? = null,
    val revealed: Int = 0,
    val error: String? = null,
)

/** Depth and language of the shown text (add-ons 5, 20). */
data class TextState(
    val depth: Depth = Depth.STUDENT,
    val language: Language = Language.EN,
    val loading: Boolean = false,
    val error: String? = null,
)

/** Reassembly challenge (add-on 8). */
data class ChallengeUi(
    val state: ChallengeEngine.State,
    val last: ChallengeEngine.Outcome? = null,
    val score: Int? = null,
    val stars: Int? = null,
    val best: Int? = null,
)

/** Narrated tour (add-on 13). [speaking] is false when captions carry it alone. */
data class TourUi(val stops: List<TourStop>, val index: Int, val playing: Boolean, val speaking: Boolean = false) {
    val stop: TourStop? get() = stops.getOrNull(index)
}

data class ReviewCard(val item: Leitner.Item, val modelTitle: String, val quiz: QuizItem)

data class ReviewSession(
    val cards: List<ReviewCard>,
    val index: Int = 0,
    val chosen: Int? = null,
    val correct: Int = 0,
) {
    val card: ReviewCard? get() = cards.getOrNull(index)
    val finished: Boolean get() = index >= cards.size
}

/** Mastery and review (add-on 14). */
data class LearnState(
    val dueCount: Int = 0,
    val mastered: Int = 0,
    val badges: Set<Badge> = emptySet(),
    val bestChallenge: Int? = null,
    val review: ReviewSession? = null,
)

/** Share codes (add-on 15). */
data class ShareState(
    val code: String? = null,
    val creating: Boolean = false,
    val input: String = "",
    val opening: Boolean = false,
    val error: String? = null,
)

/** Remix (add-on 4). */
data class RemixState(val instruction: String = "", val running: Boolean = false, val error: String? = null)

/** Compare mode (add-on 16). */
data class CompareState(
    val other: LoadedModel? = null,
    val loadingId: String? = null,
    val comparison: Comparison? = null,
    val loading: Boolean = false,
    val error: String? = null,
)

data class UiState(
    val bench: Bench = Bench(),
    val studio: Boolean = false,
    val importRequest: Long = 0,
    val asset: UserAsset? = null,
    val assetPart: String? = null,
    val assetSpread: Float = .45f,
    val audition: Int = 0,
    val mission: Mission? = null,
    val awards: Set<String> = emptySet(),
    val gauge: Gauge? = null,
    val timeline: TimeDial? = null,
    val instruction: Lesson = Lesson(),
    val handled: String? = null,
    val layer: String? = null,
    val cascade: Cascade? = null,
    val physical: Boolean = false,
    val layoutRevision: Long = 0,
    val trail: List<Detail> = emptyList(),
    val library: List<LibraryRow> = emptyList(),
    val libraryLoaded: Boolean = false,
    val libraryError: String? = null,
    val pendingDeletes: Set<String> = emptySet(),
    val model: LoadedModel? = null,
    /** [model]'s spec with the current depth/language text applied. Same geometry, so the scene uses [model]. */
    val shownSpec: SceneSpec? = null,
    /** Geometry check of the open model (add-on 17). */
    val quality: GeometryLint.Report? = null,
    val loadingModelId: String? = null,
    val modelError: String? = null,
    val mode: ViewMode = ViewMode.Free(DEFAULT_EXPLODE),
    val explode: Float = DEFAULT_EXPLODE,
    /** True when the last pose change should animate (steps, model open); false for slider drags. */
    val animate: Boolean = true,
    val selectedPartId: String? = null,
    /** Parts to glow: tour focus and parts an answer mentions. */
    val highlight: Set<String> = emptySet(),
    val generation: Generation = Generation.Idle,
    /** Preview of a model still streaming in, drawn instead of [model] while it builds. */
    val streamPreview: SceneSpec? = null,
    val generationConfigured: Boolean = false,
    val panel: SidePanel = SidePanel.LAB,
    val diagnosis: Diagnosis? = null,
    val solved: Set<String> = emptySet(),
    val prompt: String = "",
    val promptError: String? = null,
    val quiz: QuizState? = null,
    val showOnboarding: Boolean = false,
    val muted: Boolean = false,
    val environment: EnvironmentMode = EnvironmentMode.SUBJECT,
    val roomWalk: RoomWalk? = null,
    val reducedMotion: Boolean = false,
    val toast: Toast? = null,
    val view: ViewOptions = ViewOptions(),
    val a11y: A11y = A11y(),
    val ask: AskState = AskState(),
    val whatIf: WhatIfState? = null,
    val texts: TextState = TextState(),
    val challenge: ChallengeUi? = null,
    val tour: TourUi? = null,
    val learn: LearnState = LearnState(),
    val share: ShareState = ShareState(),
    val remix: RemixState = RemixState(),
    val compare: CompareState = CompareState(),
) {
    val detail get() = trail.lastOrNull()
    val training get() = mission?.takeIf { panel == SidePanel.LEARN && detail == null && directHands }
    val ruler get() = gauge?.takeIf {
        directHands && it.scene == (detail?.scene?.id ?: model?.id) &&
            (detail != null && detail?.close != true || panel == SidePanel.MODEL && detail == null)
    }
    val dial get() = timeline?.takeIf {
        directHands && (detail != null || panel == SidePanel.MODEL) && it.scene == (detail?.scene?.id ?: model?.id)
    }
    val songRequested get() = dial == null && !studio && model?.id == "song" && freeExplore &&
        streamPreview == null && (simulation?.audible ?: detail?.running ?: view.motionOn)
    val field get() = layer?.takeIf {
        directHands && detail == null && it in Fields.options(model?.id.orEmpty())
    }?.let { Fields.field(it, bench) }
    val simulation get() = cascade?.takeIf {
        canDrill && panel == SidePanel.MODEL && detail == null && it.subject == model?.id
    }
    val directHands get() = if (studio) {
        asset != null
    } else {
        simulation == null && canDrill && (detail != null || experiment == null && !view.pullMode)
    }
    val canDrill get() = model?.id in Bench.subjects && freeExplore && diagnosis == null &&
        streamPreview == null && compare.other == null && view.tabletop == Tabletop.OFF
    val visibleLibrary: List<LibraryRow> get() = library.filterNot { it.id in pendingDeletes }
    val stepIndex: Int? get() = (mode as? ViewMode.Step)?.index

    /** Parts shown as failed in the what-if chain, in order. */
    val failedParts: List<String>
        get() = whatIf?.chain?.links?.take(whatIf.revealed)?.map { it.partId }.orEmpty()

    /** The technical lab shares the current model and only runs in free exploration. */
    val experiment get() = bench.takeIf {
        panel == SidePanel.EXPERIMENT && freeExplore && streamPreview == null && diagnosis == null &&
            model?.id in Bench.subjects && compare.other == null
    }

    /** Hand pulls, motion and cutaway only apply in free exploration. */
    val freeExplore: Boolean get() = challenge == null && tour == null && mode is ViewMode.Free
}

const val DEFAULT_EXPLODE = 0.84f
const val DEFAULT_MODEL_ID = "jet_engine"

/** Persisted switches the store reads and writes; implemented by [com.lennie.exploded.data.Settings]. */
interface Preferences {
    var awards: Set<String>
    var solved: Set<String>
    var onboardingSeen: Boolean
    var muted: Boolean
    var environment: EnvironmentMode
    var reducedMotion: Boolean
    var depth: Depth
    var language: Language
    var colorblind: Boolean
    var textScale: Float
    var captions: Boolean
    var labels: Boolean
}
