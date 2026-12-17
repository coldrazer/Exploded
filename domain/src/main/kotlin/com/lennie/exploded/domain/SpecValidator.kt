package com.lennie.exploded.domain

import kotlin.math.abs

/** One problem found in a spec. [path] uses JSON-pointer-like notation, e.g. `parts[3].params.radius`. */
data class SpecIssue(val path: String, val message: String) {
    override fun toString(): String = "$path: $message"
}

/**
 * Semantic validation beyond what the JSON schema can express: referential integrity, cycles,
 * per-primitive required params, finite numbers and bounds. The proxy runs the same rules in
 * TypeScript (proxy/src/schema.ts); shared fixtures keep them in step.
 */
object SpecValidator {

    private val OUT_OF_BOUNDS = "must be within +-${SpecLimits.MAX_COORD} m"

    fun validate(spec: SceneSpec): List<SpecIssue> {
        val issues = mutableListOf<SpecIssue>()
        validateHeader(spec, issues)
        validateParts(spec, issues)
        validateSteps(spec, issues)
        validateQuiz(spec, issues)
        validateExtras(spec, issues)
        return issues
    }

    fun isValid(spec: SceneSpec): Boolean = validate(spec).isEmpty()

    private fun validateHeader(spec: SceneSpec, issues: MutableList<SpecIssue>) {
        if (spec.schemaVersion != SpecLimits.SCHEMA_VERSION) {
            issues += SpecIssue("schemaVersion", "must be ${SpecLimits.SCHEMA_VERSION}, was ${spec.schemaVersion}")
        }
        if (!SpecLimits.ID_PATTERN.matches(spec.id)) {
            issues += SpecIssue("id", "must match ${SpecLimits.ID_PATTERN.pattern}")
        }
        text(spec.title, "title", 1, SpecLimits.TITLE_MAX, issues)
        text(spec.prompt, "prompt", 1, SpecLimits.PROMPT_MAX, issues)
        text(spec.summary, "summary", 1, SpecLimits.SUMMARY_MAX, issues)
    }

    private fun validateParts(spec: SceneSpec, issues: MutableList<SpecIssue>) {
        val parts = spec.parts
        if (parts.size !in SpecLimits.MIN_PARTS..SpecLimits.MAX_PARTS) {
            issues += SpecIssue(
                "parts",
                "needs ${SpecLimits.MIN_PARTS} to ${SpecLimits.MAX_PARTS} parts, has ${parts.size}",
            )
        }
        val seen = HashSet<String>()
        parts.forEachIndexed { i, part ->
            val p = "parts[$i]"
            if (!SpecLimits.ID_PATTERN.matches(part.id)) {
                issues += SpecIssue("$p.id", "must match ${SpecLimits.ID_PATTERN.pattern}")
            }
            if (!seen.add(part.id)) issues += SpecIssue("$p.id", "duplicate id '${part.id}'")
            text(part.name, "$p.name", 1, SpecLimits.NAME_MAX, issues)
            text(part.function, "$p.function", 1, SpecLimits.TEXT_MAX, issues)
            text(part.failureEffect, "$p.failureEffect", 1, SpecLimits.TEXT_MAX, issues)
            vec3(part.position, "$p.position", issues) { v ->
                if (abs(v) > SpecLimits.MAX_COORD) "must be within +-${SpecLimits.MAX_COORD} m" else null
            }
            vec3(part.rotationDeg, "$p.rotationDeg", issues) { v ->
                if (abs(v) > 360f) "must be within +-360 degrees" else null
            }
            vec3(part.explodeAxis, "$p.explodeAxis", issues) { null }
            if (part.explodeAxis.size == 3 && part.explodeAxis.all { it.isFinite() }) {
                val len = Vec3.of(part.explodeAxis).length()
                if (len < 1e-6f && part.explodeDistance > 0f) {
                    issues += SpecIssue("$p.explodeAxis", "must be non-zero when explodeDistance > 0")
                }
            }
            if (!part.explodeDistance.isFinite() ||
                part.explodeDistance < 0f ||
                part.explodeDistance > SpecLimits.MAX_EXPLODE_DISTANCE
            ) {
                issues += SpecIssue("$p.explodeDistance", "must be in 0..${SpecLimits.MAX_EXPLODE_DISTANCE}")
            }
            validateParams(part, p, issues)
        }
        validateParents(parts, issues)
    }

