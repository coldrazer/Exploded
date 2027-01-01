package com.lennie.exploded.domain

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

private fun Piece.strip(y: Int, index: Int) {
    black.slab(0, y, -3, 262, 55, 6)
    iron.slab(0, y, 0, 260, 53, 2)
    black.slab(0, y, 1, 247, 46, 2)
    repeat(17) { i -> steel.slab((i - 8) * 15, y, 2, if (i % 4 == 0) 1 else .32, 42, .5) }
    for (sign in listOf(-1, 1)) {
        copper.slab(127 * sign, y, 1, 4, 51, 3)
        for (s in listOf(-1, 1)) steel.pipe(v(127 * sign, y + s * 20, 2), v(127 * sign, y + s * 20, 4), 2, n = 6)
    }
    repeat(index + 1) { gold.slab(-112 + it * 5, y + 23, 3, 3, 2, 2) }
}
private fun Piece.graph(y: Int, values: List<Double>, index: Int, paper: Boolean = false) {
    val pen = if (paper) listOf(iron, copper, hot)[index] else listOf(gold, white, hot, copper)[index]
    if (values.size > 32) {
        fun at(i: Int) = v(-120 + 240f * i / values.lastIndex, y + values[i] * 18, 8)
        for (i in 1..values.lastIndex) pen.pipe(at(i - 1), at(i), 1.55, n = 6)
    } else {
        val w = 240f / values.size
        values.forEachIndexed { i, value ->
            val h = 1 + 34 * value
            val x = (i + .5f) * w - 120
            pen.slab(x, y - 17 + h * .5, 6, w * .8, h, 7)
            if (h > 2) steel.slab(x, y - 17 + h, 10, w * .8, 1, 1)
        }
    }
}
internal fun DetailMeshes.scoreDrawing() {
    direction = up * -1f
    spacing = 42f
    cycle = 2.5f
    scan = true
    note = "Hear this stem. The cursor sweeps the aligned plots once per bar. Waveforms show a magnified cycle."
    val bass = track == "bass"
    val random = Random(96)
    val noise = List(97) { random.nextDouble() * 2 - 1 }
    val hits = Afterglow.pattern.getValue(track)
    repeat(pieces.size) { i ->
        piece(i) {
            val y = (pieces.lastIndex - 2 * i) * 28
            strip(y, i)
            val values = List(97) { j ->
                val t = j / 96.0
                val p = t * 4 * PI
                val sine = sin(p)
                val sum = Afterglow.tone(p, bass) * .74
                val decay = exp(-Afterglow.decay(track) * .26 * t)
                val kick = sin(2 * PI * (3.12 * t + 2.4 * (1 - exp(-3.12 * t))))
                val voice = when (track) {
                    "hat" -> noise[j]
                    "kick" -> kick
                    else -> sum
                }
                val shaped = voice * decay
                when (kind) {
                    "Phase" -> sin(p + i * PI / 2)
                    "Attack" -> {
                        val ramp = (t * 4).coerceAtMost(1.0)
                        val tone = kotlin.math.cos(p * 2)
                        listOf(tone, ramp, tone * ramp)[i]
                    }
                    "Pan law" -> voice * (1 - .5 * i)
                    "Gain stage" -> listOf(0.0, voice * .5, voice)[i]
                    "Output ceiling" -> listOf(voice * .45, voice * 1.5, (voice * 1.5).coerceIn(-1.0, 1.0))[i]
                    "Digital samples" -> listOf(0.0, kotlin.math.round(voice * 8) / 8, voice)[i]
                    "Loop boundary" -> listOf(0.0, shaped, voice * exp(-5 * ((t + .5) % 1)))[i]
                    "song_${track}_source" -> listOf(0.0, voice, kotlin.math.round(voice * 8) / 8)[i]
                    "song_${track}_env" -> listOf(0.0, decay, shaped)[i]
                    "song_${track}_mix" -> listOf(voice * .5, voice * .75, voice)[i]
                    "song_${track}_out" -> listOf(voice, (voice * 2).coerceIn(-1.0, 1.0), voice, shaped)[i]
                    "Harmonic stack" -> listOf(sine, Afterglow.overtone(p, bass), sum)[i]
                    "Sine oscillator" -> listOf(sin(p * 2), sin(p + PI / 2), sine * .5)[i]
                    "Kick sweep" -> listOf(sine, kick * decay, kick)[i]
                    "Amplitude envelope" -> listOf((t * 12).coerceAtMost(1.0), decay, decay * sine)[i]
                    "Stereo output" -> listOf(voice * .5, voice * .8, (voice * 1.6).coerceIn(-1.0, 1.0))[i]
                    "Noise source" -> listOf(
                        if (j % 4 == 0) .8 else 0.0,
                        noise[j],
                        (noise[j] - noise[maxOf(0, j - 1)]) * .5,
                    )[i]
                    "Pitch sequence" -> sin(p * listOf(2.0.pow(1 / 12.0), 2.0, 2.0.pow(7 / 12.0))[i])
                    else -> listOf(0.0, voice, decay, shaped)[i]
                }
            }
            when {
                kind == "Subdivision" -> graph(y, List(16) { if (it % (4 shr i) == 0) 1.0 else 0.0 }, i)
                kind == "Step clock" -> graph(y, List(16) { if (it % listOf(4, 1, 16)[i] == 0) 1.0 else 0.0 }, i)
                kind == "Note trigger" -> graph(
                    y,
                    List(16) {
                        when (i) {
                            0 -> if (it % 4 == 0) 1.0 else .2
                            1 -> if (it in hits) 1.0 else 0.0
                            else -> it / 16.0
                        }
                    },
                    i,
                )
                i == 0 && kind in setOf("Digital samples", "Loop boundary") ->
                    graph(y, List(16) { if (it % 4 == 0) 1.0 else .2 }, i)
                i == 0 && kind.startsWith("song_") && !kind.endsWith("_out") && !kind.endsWith("_mix") -> graph(
                    y,
                    List(
                        16,
                    ) {
                        if (it in hits) 1.0 else 0.0
                    },
                    i,
                )
                else -> graph(y, values, i)
            }
        }
    }
}

