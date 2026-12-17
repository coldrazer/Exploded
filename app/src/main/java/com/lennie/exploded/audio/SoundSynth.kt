package com.lennie.exploded.audio

import com.lennie.exploded.domain.ColorToken
import com.lennie.exploded.state.SoundKind
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Sound by material (add-on 19): every sound is synthesized, no audio files. A tap is modal
 * synthesis, a few decaying sine partials whose ratios and decay give the material its character
 * (a metal bar's inharmonic ring, glass's long ping, rubber's dull thud). Pure Kotlin, so the
 * shapes are unit tested on the JVM (SoundSynthTest); [Sounds] plays the result.
 */
object SoundSynth {

    const val SAMPLE_RATE = 44_100
    const val PEAK = 0.7f

    /** A struck material: base frequency, partial ratios with relative gains, decay time constant. */
    data class Voice(
        val hz: Float,
        val partials: List<Pair<Float, Float>>,
        val decaySeconds: Float,
        val noise: Float = 0f,
    )

    val voices: Map<ColorToken, Voice> = mapOf(
        // Free-free bar modes: 1, 2.76, 5.40, 8.93.
        ColorToken.METAL to Voice(1_150f, listOf(1f to 1f, 2.76f to 0.5f, 5.4f to 0.25f, 8.93f to 0.12f), 0.32f),
        ColorToken.DARK_METAL to Voice(650f, listOf(1f to 1f, 2.76f to 0.45f, 5.4f to 0.2f), 0.26f),
        ColorToken.BRASS to Voice(880f, listOf(1f to 1f, 2.0f to 0.6f, 3.0f to 0.35f, 4.2f to 0.15f), 0.45f),
        ColorToken.COPPER to Voice(760f, listOf(1f to 1f, 2.1f to 0.5f, 3.3f to 0.25f), 0.38f),
        ColorToken.RUBBER to Voice(130f, listOf(1f to 1f, 1.6f to 0.3f), 0.07f, noise = 0.35f),
        ColorToken.PLASTIC to Voice(620f, listOf(1f to 1f, 2.3f to 0.4f, 3.7f to 0.2f), 0.06f, noise = 0.15f),
        ColorToken.GLASS to Voice(2_300f, listOf(1f to 1f, 2.32f to 0.4f, 4.25f to 0.2f, 6.63f to 0.1f), 0.55f),
        ColorToken.CERAMIC to Voice(1_600f, listOf(1f to 1f, 2.6f to 0.35f, 4.9f to 0.15f), 0.22f),
        ColorToken.ACCENT to Voice(740f, listOf(1f to 1f, 2.3f to 0.35f, 3.7f to 0.15f), 0.08f, noise = 0.1f),
    )

    private val neutral = Voice(880f, listOf(1f to 1f, 2f to 0.25f), 0.12f)

    fun render(kind: SoundKind, material: ColorToken?, rate: Int = SAMPLE_RATE): ShortArray {
        val voice = material?.let { voices[it] } ?: neutral
        val buffer: FloatArray = when (kind) {
            SoundKind.SELECT -> strike(voice, 1f, 0.06f + 4 * voice.decaySeconds, rate)
            SoundKind.PLACE -> mixAt(
                rate,
                0f to strike(voice, 0.82f, 0.06f + 4 * voice.decaySeconds, rate),
                0f to strike(Voice(90f, listOf(1f to 1f), 0.06f, noise = 0.2f), 1f, 0.25f, rate),
            )
            SoundKind.STEP -> strike(Voice(1_320f, listOf(1f to 1f), 0.03f), 1f, 0.12f, rate, gain = 0.5f)
            SoundKind.ASSEMBLED -> arpeggio(listOf(1_046.5f, 1_318.5f), 0.09f, rate)
            SoundKind.SUCCESS -> arpeggio(listOf(784f, 988f, 1_174.7f), 0.08f, rate)
            SoundKind.BADGE -> arpeggio(listOf(1_046.5f, 1_318.5f, 1_568f, 2_093f), 0.07f, rate)
            SoundKind.WRONG -> buzz(rate)
        }
        return toPcm(buffer)
    }

    /** One struck voice: 3 ms attack, exponential decay per partial (higher partials die faster). */
    fun strike(voice: Voice, pitch: Float, seconds: Float, rate: Int, gain: Float = 1f): FloatArray {
        val n = max(1, (seconds * rate).roundToInt())
        val out = FloatArray(n)
        val attack = 0.003f * rate
        var seed = 0x2545F491L
        for (i in 0 until n) {
            val t = i.toFloat() / rate
            var v = 0f
            voice.partials.forEach { (ratio, g) ->
                val decay = voice.decaySeconds / (1f + 0.35f * (ratio - 1f))
                v += g * exp(-t / decay) * sin(2f * PI.toFloat() * voice.hz * pitch * ratio * t)
            }
            if (voice.noise > 0f) {
                seed = (seed * 6364136223846793005L + 1442695040888963407L)
                val white = ((seed ushr 33).toInt() and 0xFFFF) / 32768f - 1f
                v += voice.noise * white * exp(-t / 0.015f)
            }
            val env = if (i < attack) i / attack else 1f
            out[i] = gain * env * v
        }
        return out
    }

    private fun arpeggio(notes: List<Float>, gapSeconds: Float, rate: Int): FloatArray {
        val bell = Voice(0f, listOf(1f to 1f, 2f to 0.3f, 3f to 0.1f), 0.25f)
        return mixAt(
            rate,
            *notes.mapIndexed { i, hz ->
                (i * gapSeconds) to strike(bell.copy(hz = hz), 1f, 0.6f, rate, 0.6f)
            }.toTypedArray(),
        )
    }

    private fun buzz(rate: Int): FloatArray {
        val n = (0.2f * rate).roundToInt()
        return FloatArray(n) { i ->
            val t = i.toFloat() / rate
            val env = min(1f, i / (0.004f * rate)) * exp(-t / 0.09f)
            env * 0.5f * (sin(2f * PI.toFloat() * 180f * t) + sin(2f * PI.toFloat() * 191f * t))
        }
    }

    /** Sums buffers starting at the given offsets (seconds). */
    fun mixAt(rate: Int, vararg parts: Pair<Float, FloatArray>): FloatArray {
        val length = parts.maxOf { (offset, b) -> (offset * rate).roundToInt() + b.size }
        val out = FloatArray(length)
        parts.forEach { (offset, b) ->
            val start = (offset * rate).roundToInt()
            for (i in b.indices) out[start + i] += b[i]
        }
        return out
    }

    /** Normalizes to [PEAK] of full scale (never clips) and converts to 16-bit PCM. */
    fun toPcm(buffer: FloatArray): ShortArray {
        val peak = buffer.maxOfOrNull { abs(it) }?.takeIf { it > 0f } ?: return ShortArray(buffer.size)
        val scale = PEAK * Short.MAX_VALUE / peak
        return ShortArray(buffer.size) {
            (buffer[it] * scale).roundToInt().coerceIn(-Short.MAX_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }
}

/**
 * Mixes overlapping sounds into fixed-size chunks for one streaming audio track. Each voice is a
 * PCM buffer and a read position; finished voices drop out. Pure, so it is tested on the JVM.
 */
class SoundMixer(private val maxVoices: Int = 6) {
    private class Playing(val pcm: ShortArray, var position: Int = 0)

    private val playing = ArrayList<Playing>()

    val active: Boolean get() = playing.isNotEmpty()

    fun add(pcm: ShortArray) {
        if (pcm.isEmpty()) return
        if (playing.size >= maxVoices) playing.removeAt(0)
        playing += Playing(pcm)
    }

    /** Fills [out] with the next chunk; overlapping voices are summed and hard-limited to 16 bits. */
    fun mix(out: ShortArray) {
        java.util.Arrays.fill(out, 0)
        if (playing.isEmpty()) return
        val acc = IntArray(out.size)
        val it = playing.iterator()
        while (it.hasNext()) {
            val p = it.next()
            val n = min(out.size, p.pcm.size - p.position)
            for (i in 0 until n) acc[i] += p.pcm[p.position + i]
            p.position += n
            if (p.position >= p.pcm.size) it.remove()
        }
        for (i in out.indices) out[i] = acc[i].coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
    }
}