    private fun validateParams(part: Part, p: String, issues: MutableList<SpecIssue>) {
        val params = part.params
        val path = "$p.params"
        when (part.primitive) {
            Primitive.BOX -> {
                val size = params.size
                if (size == null) {
                    issues += SpecIssue("$path.size", "required for box")
                } else {
                    vec3(size, "$path.size", issues) { v -> dimensionProblem(v) }
                }
                params.cornerRadius?.let { cr ->
                    val minHalf = size?.filter { it.isFinite() }?.minOrNull()?.div(2f) ?: 0f
                    if (!cr.isFinite() || cr < 0f || cr > minHalf) {
                        issues += SpecIssue("$path.cornerRadius", "must be in 0..half the smallest side")
                    }
                }
            }
            Primitive.CYLINDER, Primitive.CONE, Primitive.CAPSULE -> {
                dim(params.radius, "$path.radius", part.primitive, issues)
                dim(params.height, "$path.height", part.primitive, issues)
                val r = params.radius
                val h = params.height
                if (part.primitive == Primitive.CAPSULE && r != null && h != null && h < 2 * r) {
                    issues += SpecIssue("$path.height", "capsule height includes both caps; must be >= 2 * radius")
                }
            }
            Primitive.SPHERE -> dim(params.radius, "$path.radius", part.primitive, issues)
            Primitive.TORUS -> {
                dim(params.outerRadius, "$path.outerRadius", part.primitive, issues)
                dim(params.innerRadius, "$path.innerRadius", part.primitive, issues)
                val o = params.outerRadius
                val inner = params.innerRadius
                if (o != null && inner != null && inner >= o) {
                    issues += SpecIssue("$path.innerRadius", "must be smaller than outerRadius")
                }
            }
            Primitive.GEAR -> {
                dim(params.radius, "$path.radius", part.primitive, issues)
                dim(params.thickness, "$path.thickness", part.primitive, issues)
                dim(params.toothDepth, "$path.toothDepth", part.primitive, issues)
                val teeth = params.teeth
                if (teeth == null) {
                    issues += SpecIssue("$path.teeth", "required for gear")
                } else if (teeth !in SpecLimits.MIN_GEAR_TEETH..SpecLimits.MAX_GEAR_TEETH) {
                    issues += SpecIssue(
                        "$path.teeth",
                        "must be ${SpecLimits.MIN_GEAR_TEETH}..${SpecLimits.MAX_GEAR_TEETH}",
                    )
                }
                val r = params.radius
                val d = params.toothDepth
                if (r != null && d != null && d >= r) {
                    issues += SpecIssue("$path.toothDepth", "must be smaller than radius")
                }
            }
        }
    }

    private fun validateParents(parts: List<Part>, issues: MutableList<SpecIssue>) {
        val byId = parts.associateBy { it.id }
        parts.forEachIndexed { i, part ->
            val parent = part.parentId ?: return@forEachIndexed
            if (parent == part.id) {
                issues += SpecIssue("parts[$i].parentId", "a part cannot be its own parent")
                return@forEachIndexed
            }
            if (parent !in byId) {
                issues += SpecIssue("parts[$i].parentId", "unknown part '$parent'")
                return@forEachIndexed
            }
            // Walk up; a chain longer than the part count means a cycle.
            var cursor: String? = parent
            var hops = 0
            while (cursor != null && hops <= parts.size) {
                if (cursor == part.id) {
                    issues += SpecIssue("parts[$i].parentId", "parent chain forms a cycle")
                    break
                }
                cursor = byId[cursor]?.parentId
                hops++
            }
        }
    }

