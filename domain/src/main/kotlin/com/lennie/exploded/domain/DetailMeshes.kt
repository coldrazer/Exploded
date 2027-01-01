package com.lennie.exploded.domain

/** Local, immutable scene description shared by all slider and playback states on one level. */
class DetailMeshes(private val key: String, private val node: Element) {
    internal val kind = if (node.glyph.isEmpty()) key else node.title
    internal val track = key.substringAfter("song_").substringBefore('_')
    internal val pieces = List(node.children.size) { Piece() }
    internal var direction = axial
    internal var spacing = 188f
    internal var route = listOf<Vec3>()
    internal var cycle = 4f
    internal var note = "Follow the highlighted interfaces in assembly order."
    internal var scan = false
    internal var airflow = false
    internal fun piece(i: Int, build: Piece.() -> Unit) = pieces[i].apply(build)
    internal fun trace(text: String, vararg points: Vec3) {
        note = text
        route = points.toList()
    }

    private fun build(): SceneSpec {
        when {
            key.startsWith("song_") -> scoreDrawing()
            key.startsWith("paper_") -> studyDrawing(node.children)
            kind == "Rolling bearing" || kind == "Bolted joint" || kind == "Surface protection" -> hardware()
            key.startsWith("jet_engine_") -> propulsion()
            key.startsWith("golden_gate_") -> structure()
            else -> electronics()
        }
        val parts = node.children.mapIndexed { i, child ->
            val piece = pieces[i]
            val meshes = piece.layers.values
            var lo = v(10000, 10000, 10000)
            var hi = lo * -1f
            for (mesh in meshes) for (p in mesh.vertices) {
                lo = Vec3(minOf(lo.x, p.x), minOf(lo.y, p.y), minOf(lo.z, p.z))
                hi = Vec3(maxOf(hi.x, p.x), maxOf(hi.y, p.y), maxOf(hi.z, p.z))
            }
            val center = (lo + hi) * .5f
            val span = (hi - lo) * .001f
            for (mesh in meshes) {
                mesh.vertices.replaceAll { (it - center) * .001f }
            }
            piece.pivot = (piece.pivot - center) * .001f
            val index = i - pieces.lastIndex * .5f
            val delta = (piece.offset ?: direction * (spacing * index)) * .001f
            val axis = if (delta.length() == 0f) direction else delta.normalized()
            Part(
                "p${i}_${child.glyph}", child.title, Primitive.BOX,
                PrimitiveParams(size = listOf(span.x, span.y, span.z).map { it.coerceAtLeast(.008f) }),
                listOf(center.x * .001f, center.y * .001f, center.z * .001f),
                colorToken = piece.layers.keys.first(), explodeAxis = listOf(axis.x, axis.y, axis.z),
                explodeDistance = delta.length(), function = child.text, failureEffect = "",
            )
        }
        return SceneSpec(
            1,
            "detail/$key",
            node.title,
            node.title,
            node.text,
            parts,
            parts.map { AssemblyStep(listOf(it.id), it.function) },
            emptyList(),
        )
    }
    val scene: SceneSpec by lazy { build() }
    fun layers(part: Part) = pieces[scene.parts.indexOf(part)].layers.filterValues { it.vertices.isNotEmpty() }
    val instruction get() = scene.let { note }
    val axialView get() = scene.let { kotlin.math.abs(direction.z) > .9f }
    val yaw get() = if (axialView) .32f else if (scan) .08f else .26f
    val pitch get() = scene.let { if (scan) -.07f else -.22f }
    val scanning get() = scene.let { scan }
    val seconds get() = scene.let { cycle }
    fun animate(input: List<PartPose>, phase: Float): List<PartPose> = input.mapIndexed { i, pose ->
        val p = pieces[i]
        val motion = (1 - cosine(phase)) * .5f
        val lift = p.lift * (.001f * motion)
        // The nut turns one revolution per 76/12 mm of travel.
        val q = Quat4.axisAngle(p.axis, TURN * (phase * p.spin + lift.z * 12000 / 76))
        pose.copy(position = pose.position + p.pivot - q.rotate(p.pivot) + lift, rotation = q * pose.rotation)
    }
    private fun cosine(phase: Float) = kotlin.math.cos(phase * TURN)

    /** Moving tracers use the instantaneous mating positions, including during disassembly. */
    fun markers(poses: List<PartPose>, phase: Float, isolated: Int?): List<Vec3> {
        if (scan) {
            return poses.mapIndexedNotNull { i, p ->
                if (isolated != null && i != isolated) {
                    null
                } else {
                    (if (isolated == null) p.position else Vec3.ZERO) + v((phase - .5f) * .244f, 0, .024f)
                }
            }
        }
        if (route.size < 2) return emptyList()
        if (kind in listOf(
                "PMOS pull-up", "NMOS pull-down", "MOS transistor", "Access transistor",
                "Switching device", "Cell channel",
            ) && phase >= .5f
        ) {
            return emptyList()
        }
        if (isolated != null) {
            val size = requireNotNull(scene.parts[isolated].params.size)
            return List(5) { i ->
                val t = (phase * 2 + i * .04f) % 1f
                v((t - .5f) * size[0], 0, size[2] * .5f + .003f)
            }
        }
        val path = route.mapIndexed { i, pt ->
            val k = (i * pieces.lastIndex.toFloat() / route.lastIndex + .5f).toInt()
            val joint = if (kind == "Logic gate" && i < 2) {
                if (phase < .5f) 0 else 1
            } else if (kind == "Logic gate") 2 else k
            val point = if (kind == "Logic gate" && i < 2 && phase >= .5f) pt - up * 60f else pt
            point * .001f + (poses[joint].position - Vec3.of(scene.parts[joint].position))
        }
        return List(if (airflow) 15 else 5) { j ->
            val u = ((phase * 2f + (j % 5) * .046f) % 1f) * path.lastIndex
            val s = u.toInt().coerceAtMost(path.lastIndex - 1)
            Vec3.lerp(path[s], path[s + 1], u - s) + if (airflow) up * ((j / 5 - 1) * .009f) else Vec3.ZERO
        }
    }
}
