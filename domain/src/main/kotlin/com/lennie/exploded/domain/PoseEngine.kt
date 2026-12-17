package com.lennie.exploded.domain

import kotlin.math.sqrt

/** How the model is being viewed. */
sealed interface ViewMode {
    /** Free exploration: every part offset by [explode] (0 = assembled, 1 = fully exploded). */
    data class Free(val explode: Float) : ViewMode

    /**
     * Guided assembly at step [index] (0-based). Earlier steps are assembled, the current step is
     * emphasized, later steps wait fully exploded as ghosts.
     */
    data class Step(val index: Int) : ViewMode

    /**
     * Reassembly challenge: [placed] parts sit assembled, the rest wait scattered beyond the full
     * explode; [hints] are emphasized after repeated mistakes.
     */
    data class Challenge(val placed: Set<String>, val hints: Set<String> = emptySet()) : ViewMode
}

enum class Emphasis { NORMAL, CURRENT, GHOST }

/** Where a part should be drawn, in model space before fitting. */
@kotlinx.serialization.Serializable
data class PartPose(
    val partId: String,
    val position: Vec3,
    val rotation: Quat4,
    val explodeFraction: Float,
    val emphasis: Emphasis,
)

/** Uniform transform that centers a model and scales it to fit a target half-extent. */
data class Fit(val center: Vec3, val scale: Float)

object PoseEngine {

    const val GHOST_OPACITY = 0.25f

    /** Unplaced challenge parts sit this far out (a fraction of their explode distance). */
    const val SCATTER_FRACTION = 1.25f

    /** Furthest any part can travel (scatter or a hand pull), as a fraction of its explode distance. */
    const val MAX_TRAVEL_FRACTION = 1.5f
    private const val MIN_SCALE = 0.05f
    private const val MAX_SCALE = 20f

    /** Step index per part id; parts not named by any step are base parts (-1, always assembled). */
    fun stepIndexOf(spec: SceneSpec): Map<String, Int> {
        val out = HashMap<String, Int>(spec.parts.size)
        spec.parts.forEach { out[it.id] = -1 }
        spec.steps.forEachIndexed { i, step -> step.partIds.forEach { id -> if (id in out) out[id] = i } }
        return out
    }

    fun clampStep(spec: SceneSpec, index: Int): Int = index.coerceIn(0, (spec.steps.size - 1).coerceAtLeast(0))

    fun poses(spec: SceneSpec, mode: ViewMode, pulls: Map<String, Float> = emptyMap()): List<PartPose> {
        val steps = stepIndexOf(spec)
        val fraction: (Part) -> Float
        val emphasis: (Part) -> Emphasis
        when (mode) {
            is ViewMode.Free -> {
                val f = sanitizeFraction(mode.explode)
                fraction = { f }
                emphasis = { Emphasis.NORMAL }
            }
            is ViewMode.Step -> {
                val k = clampStep(spec, mode.index)
                fraction = { p -> if ((steps[p.id] ?: -1) > k) 1f else 0f }
                emphasis = { p ->
                    val s = steps[p.id] ?: -1
                    when {
                        s == k -> Emphasis.CURRENT
                        s > k -> Emphasis.GHOST
                        else -> Emphasis.NORMAL
                    }
                }
            }
            is ViewMode.Challenge -> {
                fraction = { p -> if (p.id in mode.placed) 0f else SCATTER_FRACTION }
                emphasis = { p -> if (p.id in mode.hints) Emphasis.CURRENT else Emphasis.NORMAL }
            }
        }
        val byId = spec.parts.associateBy { it.id }
        return spec.parts.map { part ->
            PartPose(
                partId = part.id,
                position = Vec3.of(part.position) + offsetOf(part, byId, fraction, pulls),
                rotation = Quat4.fromEulerDegrees(part.rotationDeg),
                explodeFraction = fraction(part),
                emphasis = emphasis(part),
            )
        }
    }

