package com.lennie.exploded.domain

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Static environment geometry in metres, grouped by surface for GPU upload. */
abstract class RoomGeometry<F : Enum<F>> {
    val batches = linkedMapOf<F, PartMesh>()
    protected val up = Vec3(0f, 1f, 0f)
    protected val right = Vec3(1f, 0f, 0f)
    protected val front = Vec3(0f, 0f, 1f)
    protected val turn = (PI * 2).toFloat()

    protected fun mesh(f: F) = batches.getOrPut(f) { PartMesh() }

    protected fun block(f: F, p: Vec3, x: Vec3, y: Vec3, z: Vec3) {
        fun faces(a: Vec3, b: Vec3, c: Vec3) {
            val q = p + c * .5f
            val u = a * .5f
            val v = b * .5f
            mesh(f).quad(q - u - v, q + u - v, q + u + v, q - u + v)
            val r = p - c * .5f
            mesh(f).quad(r - u - v, r - u + v, r + u + v, r + u - v)
        }
        faces(x, y, z)
        faces(y, z, x)
        faces(z, x, y)
    }

    protected fun box(f: F, x: Float, y: Float, z: Float, w: Float, h: Float, d: Float) =
        block(f, Vec3(x, y, z), right * w, up * h, front * d)

    protected fun radial(angle: Float) = Vec3(sin(angle), 0f, cos(angle))

    protected fun ring(f: F, radius: Float, height: Float, outer: Float, top: Float) {
        for (i in 0 until 96) {
            val a = radial(turn * i / 96)
            val b = radial(turn * (i + 1) / 96)
            mesh(f).quad(a * outer + up * top, b * outer + up * top, b * radius + up * height, a * radius + up * height)
        }
    }

    protected fun tube(f: F, a: Vec3, b: Vec3, r: Float, end: Float = r, sides: Int = 16) {
        val axis = (b - a).normalized()
        val u = (axis cross if (abs(axis.y) > .9f) right else up).normalized()
        val v = axis cross u
        fun offset(i: Int) = u * cos(turn * i / sides) + v * sin(turn * i / sides)
        for (i in 0 until sides) {
            val p = offset(i)
            val q = offset(i + 1)
            mesh(f).apply {
                quad(a + p * r, a + q * r, b + q * end, b + p * end)
                quad(a, a + q * r, a + p * r, a)
                quad(b, b + p * end, b + q * end, b)
            }
        }
    }
}
