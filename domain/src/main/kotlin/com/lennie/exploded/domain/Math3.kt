package com.lennie.exploded.domain

import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Minimal immutable 3-vector; the app converts to the SDK's Vector3 at the edge. */
@kotlinx.serialization.Serializable
data class Vec3(val x: Float, val y: Float, val z: Float) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(s: Float) = Vec3(x * s, y * s, z * s)
    fun length(): Float = sqrt(x * x + y * y + z * z)

    fun normalized(): Vec3 {
        val len = length()
        return if (len < 1e-9f) ZERO else Vec3(x / len, y / len, z / len)
    }

    fun maxAbs(): Float = maxOf(kotlin.math.abs(x), kotlin.math.abs(y), kotlin.math.abs(z))

    infix fun dot(o: Vec3): Float = x * o.x + y * o.y + z * o.z

    infix fun cross(o: Vec3) = Vec3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)

    companion object {
        val ZERO = Vec3(0f, 0f, 0f)
        fun of(values: List<Float>): Vec3 {
            require(values.size == 3) { "expected 3 components, got ${values.size}" }
            return Vec3(values[0], values[1], values[2])
        }
        fun lerp(a: Vec3, b: Vec3, t: Float) = a + (b - a) * t
    }
}

/** Unit quaternion (x, y, z, w), same component order as the SDK's Quat constructor. */
@kotlinx.serialization.Serializable
data class Quat4(val x: Float, val y: Float, val z: Float, val w: Float) {

    operator fun times(o: Quat4) = Quat4(
        w * o.x + x * o.w + y * o.z - z * o.y,
        w * o.y - x * o.z + y * o.w + z * o.x,
        w * o.z + x * o.y - y * o.x + z * o.w,
        w * o.w - x * o.x - y * o.y - z * o.z,
    )

    fun rotate(v: Vec3): Vec3 {
        // v' = q * v * q^-1, expanded.
        val ux = x
        val uy = y
        val uz = z
        val dotUV = ux * v.x + uy * v.y + uz * v.z
        val dotUU = ux * ux + uy * uy + uz * uz
        val crossX = uy * v.z - uz * v.y
        val crossY = uz * v.x - ux * v.z
        val crossZ = ux * v.y - uy * v.x
        return Vec3(
            2f * dotUV * ux + (w * w - dotUU) * v.x + 2f * w * crossX,
            2f * dotUV * uy + (w * w - dotUU) * v.y + 2f * w * crossY,
            2f * dotUV * uz + (w * w - dotUU) * v.z + 2f * w * crossZ,
        )
    }

    fun conjugate() = Quat4(-x, -y, -z, w)

    companion object {
        val IDENTITY = Quat4(0f, 0f, 0f, 1f)

        /** Shortest rotation taking direction [from] onto direction [to]. */
        fun fromTo(from: Vec3, to: Vec3): Quat4 {
            val a = from.normalized()
            val b = to.normalized()
            if (a == Vec3.ZERO || b == Vec3.ZERO) return IDENTITY
            val d = a dot b
            if (d > 0.999999f) return IDENTITY
            if (d < -0.999999f) {
                // Opposite: rotate 180 degrees about any axis perpendicular to a.
                var axis = Vec3(1f, 0f, 0f) cross a
                if (axis.length() < 1e-6f) axis = Vec3(0f, 1f, 0f) cross a
                return axisAngle(axis, Math.PI.toFloat())
            }
            val c = a cross b
            val q = Quat4(c.x, c.y, c.z, 1f + d)
            val n = kotlin.math.sqrt(q.x * q.x + q.y * q.y + q.z * q.z + q.w * q.w)
            return Quat4(q.x / n, q.y / n, q.z / n, q.w / n)
        }

        fun axisAngle(axis: Vec3, radians: Float): Quat4 {
            val n = axis.normalized()
            val h = radians / 2f
            val s = sin(h)
            return Quat4(n.x * s, n.y * s, n.z * s, cos(h))
        }

        /** Rotation about X, then Y, then Z (extrinsic), from degrees: q = qz * qy * qx. */
        fun fromEulerDegrees(xDeg: Float, yDeg: Float, zDeg: Float): Quat4 {
            val toRad = (Math.PI / 180.0).toFloat()
            val qx = axisAngle(Vec3(1f, 0f, 0f), xDeg * toRad)
            val qy = axisAngle(Vec3(0f, 1f, 0f), yDeg * toRad)
            val qz = axisAngle(Vec3(0f, 0f, 1f), zDeg * toRad)
            return qz * qy * qx
        }

        fun fromEulerDegrees(values: List<Float>): Quat4 = fromEulerDegrees(values[0], values[1], values[2])
    }
}
