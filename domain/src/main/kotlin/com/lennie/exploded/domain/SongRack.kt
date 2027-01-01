package com.lennie.exploded.domain

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** A row follows one synthesized stem from its clock to its contribution to stereo playback. */
object SongRack {
    fun track(id: String) = id.substringBefore('_')
    fun solo(id: String?) = Afterglow.pattern.keys.indexOf(id?.let(::track)).takeIf { it >= 0 }
    fun padX(slot: Int) = (slot - 7.5f) * .012f

    fun layers(part: Part): Map<ColorToken, PartMesh> = Piece().run {
        val id = track(part.id)
        val stage = part.id.substringAfter('_', "")
        val width = (requireNotNull(part.params.size)[0] * 1000).roundToInt()
        val led = layers.getOrPut(part.colorToken) { PartMesh() }
        case(width, led)
        when (stage) {
            "" -> pattern(id, led)
            "source" -> scope(id, led, false)
            "env" -> scope(id, led, true)
            "mix" -> mixer(led)
            "out" -> speaker(led)
            else -> error("Unknown module ${part.id}")
        }
        layers.values.forEach { m -> m.vertices.replaceAll { it * .001f } }
        layers.filterValues { it.indices.isNotEmpty() }
    }

    private fun Piece.case(width: Int, led: PartMesh) {
        black.slab(0, 0, -9, width - 5, 108, 56)
        iron.slab(0, 0, 17, width, 114, 7)
        black.slab(0, 0, 21, width - 5, 108, 3)
        for (s in listOf(-1, 1)) {
            val x = s * (width / 2 - 7)
            steel.slab(0, 55 * s, 19, width - 3, 2, 5)
            for (y in listOf(-47, 47)) {
                steel.pipe(v(x, y, 22), v(x, y, 25), 3, n = 8)
                black.slab(x, y, 25, 4, 1, 1, .6f)
            }
            repeat(6) { iron.slab(x, 0, -30 + it * 8, 13, 110, 2) }
            for (y in listOf(-25, 25)) {
                val wall = s * (width / 2 - 3)
                steel.pipe(v(wall, y, -10), v(wall + s * 3, y, -10), 9, 4, 12)
            }
            steel.pipe(v(20 * s, 0, -39), v(20 * s, 0, -36), 10, 6, 16)
        }
        led.slab(0, -52, 23, width - 28, 2, 2)
        repeat(9) { iron.slab((it - 4) * 9, 29, -37, 5, 20, 2) }
    }

    // Three by five LED lettering remains legible on the mesh when a module is pulled out.
    private val type = mapOf(
        'K' to "55655", 'I' to "72227", 'C' to "74447", 'H' to "55755", 'A' to "25755",
        'T' to "72222", 'B' to "65656", 'S' to "74317", 'L' to "44447", 'E' to "74647", 'D' to "65556",
    )

    private fun Piece.pattern(id: String, led: PartMesh) {
        id.uppercase().forEachIndexed { index, c ->
            type.getValue(c).forEachIndexed { row, mask ->
                for (col in 0..2) {
                    if (mask.digitToInt() and (4 shr col) != 0) {
                        led.slab(-92 + 19 * index + col * 4.5, 38 - 4.5 * row, 24, 4.4, 4.4, 2)
                    }
                }
            }
        }
        val hits = Afterglow.pattern.getValue(id)
        repeat(16) { i ->
            val x = padX(i) * 1000
            val active = i in hits
            iron.slab(x, -13, 24, 10.5, 40, 4)
            (if (active) led else steel).slab(x, -13, 28, 9, if (active) 37 else 10, if (active) 10 else 5)
            if (active) white.slab(x, 2, 33, 7, 2, 1)
            if (i % 4 == 0) steel.slab(x + 18, -40, 24, 40, 2, 2)
        }
        repeat(4) { i -> led.slab(15 + 10 * i, 28, 24, 6, 6 + i * 4, 2) }
        knob(79, 29, 15, led, .65f)
    }

