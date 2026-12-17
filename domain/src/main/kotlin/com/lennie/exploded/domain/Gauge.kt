package com.lennie.exploded.domain

import kotlin.math.abs
import kotlin.math.acos

data class Gauge(val scene: String, val ids: List<String> = emptyList()) {
    fun pick(id: String) = copy(ids = if (ids.size == 3)listOf(id) else ids + id)
    fun line(poses: List<PartPose>): List<Vec3> {
        val points = ids.mapNotNull { id -> poses.find { it.partId == id }?.position }
        return points.zipWithNext().flatMap { (a, b) -> List(16) { Vec3.lerp(a, b, it / 15f) } }
    }
    companion object {
        fun size(part: Part): Vec3 {
            val p = part.params
            p.size?.let { return Vec3.of(it) }
            val d = 2 * (p.outerRadius ?: p.radius ?: 0f)
            val h = p.height ?: p.thickness ?: p.outerRadius?.minus(p.innerRadius ?: 0f) ?: d
            return Vec3(d, h, d)
        }
        fun angle(a: Vec3, b: Vec3, c: Vec3): Float? {
            val u = a - b
            val v = c - b
            if (u.length() < 1e-6f || v.length() < 1e-6f)return null
            val cos = u.normalized() dot v.normalized()
            return acos(cos.coerceIn(-1f, 1f)) * 180f / Math.PI.toFloat()
        }

        /** Signed box-to-box clearance projected onto the line joining the centers. */
        fun gap(a: PartPose, b: PartPose, sa: Vec3, sb: Vec3): Float {
            val delta = b.position - a.position
            fun extent(rotation: Quat4, size: Vec3): Float {
                val n = rotation.conjugate().rotate(delta.normalized())
                return .5f * (abs(n.x) * size.x + abs(n.y) * size.y + abs(n.z) * size.z)
            }
            return delta.length() - extent(a.rotation, sa) - extent(b.rotation, sb)
        }

        fun section(mesh: PartMesh, z: Float): List<Pair<Vec3, Vec3>> {
            val segments = mutableListOf<Pair<Vec3, Vec3>>()
            for (i in mesh.indices.indices step 3) {
                var hit: Vec3? = null
                for (k in 0..2) {
                    val a = mesh.vertices[mesh.indices[i + k]]
                    val b = mesh.vertices[mesh.indices[i + (k + 1) % 3]]
                    if ((a.z < z) == (b.z < z))continue
                    val point = Vec3.lerp(a, b, (z - a.z) / (b.z - a.z))
                    if (hit == null)hit = point else segments.add(hit to point)
                }
            }
            return segments
        }
    }
}
