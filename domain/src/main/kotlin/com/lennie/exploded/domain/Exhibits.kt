package com.lennie.exploded.domain

/** Teaching graphics are part-local meshes, so they follow rotation, assembly and hand pulls. */
object Exhibits {
    fun layers(model: String, part: Part): Map<ColorToken, PartMesh> = when (model) {
        "song" -> SongRack.layers(part)
        "golden_gate" -> SuspensionBridge.layers(part.id)
        "paper" -> ResearchPaper.layers(part.id)
        "computer" -> Desktop.layers(part.id)
        else -> {
            val size = requireNotNull(part.params.size)
            mapOf(part.colorToken to PartMesh().apply { box(0f, 0f, 0f, size[0], size[1], size[2]) })
        }
    }
}