    private fun Piece.knob(x: Int, y: Int, r: Int, led: PartMesh, angle: Float) {
        val p = v(x, y, 0)
        steel.pipe(p + axial * 23f, p + axial * 29f, r, n = 32)
        iron.pipe(p + axial * 29f, p + axial * 36f, r - 2, n = 32)
        repeat(13) {
            val a = TURN * (it - 6) / 16 + TURN / 4
            val tick = p + polar(r + 3, a)
            white.slab(tick.x, tick.y, 24, 3, 1, 1, a)
        }
        led.pipe(p + axial * 36f, p + polar(r - 2, angle, 36), 1.8, n = 6)
    }

    private fun Piece.scope(id: String, led: PartMesh, envelope: Boolean) {
        val w = if (envelope) 58 else 68
        iron.slab(0, 10, 23, 2 * w + 6, 68, 3)
        black.slab(0, 10, 25, 2 * w, 64, 2)
        repeat(9) { iron.slab((it - 4) * w / 4, 10, 26, 1, 62, 1) }
        repeat(5) { iron.slab(0, 10 + (it - 2) * 15, 26, 2 * w, 1, 1) }
        val noise = Random(96)
        var previous = 0.0
        fun sample(i: Int): Vec3 {
            val t = i / 96.0
            val p = 6 * PI * t
            val y = if (envelope) {
                val time = t * .26
                -17 + 55 * minOf(1.0, time * 400) * exp(-Afterglow.decay(id) * time)
            } else {
                val signal = when (id) {
                    "hat" -> {
                        val raw = noise.nextDouble()
                        (raw - previous).also { previous = raw }
                    }
                    "kick" -> sin(2 * PI * (3.12 * t + 2.4 * (1 - exp(-3.12 * t))))
                    else -> Afterglow.tone(p, id == "bass") * .74
                }
                10 + 25 * signal
            }
            return v((2 * t - 1) * (w - 2), y, 29)
        }
        var a = sample(0)
        for (i in 1..96) {
            val b = sample(i)
            led.pipe(a, b, 1.65, n = 6)
            a = b
        }
        repeat(3) { j ->
            val x = (j - 1) * 38
            if (envelope) {
                knob(x, -37, 9, led, .6f + j * .83f)
            } else {
                led.slab(x, -36, 24, 29, 3, 2)
                steel.slab(x + 6 * (j - 1), -36, 28, 7, 13, 6)
            }
        }
    }

    private fun Piece.mixer(led: PartMesh) {
        knob(-36, 21, 19, led, TURN / 4)
        knob(-36, -23, 14, led, .55f)
        for (x in listOf(0, 14)) {
            repeat(12) { i ->
                (if (i < 10) led else steel).slab(x, -38 + 7 * i, 25, 10, 5, 4)
            }
        }
        iron.slab(41, 0, 24, 6, 86, 3)
        repeat(11) { steel.slab(30, (it - 5) * 8, 24, if (it % 5 == 0) 10 else 5, 1, 2) }
        steel.slab(41, 24, 30, 25, 17, 10)
        black.slab(41, 24, 35, 24, 3, 1)
    }

    private fun Piece.speaker(led: PartMesh) {
        steel.rim(48, 44, 23, 27)
        led.rim(44, 40, 24, 28)
        iron.rim(40, 35, 23, 29)
        repeat(48) { i ->
            val a = TURN * i / 48
            val b = TURN * (i + 1) / 48
            iron.quad(polar(16, a, 25), polar(35, a, 29), polar(35, b, 29), polar(16, b, 25))
            black.pipe(polar(35, a, 29), polar(35, b, 29), 2.2, n = 6)
        }
        black.rim(18, 0, 23, 32)
        led.rim(12, 10, 32, 33)
        bolts(8, 46, 26, 1)
    }
}
