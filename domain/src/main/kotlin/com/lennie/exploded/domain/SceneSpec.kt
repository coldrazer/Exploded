package com.lennie.exploded.domain

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * The contract between Claude, the proxy and the renderer.
 *
 * Lengths are meters in model space (+Y up, +Z toward the viewer). Rotations are degrees applied
 * about X, then Y, then Z. Cylinders, cones, capsules and gears are built along +Y.
 * Mirrors schema/scenespec.v1.json; both sides are tested against schema/fixtures.
 */
@Serializable
data class SceneSpec(
    val schemaVersion: Int,
    val id: String,
    val title: String,
    val prompt: String,
    val summary: String,
    val parts: List<Part>,
    val steps: List<AssemblyStep>,
    val quiz: List<QuizItem>,
    /** v1.1: largest dimension of the real object, meters. */
    val realSizeMeters: Float? = null,
    /** v1.1: how the mechanism moves when running. */
    val motion: Motion? = null,
    /** v1.1: optional narrated tour; [TourBuilder] makes one from the steps when absent. */
    val tour: List<TourStopSpec>? = null,
)

@Serializable
data class Motion(
    val label: String,
    val drivers: List<MotionDriver>,
)

@Serializable
enum class DriverKind {
    @SerialName("spin")
    SPIN,

    @SerialName("orbit")
    ORBIT,

    @SerialName("swing")
    SWING,

    @SerialName("slide")
    SLIDE,
}

@Serializable
data class MotionDriver(
    val partId: String,
    val kind: DriverKind,
    val axis: List<Float>,
    val ratio: Float,
    val pivot: List<Float>? = null,
    val amplitude: Float? = null,
    val amplitudeDeg: Float? = null,
    val phaseDeg: Float = 0f,
)

@Serializable
data class TourStopSpec(
    val text: String,
    val stepIndex: Int? = null,
    val partIds: List<String> = emptyList(),
    val explode: Float? = null,
)

@Serializable
data class Part(
    val id: String,
    val name: String,
    val primitive: Primitive,
    val params: PrimitiveParams,
    val position: List<Float>,
    val rotationDeg: List<Float> = listOf(0f, 0f, 0f),
    val colorToken: ColorToken,
    val parentId: String? = null,
    val explodeAxis: List<Float>,
    val explodeDistance: Float,
    val function: String,
    val failureEffect: String,
)

@Serializable
enum class Primitive {
    @SerialName("box")
    BOX,

    @SerialName("cylinder")
    CYLINDER,

    @SerialName("cone")
    CONE,

    @SerialName("sphere")
    SPHERE,

    @SerialName("torus")
    TORUS,

    @SerialName("capsule")
    CAPSULE,

    @SerialName("gear")
    GEAR,
}

@Serializable
enum class ColorToken {
    @SerialName("metal")
    METAL,

    @SerialName("darkMetal")
    DARK_METAL,

    @SerialName("brass")
    BRASS,

    @SerialName("copper")
    COPPER,

    @SerialName("rubber")
    RUBBER,

    @SerialName("plastic")
    PLASTIC,

    @SerialName("glass")
    GLASS,

    @SerialName("ceramic")
    CERAMIC,

    @SerialName("accent")
    ACCENT,
}

/**
 * Flat parameter bag: easier for a language model to fill than a polymorphic union.
 * [SpecValidator] enforces which fields each [Primitive] requires.
 */
@Serializable
data class PrimitiveParams(
    val size: List<Float>? = null,
    val cornerRadius: Float? = null,
    val radius: Float? = null,
    val height: Float? = null,
    val outerRadius: Float? = null,
    val innerRadius: Float? = null,
    val thickness: Float? = null,
    val teeth: Int? = null,
    val toothDepth: Float? = null,
)

@Serializable
data class AssemblyStep(
    val partIds: List<String>,
    val caption: String,
)

@Serializable
data class QuizItem(
    val question: String,
    val options: List<String>,
    val answerIndex: Int,
    val explanation: String,
)

object SpecLimits {
    const val SCHEMA_VERSION = 1
    const val MIN_PARTS = 4
    const val MAX_PARTS = 40
    const val MIN_STEPS = 2
    const val MAX_STEPS = 12
    const val QUIZ_ITEMS = 3
    const val QUIZ_OPTIONS = 4

    /** Every position component must lie within +-[MAX_COORD] meters. */
    const val MAX_COORD = 1f

    /** No single dimension of a part may exceed this, meters. */
    const val MAX_DIMENSION = 2f
    const val MIN_DIMENSION = 0.001f
    const val MAX_EXPLODE_DISTANCE = 1f
    const val MIN_GEAR_TEETH = 6
    const val MAX_GEAR_TEETH = 40

    const val TITLE_MAX = 60
    const val PROMPT_MIN = 3
    const val PROMPT_MAX = 200
    const val SUMMARY_MAX = 400
    const val NAME_MAX = 40
    const val TEXT_MAX = 280
    const val CAPTION_MAX = 160
    const val QUESTION_MAX = 200
    const val OPTION_MAX = 100

    /** Upper bound on raw spec JSON accepted from the network, bytes. */
    const val MAX_SPEC_BYTES = 64 * 1024

    val ID_PATTERN = Regex("^[a-z][a-z0-9_]{0,39}$")

    const val MIN_REAL_SIZE = 0.005f
    const val MAX_REAL_SIZE = 500f
    const val MOTION_LABEL_MAX = 40
    const val MAX_DRIVERS = 60
    const val MAX_DRIVERS_PER_PART = 2
    const val MAX_RATIO = 20f
    const val MIN_RATIO = 0.01f
    const val MAX_SLIDE = 0.5f
    const val MAX_SWING_DEG = 180f
    const val TOUR_MIN = 3
    const val TOUR_MAX = 12
    const val TOUR_TEXT_MAX = 240
    const val TOUR_PARTS_MAX = 8
}
