package com.lennie.exploded.domain

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/** The synth, 3D sequencer and paper use the same zero-based sixteenth-note positions. */
object Afterglow {
    val pattern = linkedMapOf(
        "kick" to listOf(0, 4, 8, 12),
        "hat" to listOf(2, 6, 10, 14),
        "bass" to listOf(0, 3, 6, 8, 11, 14),
        "lead" to listOf(2, 5, 9, 12, 15),
    )
    const val BPM = 96
    private val roots = listOf(38, 34, 41, 36)
    private val melody = listOf(
        listOf(69, 72, 74, 77, 76),
        listOf(74, 72, 70, 69, 65),
        listOf(69, 72, 76, 77, 81),
        listOf(79, 76, 72, 67, 64),
    )

    internal fun decay(id: String) = when (id) {
        "kick" -> 13
        "hat" -> 44
        "bass" -> 10
        else -> 7
    }

    internal fun overtone(phase: Double, bass: Boolean): Double =
        if (bass) .27 * sin(2 * phase) else .38 * sin(2.003 * phase)

    internal fun tone(phase: Double, bass: Boolean): Double =
        sin(phase) + overtone(phase, bass) + if (bass) 0.0 else .19 * sin(3 * phase)

    /** Render the edited stem on a worker thread. Four bars, with note tails wrapping at the loop point. */
    fun render(id: String, rate: Int, starts: List<Int> = pattern.getValue(id)): ShortArray {
        val bar = rate * 60 * 4 / BPM
        val out = ShortArray(bar * 4)
        val noise = Random(96)
        val rateOfDecay = decay(id)
        for (b in 0..3) {
            starts.forEachIndexed { n, slot ->
                val start = b * bar + slot * bar / 16
                val note = if (id == "lead") melody[b][n % 5] else roots[b] + listOf(0, 7, 12, 0, 7, 12)[n % 6]
                val hz = 440.0 * 2.0.pow((note - 69) / 12.0)
                var previous = 0.0
                for (i in 0 until rate * 3 / 5) {
                    val t = i.toDouble() / rate
                    val p = 2 * PI * hz * t
                    val v = when (id) {
                        "kick" -> 0.39 * sin(2 * PI * (52 * t + 2.4 * (1 - exp(-52 * t)))) * exp(-rateOfDecay * t)
                        "hat" -> {
                            val raw = noise.nextDouble() - 0.5
                            val high = raw - previous
                            previous = raw
                            high * 0.15 * exp(-rateOfDecay * t)
                        }
                        "bass" -> 0.22 * tone(p, true) * exp(-rateOfDecay * t)
                        else -> 0.14 * tone(p, false) * exp(-rateOfDecay * t)
                    }
                    val fade = min(1.0, min(t * 400, (0.6 - t) * 30))
                    val j = (start + i) % out.size
                    out[j] = (out[j] + 31000 * fade * v).toInt().coerceIn(-32768, 32767).toShort()
                }
            }
        }
        return out
    }
}
