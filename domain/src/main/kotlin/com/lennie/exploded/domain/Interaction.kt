package com.lennie.exploded.domain

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/** Hands-on disassembly (add-on 7): turning a drag into travel along a part's own explode axis. */
object PullMath {

    /** Model-space drag delta projected onto the part's explode axis, meters. */
    fun project(part: Part, deltaModel: Vec3): Float {
        val axis = Vec3.of(part.explodeAxis).normalized()
        if (axis == Vec3.ZERO) return 0f
        val d = deltaModel dot axis
        return if (d.isFinite()) d else 0f
    }

    /** Furthest a part may be pulled; parts with no explode axis can't be pulled. */
    fun maxPull(part: Part, modelExtent: Float): Float {
        if (Vec3.of(part.explodeAxis).normalized() == Vec3.ZERO) return 0f
        return max(part.explodeDistance * PoseEngine.MAX_TRAVEL_FRACTION, modelExtent * 0.25f)
    }

    fun clamp(part: Part, value: Float, modelExtent: Float): Float =
        if (!value.isFinite()) 0f else value.coerceIn(0f, maxPull(part, modelExtent))

    /** Model-space position into the owner space the user sees: center, scale, then yaw about +Y. */
    fun toOwner(position: Vec3, fit: Fit, yawRadians: Float): Vec3 =
        Quat4.axisAngle(Vec3(0f, 1f, 0f), yawRadians).rotate((position - fit.center) * fit.scale)

    /** Owner-space drag delta back into model space (inverse yaw, inverse scale). */
    fun ownerDeltaToModel(delta: Vec3, fit: Fit, yawRadians: Float): Vec3 {
        if (fit.scale <= 0f) return Vec3.ZERO
        return Quat4.axisAngle(Vec3(0f, 1f, 0f), -yawRadians).rotate(delta) * (1f / fit.scale)
    }
}

/** Cutaway plane (add-on 9): parts in front of a plane facing the viewer fade away. */
object Cutaway {

    /**
     * [cut] 0..1 sweeps the plane from the front of the model (nothing cut) to the back
     * (everything cut). Returns the ids of parts whose centers are in front of the plane.
     */
    fun cutParts(poses: List<PartPose>, fit: Fit, yawRadians: Float, cut: Float): Set<String> {
        val c = PoseEngine.sanitizeFraction(cut)
        if (c <= 0f || poses.isEmpty()) return emptySet()
        val z = poses.associate { it.partId to PullMath.toOwner(it.position, fit, yawRadians).z }
        val zMax = z.values.max()
        val zMin = z.values.min()
        val eps = 1e-5f
        val plane = zMax + eps - c * (zMax - zMin + 2 * eps)
        return z.filterValues { it > plane }.keys
    }
}

/** Floating labels (add-on 12): pick which parts get a tag and lay tags out without overlaps. */
object LabelLayout {

    const val MAX_LABELS = 24

    data class Label(val partId: String, val anchor: Vec3, val position: Vec3)

    /** The largest parts first, so a 40-part model still reads at a glance. */
    fun pick(spec: SceneSpec, max: Int = MAX_LABELS): List<String> =
        spec.parts.sortedByDescending { PoseEngine.boundingRadius(it) }.take(max).map { it.id }

    /**
     * Places each label on the side its part sits on (left or right of [center]) at [radius]
     * from the center, then spreads each column vertically so tags are at least [spacing] apart
     * and stay within +-[limit]. All coordinates are owner space, meters.
     */
    fun layout(anchors: Map<String, Vec3>, center: Vec3, radius: Float, spacing: Float, limit: Float): List<Label> {
        if (anchors.isEmpty()) return emptyList()
        val (right, left) = anchors.entries.partition { it.value.x >= center.x }
        return column(right, center, radius, spacing, limit, side = 1f) +
            column(left, center, radius, spacing, limit, side = -1f)
    }