    private fun validateSteps(spec: SceneSpec, issues: MutableList<SpecIssue>) {
        val steps = spec.steps
        if (steps.size !in SpecLimits.MIN_STEPS..SpecLimits.MAX_STEPS) {
            issues += SpecIssue(
                "steps",
                "needs ${SpecLimits.MIN_STEPS} to ${SpecLimits.MAX_STEPS} steps, has ${steps.size}",
            )
        }
        val ids = spec.parts.map { it.id }.toSet()
        val placed = HashMap<String, Int>()
        steps.forEachIndexed { i, step ->
            text(step.caption, "steps[$i].caption", 1, SpecLimits.CAPTION_MAX, issues)
            if (step.partIds.isEmpty()) issues += SpecIssue("steps[$i].partIds", "must name at least one part")
            step.partIds.forEachIndexed { j, id ->
                if (id !in ids) issues += SpecIssue("steps[$i].partIds[$j]", "unknown part '$id'")
                val earlier = placed.put(id, i)
                if (earlier != null) {
                    issues += SpecIssue("steps[$i].partIds[$j]", "part '$id' already placed in step $earlier")
                }
            }
        }
    }

    private fun validateQuiz(spec: SceneSpec, issues: MutableList<SpecIssue>) {
        if (spec.quiz.size != SpecLimits.QUIZ_ITEMS) {
            issues += SpecIssue("quiz", "needs exactly ${SpecLimits.QUIZ_ITEMS} items, has ${spec.quiz.size}")
        }
        spec.quiz.forEachIndexed { i, q ->
            val p = "quiz[$i]"
            text(q.question, "$p.question", 1, SpecLimits.QUESTION_MAX, issues)
            text(q.explanation, "$p.explanation", 1, SpecLimits.TEXT_MAX, issues)
            if (q.options.size != SpecLimits.QUIZ_OPTIONS) {
                issues += SpecIssue("$p.options", "needs exactly ${SpecLimits.QUIZ_OPTIONS} options")
            }
            q.options.forEachIndexed { j, o -> text(o, "$p.options[$j]", 1, SpecLimits.OPTION_MAX, issues) }
            if (q.answerIndex !in 0 until SpecLimits.QUIZ_OPTIONS) {
                issues += SpecIssue("$p.answerIndex", "must be 0..${SpecLimits.QUIZ_OPTIONS - 1}")
            }
        }
    }