    /** A part's own explode offset plus every ancestor's, so children travel with parents. */
    fun offsetOf(
        part: Part,
        byId: Map<String, Part>,
        fraction: (Part) -> Float,
        pulls: Map<String, Float> = emptyMap(),
    ): Vec3 {
        var total = Vec3.ZERO
        var cursor: Part? = part
        var hops = 0
        // Bounded walk: the validator rejects cycles, this guard keeps a bad spec from hanging.
        while (cursor != null && hops <= byId.size) {
            val pull = pulls[cursor.id]?.takeIf { it.isFinite() } ?: 0f
            total += Vec3.of(cursor.explodeAxis).normalized() * (cursor.explodeDistance * fraction(cursor) + pull)
            cursor = cursor.parentId?.let { byId[it] }
            hops++
        }
        return total
    }

    /** Radius of a sphere that contains the primitive, centered on the part position. */
    fun boundingRadius(part: Part): Float {
        val p = part.params
        val r = when (part.primitive) {
            Primitive.BOX -> {
                val s = p.size ?: listOf(0f, 0f, 0f)
                0.5f * sqrt(s[0] * s[0] + s[1] * s[1] + s[2] * s[2])
            }
            Primitive.CYLINDER, Primitive.CONE, Primitive.CAPSULE -> {
                val r0 = p.radius ?: 0f
                val h = (p.height ?: 0f) / 2f
                sqrt(r0 * r0 + h * h)
            }
            Primitive.SPHERE -> p.radius ?: 0f
            Primitive.TORUS -> p.outerRadius ?: 0f
            Primitive.GEAR -> {
                val r0 = p.radius ?: 0f
                val h = (p.thickness ?: 0f) / 2f
                sqrt(r0 * r0 + h * h)
            }
        }
        return if (r.isFinite()) r else 0f
    }

    /**
     * Centers the assembled model and scales it so the fully exploded model fits within
     * [targetHalfExtent] meters of the center on every axis.
     */
    fun fit(spec: SceneSpec, targetHalfExtent: Float): Fit {
        if (spec.parts.isEmpty()) return Fit(Vec3.ZERO, 1f)
        val assembled = poses(spec, ViewMode.Free(0f))
        // Leave room for scattered challenge parts and hand pulls, not just the slider's full explode.
        val exploded = poses(spec, ViewMode.Challenge(placed = emptySet()))
        val radii = spec.parts.associate { it.id to boundingRadius(it) }

        var min = Vec3(Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE)
        var max = Vec3(-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE)
        assembled.forEach { pose ->
            val r = radii[pose.partId] ?: 0f
            min = Vec3(
                minOf(min.x, pose.position.x - r),
                minOf(min.y, pose.position.y - r),
                minOf(min.z, pose.position.z - r),
            )
            max = Vec3(
                maxOf(max.x, pose.position.x + r),
                maxOf(max.y, pose.position.y + r),
                maxOf(max.z, pose.position.z + r),
            )
        }
        val center = (min + max) * 0.5f
        var extent = 0f
        (assembled + exploded).forEach { pose ->
            val r = radii[pose.partId] ?: 0f
            extent = maxOf(extent, (pose.position - center).maxAbs() + r)
        }
        val scale = if (extent < 1e-6f) 1f else (targetHalfExtent / extent).coerceIn(MIN_SCALE, MAX_SCALE)
        return Fit(center, scale)
    }

    /** Width, height and depth of the assembled model's bounding box, model meters. */
    fun assembledSize(spec: SceneSpec): Vec3 {
        if (spec.parts.isEmpty()) return Vec3.ZERO
        var min = Vec3(Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE)
        var max = Vec3(-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE)
        spec.parts.forEach { part ->
            val p = Vec3.of(part.position)
            val r = boundingRadius(part)
            min = Vec3(minOf(min.x, p.x - r), minOf(min.y, p.y - r), minOf(min.z, p.z - r))
            max = Vec3(maxOf(max.x, p.x + r), maxOf(max.y, p.y + r), maxOf(max.z, p.z + r))
        }
        return max - min
    }

    fun sanitizeFraction(f: Float): Float = if (f.isFinite()) f.coerceIn(0f, 1f) else 0f

    /** Smooth ease used for explode animation, 0..1 -> 0..1. */
    fun easeInOut(t: Float): Float {
        val x = sanitizeFraction(t)
        return x * x * (3f - 2f * x)
    }
}
