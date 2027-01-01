package com.lennie.exploded.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import com.lennie.exploded.domain.Library.Surface
import com.lennie.exploded.domain.Vec3
import com.pico.spatial.core.math.Vector2
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

internal fun Surface.sample(p: Vec3, n: Vec3): Vector2 {
    val along = p.x * n.z - p.z * n.x
    when (this) {
        Surface.FLOOR -> return Vector2(.5f + p.x / 13.5f, .5f - p.z / 13.5f)
        Surface.TOP -> return Vector2(.5f + p.x / 2.89f, .5f - p.z / 2.89f)
        Surface.SPINES -> {
            val y = if (p.y > 3.64f) p.y - 3.65f else p.y
            return Vector2(.5f + along / 2.16f, ((y - .298f) / 3.16f).coerceIn(.002f, .998f))
        }
        Surface.WINDOW -> return Vector2(.5f + along * .49f, (p.y % 3.65f) / 3.49f)
        Surface.LIGHT -> return Vector2(.9f, .5f)
        else -> Unit
    }
    val sun = (-.62f * n.x + .76f * n.y + .32f * n.z).coerceAtLeast(0f)
    val rim = (.79f * n.x + .24f * n.y - .56f * n.z).coerceAtLeast(0f)
    val glint = if (this == Surface.BRASS || this == Surface.GLASS) .38f * abs(cos(n.x * 6.1f)) else 0f
    val bounce = .09f * sin(3.5f * p.x + p.z) + .07f * cos(p.y * 4.6f)
    val light = .6f + .55f * sun + .37f * rim + bounce + glint
    return Vector2((light * .63f).coerceIn(.05f, .99f), .5f)
}

internal fun Surface.texture(): Bitmap {
    when (this) {
        Surface.SPINES -> return bindings()
        Surface.WINDOW -> return courtyard()
        Surface.FLOOR -> return parquet()
        Surface.TOP -> return oakTop()
        else -> Unit
    }
    val base = Color.parseColor(color)
    val bitmap = Bitmap.createBitmap(256, 1, Bitmap.Config.ARGB_8888)
    for (x in 0..255) {
        val gain = x / 176f
        fun lit(c: Int, tint: Int) = (c * gain + (gain - .72f) * tint).toInt().coerceIn(0, 255)
        val red = lit(Color.red(base), 32)
        val green = lit(Color.green(base), 14)
        val blue = lit(Color.blue(base), 6)
        bitmap.setPixel(x, 0, Color.rgb(red, green, blue))
    }
    return bitmap
}

