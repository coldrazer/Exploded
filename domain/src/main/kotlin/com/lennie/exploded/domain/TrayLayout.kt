package com.lennie.exploded.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class TrayLayout(
    val subject: String,
    val yaw: Float,
    val pitch: Float,
    val loose: List<PartPose>,
    val seats: Set<String>,
    val shelf: Set<String>,
) {
    fun encode() = Json.encodeToString(serializer(), this)
    companion object {
        fun read(data: String?, spec: SceneSpec): TrayLayout? {
            val ids = spec.parts.map { it.id }.toSet()
            if (data == null || data.length > 100000) return null
            return runCatching { Json.decodeFromString(serializer(), data) }.getOrNull()?.takeIf { layout ->
                val removed = layout.loose.map { it.partId }.toSet()
                layout.subject == spec.id && layout.yaw.isFinite() && layout.pitch.isFinite() &&
                    removed.size == layout.loose.size && ids.containsAll(removed + layout.seats) &&
                    removed.containsAll(layout.shelf) && layout.seats.intersect(removed).isEmpty() &&
                    layout.loose.all {
                        val q = it.rotation
                        it.position.maxAbs() < 100 && (q.x * q.x + q.y * q.y + q.z * q.z + q.w * q.w) in .99f..1.01f
                    }
            }
        }
    }
}
