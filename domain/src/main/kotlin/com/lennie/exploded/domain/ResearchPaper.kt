package com.lennie.exploded.domain

import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/** Printed figures always describe the published pattern. The lab has its own editable copy. */
object ResearchPaper {
    private val headings = listOf("question", "hypothesis", "method", "data", "results", "limits")
    private val titles = listOf("QUESTION", "HYPOTHESIS", "METHOD", "OBSERVATIONS", "RESULTS", "LIMITS")
    internal val evidence by lazy { Study().analyze(Score()) }
    internal val without by lazy { List(4) { Study(excluded = it).analyze(Score()).coverage } }

    // Five-bit rows are combined into horizontal ink strokes on the page surface.
    private val font = mapOf(
        'A' to "EHHVHHH", 'B' to "UHHUHHU", 'C' to "FGGGGGF", 'D' to "UHHHHHU",
        'E' to "VGGUGGV", 'F' to "VGGUGGG", 'G' to "FGGJHHF", 'H' to "HHHVHHH",
        'I' to "V44444V", 'J' to "71111HE", 'K' to "HIKOKIH", 'L' to "GGGGGGV",
        'M' to "HRLLHHH", 'N' to "HPLJHHH", 'O' to "EHHHHHE", 'P' to "UHHUGGG",
        'Q' to "EHHHLIF", 'R' to "UHHUKIH", 'S' to "FGGE11U", 'T' to "V444444",
        'U' to "HHHHHHE", 'V' to "HHHHHA4", 'W' to "HHHLLLA", 'X' to "HHA4AHH",
        'Y' to "HHA4444", 'Z' to "V1248GV", '0' to "EHJLPHE", '1' to "4C4444E",
        '2' to "EH1248V", '3' to "U11E11U", '4' to "26AIV22",
        '5' to "VGGU11U", '6' to "EGGUHHE", '7' to "V124888", '8' to "EHHEHHE",
        '9' to "EHHF11E", '.' to "0000044", '%' to "OP248J3", '/' to "112448G",
        ' ' to "0000000", '?' to "EH12404",
    )

    private fun PartMesh.print(text: String, x: Int, y: Int, unit: Float, reverse: Boolean = false) {
        fun ink(u: Float, v: Float) = if (reverse) Vec3(-u, v, -35f) else Vec3(u, v, 8f)
        val left = x - (text.length * 6 - 1) * unit / 2
        text.forEachIndexed { i, letter ->
            font.getValue(letter).forEachIndexed { row, code ->
                val mask = code.digitToInt(32)
                var col = 0
                while (col < 5) {
                    val start = col
                    while (col < 5 && mask and (16 shr col) != 0) col++
                    if (col > start) {
                        val a = left + (6 * i + start) * unit
                        val b = left + (6 * i + col) * unit
                        val h = y + (2.5f - row) * unit
                        quad(ink(a, h), ink(b, h), ink(b, h + unit), ink(a, h + unit))
                    }
                    col++
                }
            }
        }
    }

    private fun Piece.finish(): Map<ColorToken, PartMesh> {
        layers.values.forEach { m -> m.vertices.replaceAll { it * .001f } }
        return layers.filterValues { it.indices.isNotEmpty() }
    }

    /** Cloth covers, layered page edges, gilded rings and a ribbon remain behind the loose figures. */
    fun binding(): Map<ColorToken, PartMesh> = Piece().run {
        iron.slab(0, 0, -26, 42, 486, 14)
        for (side in listOf(-1, 1)) {
            val x = side * 212
            black.slab(x, 0, -27, 420, 496, 12)
            // Gilt tooling on the reverse of each cloth cover, visible from across the reading table.
            for (edge in listOf(-1, 1)) {
                gold.slab(x + edge * 188, 0, -34, 2, 452, 2)
                gold.slab(x, edge * 225, -34, 376, 2, 2)
                copper.slab(x, edge * 213, -34, 346, 2, 2)
            }
            for (i in -8..8) {
                val h = 18 + (i * i * 31 + 7 * i + 130) % 93
                gold.slab(x + i * 12, 0, -34, 5, h, 2)
            }
            copper.slab(x, 0, -20, 416, 491, 2)
            for (i in 0..4) {
                (if (i % 2 == 0) white else steel).slab(x, 0, -18 + i * 2.5, 404 - i, 476 - i, 2.5)
            }
            for (edge in listOf(-1, 1)) {
                gold.slab(side * 412, edge * 238, -18, 19, 20, 5)
            }
        }
        gold.print("STUDY 01", -212, 96, 4f, reverse = true)
        gold.print("THE SPACE", 212, 123, 4f, reverse = true)
        gold.print("BETWEEN NOTES", 212, 87, 3f, reverse = true)
        hot.slab(330, -246, -15, 24, 43, 3)
        repeat(12) { index ->
            val y = (index - 5.5f) * 39
            fun point(i: Int) = v(20 * cos(TURN * i / 32), y, 6 + 17 * sin(TURN * i / 32))
            for (s in listOf(-1, 1)) {
                black.pipe(v(20 * s, y, 6), v(20 * s, y, 8), 6, n = 12)
                gold.pipe(v(20 * s, y, 8), v(20 * s, y, 9), 6, 4, 12)
            }
            repeat(16) { gold.pipe(point(it), point(it + 1), 3, n = 8) }
        }
        finish()
    }