    private fun validateExtras(spec: SceneSpec, issues: MutableList<SpecIssue>) {
        spec.realSizeMeters?.let { r ->
            if (!r.isFinite() || r < SpecLimits.MIN_REAL_SIZE || r > SpecLimits.MAX_REAL_SIZE) {
                val range = "${SpecLimits.MIN_REAL_SIZE}..${SpecLimits.MAX_REAL_SIZE}"
                issues += SpecIssue("realSizeMeters", "must be $range m")
            }
        }
        val ids = spec.parts.map { it.id }.toSet()
        spec.motion?.let { m ->
            text(m.label, "motion.label", 1, SpecLimits.MOTION_LABEL_MAX, issues)
            if (m.drivers.isEmpty() || m.drivers.size > SpecLimits.MAX_DRIVERS) {
                issues += SpecIssue("motion.drivers", "needs 1 to ${SpecLimits.MAX_DRIVERS} drivers")
            }
            val perPart = HashMap<String, Int>()
            m.drivers.forEachIndexed { i, d ->
                val p = "motion.drivers[$i]"
                if (d.partId !in ids) issues += SpecIssue("$p.partId", "unknown part '${d.partId}'")
                val count = (perPart[d.partId] ?: 0) + 1
                perPart[d.partId] = count
                if (count > SpecLimits.MAX_DRIVERS_PER_PART) {
                    issues += SpecIssue("$p.partId", "at most ${SpecLimits.MAX_DRIVERS_PER_PART} drivers per part")
                }
                vec3(d.axis, "$p.axis", issues) { null }
                if (d.axis.size == 3 && d.axis.all { it.isFinite() } && Vec3.of(d.axis).length() < 1e-6f) {
                    issues += SpecIssue("$p.axis", "must be non-zero")
                }
                val r = d.ratio
                val size = kotlin.math.abs(r)
                if (!r.isFinite() || size > SpecLimits.MAX_RATIO || size < SpecLimits.MIN_RATIO) {
                    issues += SpecIssue("$p.ratio", "must be ${SpecLimits.MIN_RATIO}..${SpecLimits.MAX_RATIO} in size")
                }
                if (!d.phaseDeg.isFinite() || kotlin.math.abs(d.phaseDeg) > 360f) {
                    issues += SpecIssue("$p.phaseDeg", "must be within +-360")
                }
                when (d.kind) {
                    DriverKind.ORBIT -> {
                        val pivot = d.pivot
                        if (pivot == null) {
                            issues += SpecIssue("$p.pivot", "required for orbit")
                        } else {
                            vec3(pivot, "$p.pivot", issues) { v ->
                                if (kotlin.math.abs(v) > SpecLimits.MAX_COORD) OUT_OF_BOUNDS else null
                            }
                        }
                    }
                    DriverKind.SLIDE -> {
                        val a = d.amplitude
                        if (a == null || !a.isFinite() || a <= 0f || a > SpecLimits.MAX_SLIDE) {
                            issues += SpecIssue("$p.amplitude", "required for slide, 0..${SpecLimits.MAX_SLIDE} m")
                        }
                    }
                    DriverKind.SWING -> {
                        val a = d.amplitudeDeg
                        if (a == null || !a.isFinite() || a <= 0f || a > SpecLimits.MAX_SWING_DEG) {
                            issues += SpecIssue("$p.amplitudeDeg", "required for swing, 0..${SpecLimits.MAX_SWING_DEG}")
                        }
                        d.pivot?.let { pivot ->
                            vec3(pivot, "$p.pivot", issues) { v ->
                                if (kotlin.math.abs(v) > SpecLimits.MAX_COORD) OUT_OF_BOUNDS else null
                            }
                        }
                    }
                    DriverKind.SPIN -> Unit
                }
            }
        }
        spec.tour?.let { tour ->
            if (tour.size !in SpecLimits.TOUR_MIN..SpecLimits.TOUR_MAX) {
                issues += SpecIssue("tour", "needs ${SpecLimits.TOUR_MIN} to ${SpecLimits.TOUR_MAX} stops")
            }
            tour.forEachIndexed { i, stop ->
                val p = "tour[$i]"
                text(stop.text, "$p.text", 1, SpecLimits.TOUR_TEXT_MAX, issues)
                stop.stepIndex?.let { k ->
                    if (k !in spec.steps.indices) issues += SpecIssue("$p.stepIndex", "no step $k")
                }
                if (stop.partIds.size > SpecLimits.TOUR_PARTS_MAX) {
                    issues += SpecIssue("$p.partIds", "at most ${SpecLimits.TOUR_PARTS_MAX} parts")
                }
                stop.partIds.forEachIndexed { j, id ->
                    if (id !in ids) issues += SpecIssue("$p.partIds[$j]", "unknown part '$id'")
                }
                stop.explode?.let { e ->
                    if (!e.isFinite() || e < 0f || e > 1f) issues += SpecIssue("$p.explode", "must be 0..1")
                }
            }
        }
    }

    private fun text(value: String, path: String, min: Int, max: Int, issues: MutableList<SpecIssue>) {
        val trimmed = value.trim()
        if (trimmed.length < min) issues += SpecIssue(path, "must not be blank")
        if (value.length > max) issues += SpecIssue(path, "must be at most $max characters, was ${value.length}")
    }

    private fun vec3(values: List<Float>, path: String, issues: MutableList<SpecIssue>, rule: (Float) -> String?) {
        if (values.size != 3) {
            issues += SpecIssue(path, "must have exactly 3 numbers, has ${values.size}")
            return
        }
        values.forEachIndexed { i, v ->
            if (!v.isFinite()) {
                issues += SpecIssue("$path[$i]", "must be a finite number")
            } else {
                rule(v)?.let { issues += SpecIssue("$path[$i]", it) }
            }
        }
    }

    private fun dim(value: Float?, path: String, primitive: Primitive, issues: MutableList<SpecIssue>) {
        if (value == null) {
            issues += SpecIssue(path, "required for ${primitive.name.lowercase()}")
            return
        }
        dimensionProblem(value)?.let { issues += SpecIssue(path, it) }
    }

    private fun dimensionProblem(v: Float): String? = when {
        !v.isFinite() -> "must be a finite number"
        v < SpecLimits.MIN_DIMENSION -> "must be at least ${SpecLimits.MIN_DIMENSION} m"
        v > SpecLimits.MAX_DIMENSION -> "must be at most ${SpecLimits.MAX_DIMENSION} m"
        else -> null
    }
}
