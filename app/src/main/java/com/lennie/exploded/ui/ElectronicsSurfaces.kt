package com.lennie.exploded.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import com.lennie.exploded.domain.ElectronicsLab.Surface
import com.lennie.exploded.domain.Vec3
import com.pico.spatial.core.math.Vector2
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

internal fun Surface.sample(p: Vec3, n: Vec3): Vector2 {
    when (this) {
        Surface.CONCRETE -> return Vector2(.5f + p.x / 12, .5f - p.z / 12)
        Surface.WALL -> return Vector2(.5f + (if (abs(n.x) > .5f) p.z else p.x) / 12, (p.y / 4).coerceIn(0f, 1f))
        Surface.WINDOW -> return Vector2(.5f + (p.z - 1.15f) / 6, p.y / 3.6f)
        Surface.MAT -> return Vector2(.5f + p.x / 3, .5f - p.z / 1.32f)
        Surface.LIGHT, Surface.CYAN, Surface.VIOLET, Surface.AMBER -> return Vector2(.82f, .5f)
        else -> Unit
    }
    val key = (.78f * n.y + .39f * n.z - .49f * n.x).coerceAtLeast(0f)
    val edge = (.62f * n.x - .76f * n.z + .3f * n.y).coerceAtLeast(0f)
    val highlight = .28f * (1f - abs(n.y - .42f) * 6).coerceAtLeast(0f)
    val bounce = .11f * sin(2.4f * p.x) + .05f * cos(p.y * 8)
    val intensity = (.44f + key * .71f + edge * .46f + bounce + highlight).coerceIn(.19f, 1.55f)
    return Vector2(intensity * .6f, (.5f + p.x * .083f).coerceIn(.01f, .99f))
}

private fun Canvas.pool(x: Float, y: Float, w: Float, h: Float, color: Long) {
    save()
    translate(x, y)
    scale(w, h)
    val paint = Paint()
    paint.shader = RadialGradient(0f, 0f, 1f, color.toInt(), color.toInt() and 0xffffff, Shader.TileMode.CLAMP)
    drawCircle(0f, 0f, 1f, paint)
    restore()
}

private fun Bitmap.grain(amount: Int) {
    val random = Random(71)
    val row = IntArray(width)
    for (y in 0 until height) {
        getPixels(row, 0, width, 0, y, width, 1)
        for (i in row.indices) {
            val px = row[i]
            val shift = random.nextInt(-amount, amount + 1)
            row[i] = Color.rgb(
                (Color.red(px) + shift).coerceIn(0, 255),
                (Color.green(px) + shift).coerceIn(0, 255),
                (Color.blue(px) + shift).coerceIn(0, 255),
            )
        }
        setPixels(row, 0, width, 0, y, width, 1)
    }
}

private fun electronicsFloor(): Bitmap {
    val floor = Bitmap.createBitmap(1536, 1536, Bitmap.Config.ARGB_8888)
    with(Canvas(floor)) {
        drawColor(0xff605e66.toInt())
        translate(768f, 768f)
        scale(128f, 128f)
        pool(-4.9f, .1f, 4.5f, 5.4f, 0xd4cee6ff)
        pool(.1f, .15f, 4.8f, 4.7f, 0x89ffe6cc)
        for (s in listOf(-1f, 1f)) {
            val glow = if (s < 0) 0xcb32d9ff else 0xcaab50ff
            pool(s * 4.1f, -3.18f, 2.22f, 2.08f, 0xf5060c1c)
            pool(s * 4.29f, -.91f, 1.69f, 3.41f, glow)
            for (k in -1..1) pool(s * (3.84f + k * .62f), -1.86f + .37f * k, .162f, 1.99f, glow)
            pool(s * 1.71f, 0f, .39f, 3.36f, 0x82fff4d9)
            pool(s * 4.62f, 3.82f, .83f, .77f, 0xcd080912)
            pool(.1f, s * 4.46f, 4.47f, 1.15f, 0xc2131020)
        }
        pool(-4.54f, .62f, 1.48f, 2.52f, 0xef0e1421)
        pool(-3.53f, .77f, .75f, .84f, 0xf8261520)
        pool(0f, 0f, 2.36f, 1.39f, 0xff101017)
        pool(0f, 0f, 2.02f, 1.03f, 0xff13121a)
        val line = Paint().apply { color = 0x3a100f15 }
        for (i in -4..4) {
            val x = i * 1.5f
            drawRect(x, -6f, x + .009f, 6f, line)
            drawRect(-6f, x, 6f, x + .009f, line)
        }
    }
    floor.grain(6)
    return floor
}

internal fun Surface.texture(): Bitmap {
    if (this == Surface.CONCRETE) return electronicsFloor()
    if (this == Surface.MAT) {
        val mat = Bitmap.createBitmap(1024, 512, Bitmap.Config.ARGB_8888)
        with(Canvas(mat)) {
            drawColor(0xff3b383a.toInt())
            pool(845f, 188f, 210f, 235f, 0xa8ffce87)
            pool(512f, 256f, 254f, 165f, 0xff070710)
            pool(183f, 310f, 134f, 132f, 0xec151422)
            pool(912f, 286f, 124f, 87f, 0xdc140f11)
        }
        mat.grain(9)
        return mat
    }
    if (this == Surface.WALL || this == Surface.WINDOW) {
        val map = Bitmap.createBitmap(1024, 512, Bitmap.Config.ARGB_8888)
        with(Canvas(map)) {
            if (this@texture == Surface.WALL) {
                drawColor(0xff575460.toInt())
                pool(512f, 286f, 438f, 262f, 0xd1cdbca9)
                for (j in -2..2) pool(512f + 104f * j, 163f, 74f, 151f, 0xe8ffd18c)
                pool(157f, 293f, 135f, 205f, 0x9936c2ff)
                pool(867f, 293f, 135f, 205f, 0x99aa64ff)
            } else {
                drawColor(0xffbad9ee.toInt())
                pool(400f, 340f, 870f, 316f, 0xfffff5cc)
                val random = Random(39)
                val paint = Paint()
                repeat(42) { i ->
                    val y = random.nextInt(160, 340).toFloat()
                    val x = i * 26f
                    paint.color = if (i % 3 == 0) 0xff91aabb.toInt() else 0xffa6bdc9.toInt()
                    drawRect(x, y, x + 29f, 512f, paint)
                    paint.color = 0x66f1ebda
                    repeat(13) { j -> drawRect(x + 5f, y + 9 + j * 18, x + 20f, y + 14 + j * 18, paint) }
                }
            }
        }
        map.grain(3)
        return map
    }
    val base = Color.parseColor(hex)
    val map = Bitmap.createBitmap(256, 64, Bitmap.Config.ARGB_8888)
    val pixels = IntArray(256 * 64) { i ->
        val gain = (i % 256) / 154f
        val side = i / 256 / 63f
        val spec = (gain - 1f).coerceAtLeast(0f) * 45f
        val spill = if (this == Surface.BLACK || this == Surface.CASE || this == Surface.METAL) 1f else 0f
        fun channel(c: Int, tint: Float) = (c * gain + spec + tint * spill).toInt().coerceAtMost(255)
        Color.rgb(
            channel(Color.red(base), 24 * side * side),
            channel(Color.green(base), 24 * (1 - side) * (1 - side)),
            channel(Color.blue(base), 37 * abs(side - .5f)),
        )
    }
    map.setPixels(pixels, 0, 256, 0, 0, 256, 64)
    return map
}
