package com.lennie.exploded.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import com.lennie.exploded.domain.BayPier.Surface
import com.lennie.exploded.domain.Vec3
import com.pico.spatial.core.math.Vector2
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

internal fun Surface.sample(p: Vec3, normal: Vec3): Vector2 {
    if (this == Surface.TIMBER) return Vector2(.5f + p.x / 10.4f, .5f - p.z / 8.7f)
    if (this == Surface.STONE) {
        val horizontal = if (abs(normal.x) > .5f) p.z else p.x
        val vertical = if (abs(normal.y) > .5f) p.z else p.y
        val band = when {
            normal.y > .5f -> 2
            normal.z < -.5f || normal.x > .5f -> 1
            else -> 0
        }
        return Vector2(.5f + horizontal / 10.5f, (band + .5f + vertical / 9f) / 3f)
    }
    val sun = (.43f * normal.x + .4f * normal.y - .84f * normal.z).coerceAtLeast(0f)
    val shine = if (this == Surface.SILVER || this == Surface.STEEL) {
        (.18f - abs(normal.y - .2f)).coerceAtLeast(0f) * 2f
    } else {
        0f
    }
    val light = if (this == Surface.LIGHT) .78f else .39f + .2f * normal.y + .42f * sun + shine
    val grain = .5f + .09f * (p.x + p.z) + .07f * p.y
    return Vector2(light.coerceIn(.05f, .99f), grain.coerceIn(.01f, .99f))
}

internal fun Surface.texture(): Bitmap {
    if (this == Surface.TIMBER) return pierDeck()
    val base = Color.parseColor(color)
    if (this == Surface.STONE) {
        val random = Random(57)
        val colors = intArrayOf(0x82716a, 0xb99377, 0xe2ba93)
        val pixels = IntArray(1536 * 1536) { i ->
            val noise = random.nextInt(-19, 20) + random.nextInt(-9, 10)
            0xff000000.toInt() or (colors[2 - i / (1536 * 512)] + noise * 0x010101)
        }
        return Bitmap.createBitmap(pixels, 1536, 1536, Bitmap.Config.ARGB_8888)
    }
    val map = Bitmap.createBitmap(256, 1, Bitmap.Config.ARGB_8888)
    for (x in 0..255) {
        val gain = x / 175f
        fun channel(c: Int, tint: Float) = (c * gain + (gain - .65f) * tint).toInt().coerceIn(0, 255)
        val r = channel(Color.red(base), 55f)
        val g = channel(Color.green(base), 6f)
        val b = channel(Color.blue(base), -42f)
        map.setPixel(x, 0, Color.rgb(r, g, b))
    }
    return map
}

private fun pierDeck(): Bitmap {
    val map = Bitmap.createBitmap(1536, 1280, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(map)
    val pen = Paint(Paint.ANTI_ALIAS_FLAG)
    val random = Random(77)
    canvas.drawColor(0xff402e27.toInt())
    for (j in 0 until 64) {
        val y = j * 20f
        for (i in -1..4) {
            val x = i * 384f + (j * 131 % 384)
            val k = random.nextInt(-13, 14)
            pen.color = Color.rgb(171 + k, 124 + k, 91 + k)
            canvas.drawRect(x, y, x + 382f, y + 19f, pen)
            repeat(42) {
                pen.color = if (random.nextBoolean()) 0x22412319 else 0x22ffe8af
                val a = x + random.nextFloat() * 330
                val b = y + random.nextFloat() * 19
                canvas.drawLine(a, b, a + random.nextFloat() * 52, b + sin(a), pen)
            }
            pen.color = 0x88413127.toInt()
            for (v in listOf(4f, 15f)) canvas.drawCircle(x + 5f, y + v, 1.4f, pen)
        }
    }
    canvas.translate(768f, 640f)
    canvas.scale(1536 / 10.4f, 1280 / 8.7f)
    canvas.save()
    canvas.rotate(24f)
    canvas.scale(1f, 4f)
    pen.shader = RadialGradient(0f, -.8f, 2.4f, 0xafffbe64.toInt(), 0x00383648, Shader.TileMode.CLAMP)
    canvas.drawPaint(pen)
    canvas.restore()
    pen.shader = null
    pen.color = 0x81332432.toInt()
    fun shadow(x: Float, z: Float, width: Float, length: Float) {
        canvas.save()
        canvas.translate(x, z)
        canvas.skew(-.44f, 0f)
        canvas.drawRect(-width / 2, 0f, width / 2, length, pen)
        canvas.restore()
    }
    shadow(0f, .48f, 2.75f, 2.8f)
    shadow(3.18f, -2.45f, .2f, 3.5f)
    shadow(3.18f - 1.54f, 1.05f, .48f, .46f)
    for (i in -3..3) shadow(i * 1.7f, -4.25f, .11f, 3.1f)
    canvas.drawRect(-5.2f, -1.19f, 3.79f, -1.1f, pen)
    for (i in 1..6) {
        val z = -4.25f + i * .43f
        canvas.drawRect(-5.2f, z, 5.1f - i * .19f, z + .016f, pen)
    }
    for (s in listOf(-1f, 1f)) {
        shadow(s * 4.21f, s * 1.63f - 1.5f, 1.46f, 4.3f)
    }
    return map
}
