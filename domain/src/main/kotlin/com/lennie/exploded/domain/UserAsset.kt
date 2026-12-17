package com.lennie.exploded.domain

import java.util.UUID
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** Local-only geometry, separate from the generated model and sharing contracts. */
class UserAsset(val spec: SceneSpec, val shapes: Map<String, PartMesh>, val audio: AudioImport.Clip? = null) {
    data class Piece(val name: String, val mesh: PartMesh, val note: String, val color: ColorToken? = null)
    companion object {
        private val paints = listOf(ColorToken.METAL, ColorToken.COPPER, ColorToken.ACCENT, ColorToken.CERAMIC)
        fun build(title: String, description: String, pieces: List<Piece>, audio: AudioImport.Clip? = null): UserAsset {
            require(pieces.size in 1..32) { "Choose a model with 1–32 components." }
            val points = pieces.flatMap { it.mesh.vertices }
            require(points.size in 3..240000 && points.all { it.maxAbs() < 1e7f }) { "Invalid or excessive geometry." }
            fun bounds(v: List<Vec3>): Pair<Vec3, Vec3> {
                val lo = Vec3(v.minOf { it.x }, v.minOf { it.y }, v.minOf { it.z })
                val hi = Vec3(v.maxOf { it.x }, v.maxOf { it.y }, v.maxOf { it.z })
                return (hi + lo) * .5f to (hi - lo)
            }
            val (center, span) = bounds(points)
            require(span.maxAbs() > .000001f)
            val scale = .63f / span.maxAbs()
            val shapes = mutableMapOf<String, PartMesh>()
            val parts = pieces.mapIndexed { i, piece ->
                val shape = piece.mesh
                val (pivot, extent) = bounds(shape.vertices)
                val pos = (pivot - center) * scale
                val size = extent * scale
                val id = "piece_$i"
                shape.vertices.replaceAll { (it - pivot) * scale }
                shapes[id] = shape
                val a = 2 * PI * i / pieces.size
                val axis = Vec3(cos(a).toFloat(), sin(a).toFloat(), .16f).normalized()
                Part(
                    id, piece.name.take(40), Primitive.BOX,
                    PrimitiveParams(size = listOf(size.x, size.y, size.z).map { max(.008f, it) }),
                    listOf(pos.x, pos.y, pos.z), colorToken = piece.color ?: paints[i % paints.size],
                    explodeAxis = listOf(axis.x, axis.y, axis.z), explodeDistance = .19f,
                    function = piece.note.take(
                        280,
                    ),
                    failureEffect = "Separate the neighboring pieces to inspect their fit.",
                )
            }
            val id = "local_" + UUID.randomUUID().toString().replace("-", "")
            return UserAsset(
                SceneSpec(
                    1,
                    id,
                    title.take(60),
                    title.take(160),
                    description,
                    parts,
                    parts.map { AssemblyStep(listOf(it.id), it.name) },
                    emptyList(),
                ),
                shapes,
                audio,
            )
        }

        fun fromText(text: String): UserAsset {
            val names = text.split(',', '\n', ';').map { it.trim() }.filter { it.isNotBlank() }
            require(names.size in 2..24) { "List 2–24 pieces separated by commas." }
            return build(
                "My assembly",
                "Concept stack made from your parts list.",
                names.mapIndexed { i, n ->
                    val mesh = PartMesh()
                    val edge = 1f - .4f * i / names.size
                    mesh.box(0f, i * .13f, 0f, edge, .12f, edge * .66f)
                    Piece(n, mesh, "Layer ${i + 1} of ${names.size} · $n")
                },
            )
        }

        fun paper(pages: List<String>): UserAsset {
            val sections = pages.mapIndexed { index, text ->
                val sample = text.replace(Regex("\\s+"), " ").trim()
                val role = listOf(
                    "Abstract", "Introduction", "Methods", "Results", "Discussion", "Conclusion", "References",
                )
                    .firstOrNull { sample.contains(it, true) } ?: "Page"
                val mesh = PartMesh()
                val x = index * .43f
                val category = when (role) {
                    "Abstract", "Conclusion" -> "Claim"
                    "Results", "Methods" -> "Evidence"
                    "Discussion" -> "Interpretation"
                    else -> "Context"
                }
                val y = when (category) {
                    "Claim" -> .30f
                    "Evidence" -> -.30f
                    else -> 0f
                }
                mesh.box(x, y, -index * .022f, .4f, .55f, .012f)
                val lines = sample.chunked(45).take(12)
                lines.forEachIndexed { j, line ->
                    val w = .33f * line.length / 45f
                    mesh.box(x - .16f + w / 2, y + .21f - .034f * j, .008f - index * .022f, w, .008f, .003f)
                }
                val preview = sample.ifBlank { "No text layer on this page." }
                Piece("$category · $role ${index + 1}", mesh, preview)
            }
            return build(
                "Paper map",
                "Proposed roles by heading. Claims above, evidence below. Pinch for text.",
                sections,
            )
        }
    }
}