    private fun column(
        entries: List<Map.Entry<String, Vec3>>,
        center: Vec3,
        radius: Float,
        spacing: Float,
        limit: Float,
        side: Float,
    ): List<Label> {
        if (entries.isEmpty()) return emptyList()
        val sorted = entries.sortedByDescending { it.value.y }
        val ys = sorted.map { it.value.y.coerceIn(-limit, limit) }.toMutableList()
        // Push down from the top so neighbours keep their order and at least [spacing] apart.
        for (i in 1 until ys.size) ys[i] = minOf(ys[i], ys[i - 1] - spacing)
        // If the column ran off the bottom, shift it up as a block, then re-space from the bottom.
        val overflow = -limit - ys.last()
        if (overflow > 0f) {
            for (i in ys.indices) ys[i] += overflow
            for (i in ys.size - 2 downTo 0) ys[i] = maxOf(ys[i], ys[i + 1] + spacing)
        }
        val x = center.x + side * radius
        return sorted.mapIndexed { i, e -> Label(e.key, e.value, Vec3(x, ys[i], e.value.z)) }
    }
}

/** Life-size toggle (add-on 11). */
object RealScale {

    /** Reference objects for scale comparisons. */
    enum class Reference(
        val label: String,
        val meters: Float,
    ) {
        HAND("A hand, 19 cm", 0.19f),
        PERSON("A person, 1.75 m", 1.75f),
    }

    data class Info(
        /** Largest dimension of the real object, meters. */
        val realSize: Float,
        /** Owner-space scale that shows the model at exactly real size. */
        val lifeScale: Float,
        /** Whether real size fits inside the volume. */
        val fits: Boolean,
        /** "1:7" style ratio of the shown size to real size when it doesn't fit, else "1:1". */
        val ratioText: String,
        val reference: Reference,
        /** Height of the reference object at the shown scale, owner meters. */
        val referenceShownMeters: Float,
    )

    /** [shownScale] is the owner scale currently used (fit or life); [maxShown] the largest size the volume holds. */
    fun info(spec: SceneSpec, shownScale: Float, maxShown: Float): Info? {
        val real = spec.realSizeMeters ?: return null
        val s = PoseEngine.assembledSize(spec)
        val modelSize = maxOf(s.x, s.y, s.z)
        if (modelSize <= 0f || real <= 0f || shownScale <= 0f) return null
        val lifeScale = real / modelSize
        val fits = real <= maxShown
        val shown = modelSize * shownScale
        val ratio = real / shown
        val ratioText = if (abs(ratio - 1f) < 0.05f) "1:1" else formatRatio(ratio)
        val ref = if (real < 0.6f) Reference.HAND else Reference.PERSON
        return Info(real, lifeScale, fits, ratioText, ref, ref.meters * shown / real)
    }

    fun formatRatio(ratio: Float): String = when {
        ratio >= 1.5f -> "1:${ratio.roundToInt()}"
        ratio <= 0.67f -> "${(1f / ratio).roundToInt()}:1"
        else -> "1:1"
    }

    fun describe(meters: Float): String = when {
        meters >= 1f -> String.format(java.util.Locale.ROOT, "%.1f m", meters)
        else -> "${(meters * 100f).roundToInt()} cm"
    }
}

/** Tabletop mode (add-on 10): which detected surface to put the model on, and how big. */
object TablePicker {

    /** A detected plane in world space; [width] and [depth] are its bounding box, meters. */
    data class Plane(val isTable: Boolean, val upward: Boolean, val width: Float, val depth: Float, val center: Vec3)

    /** Smallest usable table side, meters. */
    const val MIN_SIDE = 0.25f

    /** The largest upward-facing table at least [MIN_SIDE] on its short side, or null. */
    fun pick(planes: List<Plane>): Plane? = planes
        .filter {
            it.isTable && it.upward && it.width.isFinite() && it.depth.isFinite() &&
                minOf(it.width, it.depth) >= MIN_SIDE
        }
        .maxByOrNull { it.width * it.depth }

    /** Half-extent the model may fill on [plane]: 30% of the short side, between 8 and 35 cm. */
    fun halfExtentFor(plane: Plane): Float = (minOf(plane.width, plane.depth) * 0.3f).coerceIn(0.08f, 0.35f)

    /** Where the scene's center goes so a model of [halfHeight] rests on the surface. */
    fun placement(plane: Plane, halfHeight: Float): Vec3 = plane.center + Vec3(0f, halfHeight, 0f)
}