private fun bindings(): Bitmap {
    val map = Bitmap.createBitmap(960, 1280, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(map)
    val rng = Random(1910)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val dyes = listOf("#804333", "#354858", "#6F452A", "#38716A", "#5A3632", "#46453E", "#AD8152", "#563C46")
    canvas.drawColor(0xff291f1b.toInt())
    for (j in 1..8) {
        for (i in 0..23) {
            val x = i * 40f
            val y = j * 160f
            val dye = Color.parseColor(dyes.random(rng))
            paint.shader = LinearGradient(
                x, 0f, x + 40f, 0f,
                intArrayOf(0xff201b1b.toInt(), dye, dye, 0xff271819.toInt()),
                floatArrayOf(0f, .19f, .68f, 1f), Shader.TileMode.CLAMP,
            )
            canvas.drawRect(x, y - 156, x + 40, y, paint)
            paint.shader = null
            paint.color = 0x35ffffff
            canvas.drawRect(x + 7, y - 141, x + 10, y, paint)
            paint.color = 0x660f0907
            canvas.drawRect(x + 4, y - 94, x + 36, y - 57, paint)
            paint.color = 0xffd3ad70.toInt()
            for (k in listOf(6, 13, 57, 94, 104)) canvas.drawRect(x + 4, y - k, x + 36, y - k + 1.8f, paint)
            repeat(rng.nextInt(2, 5)) {
                val w = rng.nextInt(6, 14)
                canvas.drawRect(x + 20 - w, y - 85 + it * 6, x + 20 + w, y - 83 + it * 6, paint)
            }
            canvas.drawCircle(x + 20, y - 34, rng.nextFloat() * 4 + 2, paint)
        }
    }
    return map
}

private fun courtyard(): Bitmap {
    val map = Bitmap.createBitmap(512, 896, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(map)
    val rng = Random(46)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.shader = LinearGradient(0f, 0f, 0f, 896f, 0xffc1e1f3.toInt(), 0xfffffad4.toInt(), Shader.TileMode.CLAMP)
    canvas.drawPaint(paint)
    paint.shader = null
    val leaves = intArrayOf(0xff82904a.toInt(), 0xffaabd66.toInt(), 0xff547345.toInt(), 0xffdde68a.toInt())
    repeat(16) {
        val x = rng.nextFloat() * 650 - 65
        val y = rng.nextFloat() * 680 + 152
        paint.color = 0x99816848.toInt()
        paint.strokeWidth = rng.nextFloat() * 16 + 3
        canvas.drawLine(x, 930f, x + 35, y, paint)
        repeat(750) {
            val u = (rng.nextFloat() + rng.nextFloat() - 1f) * 180f
            val v = (rng.nextFloat() + rng.nextFloat() - 1f) * 190f
            paint.color = leaves.random(rng)
            paint.alpha = rng.nextInt(85, 214)
            canvas.drawCircle(x + u, y + v, rng.nextFloat() * 8 + 1, paint)
        }
    }
    canvas.drawColor(0x48fff6c7)
    return map
}

private fun oakTop(): Bitmap {
    val map = Bitmap.createBitmap(1024, 1024, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(map)
    val rng = Random(21)
    val pen = Paint(Paint.ANTI_ALIAS_FLAG)
    canvas.drawColor(0xffa46236.toInt())
    repeat(4400) {
        val y = rng.nextFloat() * 1024f
        val x = rng.nextFloat() * 1200 - 200
        pen.color = if (rng.nextBoolean()) 0x28ffe7a9 else 0x383f160a
        canvas.drawLine(x, y, x + rng.nextFloat() * 380, y + sin(y * .034f) * 3f, pen)
    }
    pen.style = Paint.Style.STROKE
    for (r in listOf(470f, 479f, 500f)) {
        pen.strokeWidth = 3f
        pen.color = 0xff663416.toInt()
        canvas.drawCircle(512f, 512f, r, pen)
        pen.color = 0xffebbc72.toInt()
        canvas.drawCircle(512f, 512f, r + 3f, pen)
    }
    pen.shader = RadialGradient(869f, 379f, 360f, 0xafffeaa8.toInt(), 0x00ffdf91, Shader.TileMode.CLAMP)
    canvas.drawPaint(pen)
    pen.shader = RadialGradient(465f, 542f, 284f, 0xa6301609.toInt(), 0x00301609, Shader.TileMode.CLAMP)
    canvas.drawPaint(pen)
    return map
}

private fun parquet(): Bitmap {
    val map = Bitmap.createBitmap(1536, 1536, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(map)
    val rng = Random(13)
    val pen = Paint(Paint.ANTI_ALIAS_FLAG)
    canvas.drawColor(0xff67452f.toInt())
    for (i in 0..76) {
        for (j in -1..8) {
            val x = j * 192f + (i * 87 % 192)
            val y = i * 20f
            val v = rng.nextInt(-16, 16)
            pen.color = Color.rgb(162 + v, 113 + v, 79 + v)
            canvas.drawRect(x, y, x + 191, y + 19, pen)
            repeat(17) {
                val a = x + rng.nextFloat() * 149
                val b = y + rng.nextFloat() * 19
                pen.color = 0x24ffd393
                canvas.drawLine(a, b, a + 41, b + 1, pen)
            }
        }
    }
    canvas.translate(768f, 768f)
    for (i in listOf(2, 3, 6, 7, 10, 11, 14, 15)) {
        canvas.save()
        canvas.rotate(i * 22.5f)
        canvas.skew(-.28f, 0f)
        pen.shader = LinearGradient(0f, -675f, 0f, -275f, 0xc8fff6c5.toInt(), 0x14fff6c5, Shader.TileMode.CLAMP)
        for (j in -2..1) {
            for (k in 0..4) {
                canvas.drawRect(j * 49f + 174, k * 72f - 665, j * 49f + 217, k * 72f - 602, pen)
            }
        }
        canvas.restore()
    }
    pen.shader = null
    fun shadow(x: Float, z: Float, radius: Float) {
        pen.shader = RadialGradient(x, z, radius, 0xd029170f.toInt(), 0x0029170f, Shader.TileMode.CLAMP)
        canvas.drawCircle(x, z, radius, pen)
    }
    for (i in listOf(3, 7, 11, 13)) {
        canvas.save()
        canvas.rotate(i * 22.5f)
        shadow(0f, -577f, 114f)
        for (side in listOf(-1f, 1f)) shadow(side * 105f, -577f, 64f)
        canvas.restore()
    }
    pen.shader = null
    val dye = intArrayOf(0xff613526.toInt(), 0xffd2aa73.toInt(), 0xff30434a.toInt(), 0xff9b5138.toInt())
    for ((i, radius) in listOf(291, 287, 284, 276, 255, 252, 248, 238).withIndex()) {
        pen.color = dye[i % 4]
        canvas.drawCircle(0f, 0f, radius.toFloat(), pen)
    }
    repeat(96) {
        canvas.rotate(3.75f)
        pen.color = dye[1]
        canvas.drawOval(-5f, 256f, 5f, 275f, pen)
        pen.color = dye[2]
        canvas.drawCircle(0f, 265f, 3.5f, pen)
        for (j in 0..2) {
            pen.color = dye[j]
            canvas.drawOval(-6f + j, 152f + j * 4, 6f - j, 234f - j * 4, pen)
        }
    }
    pen.shader = RadialGradient(0f, 0f, 229f, 0xee24130c.toInt(), 0x0024130c, Shader.TileMode.CLAMP)
    canvas.drawPaint(pen)
    for (i in 0..3) {
        canvas.rotate(90f)
        shadow(129f, 129f, 72f)
    }
    return map
}
