package com.lennie.exploded.domain

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Geometry checker (add-on 17): structural problems a schema can't see. Mirrored in
 * proxy/src/geometry.ts, which feeds errors into Claude's repair round; both run
 * schema/fixtures/geometry so they agree.
 */
object GeometryLint {

    @Serializable
    enum class Code {
        /** Two identical parts in the same place: one is invisible. Error. */
        @SerialName("coincident")
        COINCIDENT,

        /** A part far from every other part: probably mispositioned. Warning. */
        @SerialName("floating")
        FLOATING,

        /** An outer part that explodes toward the center, through other parts. Warning. */
        @SerialName("inward_explode")
        INWARD_EXPLODE,

        /** A part in an assembly step that never moves, so the step shows nothing. Warning. */
        @SerialName("stuck_step")
        STUCK_STEP,

        /** Two overlapping parts that stay overlapped at full explode. Warning. */
        @SerialName("no_separation")
        NO_SEPARATION,
    }

    @Serializable
    enum class Severity {
        @SerialName("error")
        ERROR,

        @SerialName("warning")
        WARNING,
    }

    @Serializable
    data class Issue(val code: Code, val severity: Severity, val partIds: List<String>, val message: String)

    @Serializable
    data class Report(val score: Int, val issues: List<Issue>) {
        val errors: Int get() = issues.count { it.severity == Severity.ERROR }
    }

    const val ERROR_PENALTY = 25
    const val WARNING_PENALTY = 5
    const val FLOATING_GAP = 0.15f
    const val INWARD_DOT = -0.5f
    const val CENTER_SHARE = 0.1f
    const val SEPARATION_SHARE = 0.8f

    fun check(spec: SceneSpec): Report {
        val parts = spec.parts
        if (parts.isEmpty()) return Report(100, emptyList())
        val issues = mutableListOf<Issue>()
        val radius = parts.associate { it.id to PoseEngine.boundingRadius(it) }
        val pos = parts.associate { it.id to Vec3.of(it.position) }
        val size = PoseEngine.assembledSize(spec)
        val extent = maxOf(size.x, size.y, size.z).coerceAtLeast(1e-6f)
        val center = parts.map { Vec3.of(it.position) }.reduce { a, b -> a + b } * (1f / parts.size)

        // Coincident duplicates.
        for (i in parts.indices) {
            for (j in i + 1 until parts.size) {
                val a = parts[i]
                val b = parts[j]
                val same = a.primitive == b.primitive && a.params == b.params && a.rotationDeg == b.rotationDeg
                if (same && (pos.getValue(a.id) - pos.getValue(b.id)).length() < 1e-4f) {
                    val message = "${a.id} and ${b.id} are identical and in the same place"
                    issues += Issue(Code.COINCIDENT, Severity.ERROR, listOf(a.id, b.id), message)
                }
            }
        }

        // Floating parts: gap to the nearest other part's bounding sphere.
        if (parts.size >= 2) {
            parts.forEach { a ->
                val nearestGap = parts.filter { it.id != a.id }.minOf { b ->
                    (pos.getValue(a.id) - pos.getValue(b.id)).length() - radius.getValue(a.id) - radius.getValue(b.id)
                }
                if (nearestGap > FLOATING_GAP * extent) {
                    val message = "${a.id} floats away from every other part"
                    issues += Issue(Code.FLOATING, Severity.WARNING, listOf(a.id), message)
                }
            }
        }

        // Inward explode.
        parts.forEach { p ->
            if (p.explodeDistance <= 0f) return@forEach
            val out = pos.getValue(p.id) - center
            if (out.length() < CENTER_SHARE * extent) return@forEach
            val axis = Vec3.of(p.explodeAxis).normalized()
            if ((axis dot out.normalized()) < INWARD_DOT) {
                val message = "${p.id} explodes toward the center"
                issues += Issue(Code.INWARD_EXPLODE, Severity.WARNING, listOf(p.id), message)
            }
        }

        // Stuck steps: stepped parts that never move (no own distance and no moving ancestor).
        val byId = parts.associateBy { it.id }
        spec.steps.forEach { step ->
            step.partIds.mapNotNull { byId[it] }.forEach { p ->
                if (PoseEngine.offsetOf(p, byId, { 1f }).length() < 1e-6f) {
                    val message = "${p.id} is in a step but never moves"
                    issues += Issue(Code.STUCK_STEP, Severity.WARNING, listOf(p.id), message)
                }
            }
        }

        // Overlaps that survive the full explode.
        val exploded = PoseEngine.poses(spec, ViewMode.Free(1f)).associate { it.partId to it.position }
        for (i in parts.indices) {
            for (j in i + 1 until parts.size) {
                val a = parts[i].id
                val b = parts[j].id
                val rMin = minOf(radius.getValue(a), radius.getValue(b))
                if (rMin <= 0f) continue
                // Long, thin parts can be fully separated even when their bounding spheres overlap.
                val left = parts[i]
                val right = parts[j]
                if (left.primitive == Primitive.BOX && right.primitive == Primitive.BOX &&
                    left.rotationDeg.all { it == 0f } && right.rotationDeg.all { it == 0f }
                ) {
                    val delta = exploded.getValue(a) - exploded.getValue(b)
                    val gap = listOf(delta.x, delta.y, delta.z)
                    val w = left.params.size
                    val h = right.params.size
                    if (w != null && h != null && gap.indices.any {
                            kotlin.math.abs(gap[it]) * 2 >= w[it] + h[it]
                        }
                    ) {
                        continue
                    }
                }
                val reach = radius.getValue(a) + radius.getValue(b)
                val overlapAssembled = reach - (pos.getValue(a) - pos.getValue(b)).length()
                val overlapExploded = reach - (exploded.getValue(a) - exploded.getValue(b)).length()
                val moved = (exploded.getValue(a) - pos.getValue(a)).length() +
                    (exploded.getValue(b) - pos.getValue(b)).length()
                if (overlapAssembled > 0f && moved > 0f && overlapExploded > SEPARATION_SHARE * 2f * rMin) {
                    val message = "$a and $b still overlap when exploded"
                    issues += Issue(Code.NO_SEPARATION, Severity.WARNING, listOf(a, b), message)
                }
            }
        }

        val penalty = issues.sumOf { if (it.severity == Severity.ERROR) ERROR_PENALTY else WARNING_PENALTY }
        return Report((100 - penalty).coerceAtLeast(0), issues)
    }
}
