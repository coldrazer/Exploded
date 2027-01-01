package com.lennie.exploded.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import com.lennie.exploded.domain.RecordingStudio.Surface
import com.lennie.exploded.domain.Vec3
import com.pico.spatial.core.math.Vector2
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

internal fun Surface.sample(p: Vec3, n: Vec3): Vector2 {
    if (this == Surface.FLOOR) return Vector2((p.x + 4.9f) / 12.8f, .5f - p.z / 9.8f)
    if (this == Surface.BULB || this == Surface.AMBER || this == Surface.TEAL || this == Surface.RED) {
        return Vector2(.76f, .5f)
    }
    if (this == Surface.FABRIC && p.y >= 3.6f) return Vector2(.68f, .5f)
    val key = (.78f * n.y - .34f * n.x + .48f * n.z).coerceAtLeast(0f)
    val rim = (.52f * n.x + .48f * n.y - .7f * n.z).coerceAtLeast(0f)
    val glint = if (this == Surface.BRASS || this == Surface.ALLOY) .34f * abs(sin(6f * n.z)) else 0f
    val spots = (.5f + .5f * cos(2.94f * p.x)) * (.5f + .5f * cos((p.y - 2.84f) * 1.39f))
    val wash = when {
        p.z < -4.25f -> .75f * spots
        abs(p.x) > 4.3f || p.z > 4.25f -> {
            val along = if (abs(p.x) > 4.3f) p.z else p.x
            val overhead = (p.y - 2.7f).coerceIn(0f, 1f)
            .07f + .14f * cos(along * 2f) + .52f * overhead
        }
        else -> .08f * cos(p.x * 3f)
    }
    val intensity = .54f + .58f * key + .41f * rim + glint + wash
    return Vector2((intensity * .61f).coerceIn(.12f, .99f), .5f)
}

internal fun Surface.texture(): Bitmap {
    if (this == Surface.FLOOR) return studioFloor()
    val map = Bitmap.createBitmap(256, 1, Bitmap.Config.ARGB_8888)
    val base = Color.parseColor(color)
    for (i in 0..255) {
        val k = i / 192f
        fun channel(value: Int, warmth: Float) =
            (k * value + (k - .83f).coerceAtLeast(-.14f) * warmth).toInt().coerceIn(0, 255)
        val r = channel(Color.red(base), 57f)
        val g = channel(Color.green(base), 18f)
        val b = channel(Color.blue(base), -9f)
        map.setPixel(i, 0, Color.rgb(r, g, b))
    }
    return map
}

private fun studioFloor(): Bitmap {
    val map = Bitmap.createBitmap(1536, 1176, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(map)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val random = Random(4)
    canvas.drawColor(0xff39231b.toInt())
    for (row in 0..58) {
        for (col in -1..6) {
            val x = col * 264f + (row * 97 % 264)
            val y = row * 20f
            val k = random.nextInt(-15, 16)
            paint.color = Color.rgb(122 + k, 74 + k, 48 + k)
            canvas.drawRect(x, y, x + 263f, y + 19f, paint)
            repeat(28) {
                paint.color = if (random.nextBoolean()) 0x26864812 else 0x18ffd69a
                val a = x + random.nextFloat() * 208
                val b = y + random.nextFloat() * 19
                canvas.drawLine(a, b, a + random.nextFloat() * 53, b + sin(a), paint)
            }
        }
    }
    canvas.translate(588f, 588f)
    canvas.scale(120f, 120f)
    fun pool(x: Float, z: Float, w: Float, h: Float, color: Long) {
        canvas.save()
        canvas.translate(x, z)
        canvas.scale(w, h)
        paint.shader = RadialGradient(0f, 0f, 1f, color.toInt(), color.toInt() and 0xffffff, Shader.TileMode.CLAMP)
        canvas.drawCircle(0f, 0f, 1f, paint)
        paint.shader = null
        canvas.restore()
    }
    for (s in listOf(-1f, 1f)) {
        pool(3.09f * s, -3.6f, 1.9f, 2.4f, 0x98ffb865)
        pool(2.42f * s, 3.66f, 1.8f, 1.8f, 0xbaffb865)
        pool(1.74f * s, 0f, .89f, 1.6f, 0xe2110907)
    }
    pool(0f, 0f, 3f, 1.75f, 0xee130909)
    pool(0f, 4.2f, 2.65f, 1.25f, 0xdd160b09)
    val dyes = listOf(0xff492629, 0xffbf8859, 0xff8a3924, 0xff332832, 0xffb98a67, 0xff793227)
    dyes.forEachIndexed { index, dye ->
        val gap = index * .052f
        paint.color = dye.toInt()
        canvas.drawRect(-2.16f + gap, 1.25f + gap, 2.16f - gap, 3.7f - gap, paint)
    }
    for (i in -5..5) {
        for (j in -2..2) {
            canvas.save()
            canvas.translate(i * .33f, 2.46f + j * .35f)
            canvas.rotate(45f)
            for (k in 0..3) {
                val r = .114f - k * .028f
                paint.color = dyes[(k + 1 + abs(i + j) % 2)].toInt()
                canvas.drawRect(-r, -r, r, r, paint)
            }
            canvas.restore()
        }
    }
    return map
}
