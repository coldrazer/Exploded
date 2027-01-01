package com.lennie.exploded.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import com.lennie.exploded.domain.Hangar.Surface
import com.lennie.exploded.domain.Vec3
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Vector2
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

internal fun roomMaterial(texture: Bitmap) = UnlitMaterial.create(BlendingMode.OPAQUE).apply {
    setCullingMode(MaterialCullingMode.NONE)
    setApplyToneMapping(false)
    setBaseColorTexture(TextureResource.create(texture))
}

internal fun Surface.sample(p: Vec3, normal: Vec3): Vector2 {
    if (this == Surface.DECK) return Vector2(.5f + p.x / 32f, .5f - (p.z + 7.5f) / 40f)
    if (this == Surface.RIB || this == Surface.ROOF) {
        val across = if (abs(p.x) > 14.8f && this != Surface.ROOF && abs(normal.x) > .5f) p.z else p.x
        return Vector2(.5f + (across + 7f) / 48f, (p.y / 12f).coerceIn(0f, 1f))
    }
    if (this == Surface.GLASS) return Vector2(.5f + p.z / 60f, (p.y / 7f).coerceAtMost(.99f))
    if (this == Surface.LAMP) return Vector2(.96f, .5f)
    val n = if (this == Surface.PAINT && p.z < -3f && p.x in 3.79f..7.11f && p.y in 1.35f..4.69f) {
        Vec3(p.x - 5.45f, p.y - 3.02f, (p.z + 5.8f).coerceAtLeast(0f) * .59f).normalized()
    } else {
        normal
    }
    val key = (-.56f * n.x + .72f * n.y + .39f * n.z).coerceAtLeast(0f)
    val rim = (.72f * n.x + .28f * n.y - .6f * n.z).coerceAtLeast(0f)
    val specular = (1f - abs(n.y - .24f) * 9f).coerceAtLeast(0f)
    val pool = .06f * cos(.7f * p.z) + .04f * sin(.88f * p.x)
    val gain = .54f + .49f * key + .32f * rim + .24f * specular + pool
    return Vector2((gain * .66f).coerceIn(.01f, .99f), .5f)
}

internal fun Surface.texture(): Bitmap {
    if (this == Surface.DECK) return concrete()
    if (this == Surface.GLASS) {
        val map = Bitmap.createBitmap(768, 256, Bitmap.Config.ARGB_8888)
        val paint = Paint()
        paint.shader = android.graphics.LinearGradient(
            0f, 0f, 0f, 256f,
            intArrayOf(0xffd8edff.toInt(), 0xffa5c6e0.toInt(), 0xfffff2d2.toInt(), 0xff678397.toInt()),
            floatArrayOf(0f, .36f, .66f, 1f), Shader.TileMode.CLAMP,
        )
        val canvas = Canvas(map)
        canvas.drawPaint(paint)
        paint.shader = null
        val random = Random(100)
        for (x in 0..767) {
            val horizon = 203f + 11f * sin(x * .048f) + 14f * cos(x * .017f) + random.nextFloat() * 9f
            paint.color = 0xff89968d.toInt()
            canvas.drawLine(x.toFloat(), horizon, x.toFloat(), 256f, paint)
            paint.color = 0xff566562.toInt()
            canvas.drawLine(x.toFloat(), horizon + random.nextFloat() * 14f + 12f, x.toFloat(), 256f, paint)
        }
        return map
    }
    val ribs = this == Surface.RIB || this == Surface.ROOF
    val width = if (ribs) 2048 else 256
    val height = if (ribs) 128 else 2
    val base = Color.parseColor(color)
    val map = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val pixels = IntArray(width * height) { i ->
        val x = i % width
        val y = (i / width).toFloat() / height
        val gain = if (ribs) {
            val groove = when (x % 8) {
                0 -> -.22f
                1 -> .17f
                else -> 0f
            }
            .85f + groove + .09f * sin(x * .039f) - .19f * cos(y * 6.28f)
        } else {
            x / 169f
        }
        fun channel(c: Int) = (c * gain + (gain - 1f).coerceAtLeast(0f) * 65).toInt().coerceAtMost(255)
        Color.rgb(channel(Color.red(base)), channel(Color.green(base)), channel(Color.blue(base)))
    }
    map.setPixels(pixels, 0, width, 0, 0, width, height)
    return map
}

/** Static light and contact shadows in floor coordinates. Each metre spans 64 texels. */
private fun concrete(): Bitmap {
    val map = Bitmap.createBitmap(2048, 2560, Bitmap.Config.ARGB_8888)
    val c = Canvas(map)
    c.drawColor(0xff928e88.toInt())
    c.translate(1024f, 1760f)
    c.scale(64f, 64f)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    fun pool(x: Float, z: Float, w: Float, d: Float, color: Long) {
        c.save()
        c.translate(x, z)
        c.scale(w, d)
        paint.shader = RadialGradient(0f, 0f, 1f, color.toInt(), color.toInt() and 0xffffff, Shader.TileMode.CLAMP)
        c.drawCircle(0f, 0f, 1f, paint)
        c.restore()
    }
    for (i in -4..2) {
        val z = i * 6f
        for (x in listOf(-10f, -3f, 3f, 10f)) pool(x, z, 1.7f, 6f, 0x67fff2da)
    }
    c.save()
    c.skew(0f, .36f)
    paint.shader = null
    paint.color = 0x77ffe5ba
    for (i in -8..4) for (j in 0..3) {
        val z = i * 3f + j * .72f
        for (k in 0..6) {
            val x = -13f + 1.6f * k
            c.drawRect(x, z, x + 1.48f, z + .65f, paint)
        }
    }
    c.restore()
    paint.color = 0xffe7a927.toInt()
    c.drawRect(5.39f, -26f, 5.5f, 12f, paint)
    c.drawRect(-12f, -8f, 12f, -7.91f, paint)
    for (i in -12..12) c.drawRect(-10f, i.toFloat(), -9.85f, i + .54f, paint)
    paint.color = 0x5544413d
    for (i in -9..5) {
        val p = i * 3f
        c.drawRect(p, -28f, p + .018f, 13f, paint)
        c.drawRect(-16f, p, 16f, p + .018f, paint)
    }
    for (x in listOf(-9f, 0f, 9f)) {
        for (z in -4..2) pool(x, z * 6f + 1.6f, .57f, 1.92f, 0x5dfff9d8)
    }
    pool(5.45f, -13f, 4.4f, 13f, 0xf7201f22)
    pool(5.45f, -5.7f, 1.1f, .7f, 0xff161518)
    pool(3.12f, -5f, 1.13f, 2.7f, 0xcd423526)
    pool(-3.27f, -1.46f, 1.1f, .61f, 0xff221817)
    pool(-3.27f, -.79f, .87f, 1.34f, 0x9fb73120)
    pool(0f, 0f, 1.44f, .97f, 0xce292321)
    pool(0f, 0f, .98f, .58f, 0x99201b17)
    for (dx in listOf(-.51f, .51f)) {
        for (dz in listOf(-.22f, .22f)) pool(-3.27f + dx, -1.46f + dz, .26f, .16f, 0xe5120f10)
        for (z in listOf(-3.61f, -6.67f)) pool(3.12f + dx, z, .32f, .24f, 0xe5120f10)
    }
    val random = Random(67)
    val row = IntArray(map.width)
    for (y in 0 until map.height) {
        map.getPixels(row, 0, row.size, 0, y, row.size, 1)
        for (x in row.indices) row[x] += random.nextInt(-8, 9) * 0x010101
        map.setPixels(row, 0, row.size, 0, y, row.size, 1)
    }
    return map
}
