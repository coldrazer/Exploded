package com.lennie.exploded.domain

/** Streaming build (add-on 6): a renderable preview from the parts that have arrived so far. */
object StreamPreview {

    const val PREVIEW_ID = "streaming_preview"

    /**
     * Keeps parts in arrival order, drops duplicates and anything unsafe to draw, and only keeps a
     * child once its parent has arrived (the renderer needs parents first). Null until one part fits.
     * The result is for drawing only: it has no steps or quiz and is never validated or saved.
     */
    fun spec(prompt: String, parts: List<Part>): SceneSpec? {
        val kept = LinkedHashMap<String, Part>()
        for (p in parts) {
            if (kept.size >= SpecLimits.MAX_PARTS) break
            if (p.id in kept || !drawable(p)) continue
            val parent = p.parentId
            if (parent != null && parent !in kept) continue
            kept[p.id] = p
        }
        if (kept.isEmpty()) return null
        return SceneSpec(
            schemaVersion = SpecLimits.SCHEMA_VERSION,
            id = PREVIEW_ID,
            title = "Building…",
            prompt = prompt,
            summary = "",
            parts = kept.values.toList(),
            steps = emptyList(),
            quiz = emptyList(),
        )
    }

    private fun drawable(p: Part): Boolean {
        if (!SpecLimits.ID_PATTERN.matches(p.id)) return false
        val vectors = listOf(p.position, p.rotationDeg, p.explodeAxis)
        if (vectors.any { v -> v.size != 3 || v.any { !it.isFinite() || kotlin.math.abs(it) > 360f } }) return false
        if (p.position.any { kotlin.math.abs(it) > SpecLimits.MAX_COORD }) return false
        if (!p.explodeDistance.isFinite() || p.explodeDistance !in 0f..SpecLimits.MAX_EXPLODE_DISTANCE) return false
        val prm = p.params
        val dims = listOfNotNull(prm.radius, prm.height, prm.outerRadius, prm.innerRadius, prm.thickness) +
            listOfNotNull(prm.toothDepth) +
            prm.size.orEmpty()
        if (dims.any { !it.isFinite() || it < SpecLimits.MIN_DIMENSION || it > SpecLimits.MAX_DIMENSION }) return false
        return when (p.primitive) {
            Primitive.BOX -> prm.size?.size == 3
            Primitive.CYLINDER, Primitive.CONE, Primitive.CAPSULE -> prm.radius != null && prm.height != null
            Primitive.SPHERE -> prm.radius != null
            Primitive.TORUS -> prm.outerRadius != null && prm.innerRadius != null && prm.innerRadius < prm.outerRadius
            Primitive.GEAR ->
                prm.radius != null && prm.thickness != null && prm.toothDepth != null &&
                    prm.teeth != null && prm.teeth in SpecLimits.MIN_GEAR_TEETH..SpecLimits.MAX_GEAR_TEETH &&
                    prm.toothDepth < prm.radius
        }
    }
}