    fun layers(id: String): Map<ColorToken, PartMesh> = Piece().run {
        val index = headings.indexOf(id)
        if (index >= 0) {
            val accent = if (index < 3) copper else hot
            iron.slab(0, 0, 0, 396, 44, 12)
            val shift = if (index < 3) -10 else 10
            accent.slab(shift - 154, 0, 7, 48, 34, 1)
            white.print("0${index + 1}", shift - 154, 0, 2.6f)
            white.print(titles[index], shift + 11, 0, 3.4f)
            repeat(3) { accent.slab(shift + 148 + 9 * it, 0, 7, 5, 12 + 6 * it, 1) }
        } else {
            white.slab(0, 0, 0, 132, 112, 12)
            steel.slab(65, 0, 6, 1, 87, 1)
            steel.slab(0, 27, 6, 96, 1, 1)
            figure(id)
        }
        finish()
    }

    private fun Piece.figure(id: String) {
        fun caption(label: String, value: String) {
            black.print(label, 0, 40, minOf(2.25f, 17.7f / label.length))
            iron.print(value, 0, -40, minOf(2.15f, 17.5f / value.length))
        }
        fun ring(n: Int, total: Int, label: String) {
            repeat(64) {
                val a = TURN * (.25f - it / 64f)
                val b = a - TURN / 64
                val ink = if (it * total < n * 64) copper else steel
                ink.quad(polar(20, b, 10), polar(27, b, 10), polar(27, a, 10), polar(20, a, 10))
            }
            black.print(label, 0, 0, 2.7f)
        }
        fun grid(slots: List<Int>, y: Int, ink: PartMesh) {
            repeat(16) {
                (if (it in slots) ink else steel).slab((it - 7.5) * 6, y, 8, 5, 9, 3)
            }
        }
        fun bars(values: List<Int>, highlight: Int = Int.MAX_VALUE) {
            val w = 96f / values.size
            values.forEachIndexed { i, n ->
                val height = 2 + 43f * n / values.max().coerceAtLeast(1)
                val ink = if (i >= highlight) hot else copper
                ink.slab((i + .5f) * w - 48, -24 + height / 2, 9, w * .78, height, 6)
            }
            black.slab(0, -25, 7, 100, 1.5, 1)
        }
        val rows = Afterglow.pattern.values.toList()
        val slots = evidence.counts.indices
        when (id) {
            "tempo" -> {
                caption("TEMPO", "96 BPM")
                repeat(4) {
                    val x = -36 + 24 * it
                    iron.pipe(v(x, -6, 7), v(x, -6, 10), 8, n = 16)
                    iron.slab(x + 7, 6, 8, 3, 26, 3)
                }
            }
            "grid" -> {
                caption("GRID", "16 STEPS")
                repeat(16) { i ->
                    (if (i % 4 == 0) hot else copper).slab((i % 4 - 1.5) * 19, (1.5 - i / 4) * 12, 8, 16, 9, 4)
                }
            }
            "voices", "align" -> {
                caption(if (id == "voices") "TRACKS" else "ALIGN", if (id == "voices") "4 VOICES" else "1 BAR")
                rows.forEachIndexed { i, row -> grid(row, 18 - i * 12, listOf(hot, copper, gold, iron)[i]) }
                if (id == "align") hot.slab(-49, 0, 10, 3, 52, 3)
            }
            "prediction", "counterexample" -> {
                val predicted = id == "prediction"
                caption(if (predicted) "PREDICT" else "REFUTE", if (predicted) "1 GAP" else "NO GAPS")
                ring(if (predicted) 15 else 16, 16, if (predicted) "15" else "16")
            }
            "onset" -> {
                caption("ONSET", "1 START")
                repeat(40) {
                    val h = 1 + 44 * kotlin.math.abs(sin(it * .71)) * exp(-it / 16.0)
                    copper.slab(-44 + it * 2.35, 0, 8, 1.9, h, 4)
                }
                hot.slab(-47, 0, 9, 3, 49, 4)
            }
            "union" -> {
                caption("UNION", "ANY HIT")
                grid(rows[0], 16, copper)
                grid(rows[1], 2, hot)
                grid(rows[0] + rows[1], -17, iron)
            }
            "shifts" -> {
                caption("SHIFTS", "4096")
                repeat(3) { i -> grid(rows[2].map { (it + i) % 16 }, 16 - i * 16, copper) }
            }
            "drums" -> {
                caption("DRUMS", "8 HITS")
                grid(rows[0], 9, hot)
                grid(rows[1], -9, copper)
            }
            "bassline", "melody" -> {
                val bass = id == "bassline"
                val row = rows[if (bass) 2 else 3]
                caption(if (bass) "BASS" else "LEAD", "${row.size} HITS")
                bars(slots.map { if (it in row) 1 else 0 })
            }
            "events" -> {
                caption("STARTS", "${evidence.counts.sum()} HITS")
                bars(evidence.counts)
            }
            "coverage" -> {
                caption("FILLED", "81.25%")
                ring(evidence.coverage, 16, evidence.coverage.toString())
            }
            "gaps" -> {
                caption("EMPTY", "18.75%")
                grid(slots.filter { evidence.counts[it] == 0 }, 12, hot)
                black.print("2 8 14", 0, -11, 2.5f)
            }
            "tail" -> {
                caption("TAIL", "36.72%")
                bars(evidence.distribution.drop(9).take(6), evidence.coverage - 9)
            }
            "sensitivity" -> {
                caption("OMIT ONE", "10 TO 12")
                bars(without)
            }
            "scope" -> {
                caption("SCOPE", "1 SONG")
                iron.pipe(v(0, 0, 7), v(0, 0, 10), 26)
                for (r in listOf(16, 20, 24)) steel.rim(r, r - 1, 10, 11)
                hot.rim(11, 3, 10, 12)
            }
            else -> error("Missing paper figure $id")
        }
    }
}