internal fun DetailMeshes.studyDrawing(children: List<Element>) {
    direction = up * -1f
    spacing = 44f
    scan = true
    cycle = 5f
    val data = children.map { StudyPlots.series(it.title) }
    note = when (kind) {
        "Occupied slots" -> "Compare each column. A zero in the onset count becomes a gap in the last row."
        "Upper tail", "Phase comparison" ->
            "Histogram bins run from 0 to 16 occupied positions. Select a row to inspect its meaning."
        "Leave one out" -> "The short charts run from kick to hat, bass and lead. Heights show slot counts."
        "Timing check", "Slot" -> "Compare subdivisions of one 2.5 second bar."
        "Replication" -> "Compare the original coverage with a one-slot shift of the bass."
        else -> "Read each plot from left to right. Bars use the original note grid or its derived counts."
    }
    repeat(pieces.size) { i ->
        piece(i) {
            val y = (pieces.lastIndex - 2 * i) * 32
            white.slab(0, y, -3, 266, 64, 6)
            iron.slab(0, y, -7, 269, 64, 2)
            val columns = data[i].size.takeIf { it <= 32 } ?: 16
            repeat(columns + 1) { steel.slab(-120 + it * 240f / columns, y, 1, .65, 40, 1) }
            repeat(4) { steel.slab(0, y - 16 + 11 * it, 1, 240, .6, 1) }
            repeat(i + 1) { copper.slab(-114 + it * 12, y + 26, 1, 10, 4, 2) }
            for (x in listOf(-128, 128)) black.pipe(v(x, y, 0), v(x, y, 1), 3, n = 10)
            graph(y, data[i], i, paper = true)
        }
    }
}
