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
private fun Piece.graph(y: Int, values: List<Double>, index: Int) {
    val pen = listOf(gold, white, hot, copper)[index]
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
                val decay = exp(-4 * t)
                val kick = sin(2 * PI * (3.12 * t + 2.4 * (1 - exp(-3.12 * t))))
                when (kind) {
                    "Harmonic stack" -> listOf(sine, Afterglow.overtone(p, bass), sum)[i]
                    "Sine oscillator" -> listOf(sin(p * 2), sin(p + PI / 2), sine * .5)[i]
                    "Kick sweep" -> listOf(sine, kick * decay, kick)[i]
                    "Amplitude envelope" -> listOf((t * 12).coerceAtMost(1.0), decay, decay * sine)[i]
                    "Stereo output" -> listOf(sum * .5, sum * .8, (sum * 1.6).coerceIn(-1.0, 1.0))[i]
                    "Noise source" -> listOf(
                        if (j % 4 == 0) .8 else 0.0,
                        noise[j],
                        (noise[j] - noise[maxOf(0, j - 1)]) * .5,
                    )[i]
                    "Pitch sequence" -> sin(p * listOf(2.0.pow(1 / 12.0), 2.0, 2.0.pow(7 / 12.0))[i])
                    else -> {
                        val wave = when (track) {
                            "hat" -> noise[j]
                            "kick" -> kick
                            else -> sum
                        }
                        listOf(0.0, wave, decay, wave * decay)[i]
                    }
                }
            }
            when {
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
                i == 0 && kind.startsWith("song_") -> graph(y, List(16) { if (it in hits) 1.0 else 0.0 }, i)
                else -> graph(y, values, i)
            }
        }
    }
}

internal fun DetailMeshes.studyDrawing() {
    direction = up * -1f
    spacing = 44f
    scan = true
    cycle = 5f
    val evidence = Study().analyze(Score())
    val hits = evidence.counts
    val counts = hits.map { it / 3.0 }
    val occupied = hits.map { if (it > 0) 1.0 else 0.0 }
    val gaps = occupied.map { 1 - it }
    val dist = evidence.distribution.map { it.toDouble() / evidence.distribution.max() }
    val rows = Afterglow.pattern.values.map { track -> List(16) { if (it in track) 1.0 else 0.0 } }
    val data = when (kind) {
        "Track records" -> listOf(List(16) { rows[0][it] + rows[1][it] }, rows[2], rows[3])
        "Count starts" -> listOf(
            counts,
            Afterglow.pattern.values.map { it.size / 6.0 },
            hits.map { if (it > 1) 1.0 else 0.0 },
        )
        "Occupied slots" -> listOf(counts, occupied, gaps)
        "Upper tail" -> listOf(dist, occupied, dist.mapIndexed { i, d -> if (i >= evidence.coverage) d else 0.0 })
        "Phase comparison" -> listOf(rows[0], rows[2].drop(1) + rows[2].first(), dist)
        "Unit of analysis" -> listOf(rows[0], List(16) { 1.0 }, counts)
        "Testable statement" -> listOf(occupied, gaps, List(16) { 1.0 })
        "paper_results" -> listOf(counts, occupied, dist.mapIndexed { i, v -> if (i >= 13) v else 0.0 })
        "paper_method" -> listOf(List(16) { 1.0 }, counts, dist)
        "paper_data" -> listOf(rows[2], counts, occupied)
        "paper_hypothesis" -> listOf(gaps, occupied, dist)
        "paper_question" -> listOf(rows[0], gaps, counts)
        "Limits of inference" -> listOf(List(97) { exp(-it / 29.0) }, hits.chunked(2).map { it.sum() / 6.0 }, occupied)
        "paper_limits" -> listOf(gaps, dist, occupied)
        else -> error("Missing study plot $kind")
    }
    note = when (kind) {
        "Occupied slots" -> "Compare each column. A zero in the onset count becomes a gap in the last row."
        "Upper tail", "Phase comparison" -> "Compare bins in the shift model. Bins run from 0 to 16 occupied slots."
        else -> "Read each plot from left to right. Bars use the original note grid or its derived counts."
    }
    repeat(pieces.size) { i ->
        piece(i) {
            val y = (pieces.lastIndex - 2 * i) * 32
            white.slab(0, y, -3, 266, 64, 6)
            iron.slab(0, y, -7, 269, 64, 2)
            repeat(17) { steel.slab((it - 8) * 15, y, 1, .65, 40, 1) }
            repeat(4) { steel.slab(0, y - 16 + 11 * it, 1, 240, .6, 1) }
            repeat(i + 1) { copper.slab(-114 + it * 12, y + 26, 1, 10, 4, 2) }
            for (x in listOf(-128, 128)) black.pipe(v(x, y, 0), v(x, y, 1), 3, n = 10)
            graph(y, data[i], i)
        }
    }
}
