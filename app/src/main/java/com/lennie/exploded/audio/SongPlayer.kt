package com.lennie.exploded.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.lennie.exploded.domain.Afterglow
import com.lennie.exploded.domain.Score
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

/** The transport keeps running when a stem is isolated. Playback never blocks the UI thread. */
class SongPlayer {
    @Volatile
    var mix = Score()

    @Volatile
    private var frame = -1
    val slot get() = if (frame < 0) -1 else (frame * 64 / (rate * 10)) % 16

    // Read the audible buffer near the playback head, not the queued audio ahead of it.
    fun peaks(): List<Float> {
        val at = frame
        val stems = rendered?.second ?: return emptyList()
        if (at < 0) return emptyList()
        return stems.map { stem ->
            var peak = 0
            for (i in 0 until rate / 20) {
                peak = maxOf(peak, kotlin.math.abs(stem[(at + stem.size - i) % stem.size].toInt()))
            }
            peak / 32768f
        }
    }

    private val rate = SoundSynth.SAMPLE_RATE
    private val ids = Afterglow.pattern.keys.toList()

    @Volatile private var rendered: Pair<List<Int>, List<ShortArray>>? = null

    suspend fun prepare(score: Score) = withContext(Dispatchers.Default) {
        val old = rendered
        val samples = ids.mapIndexed { i, id ->
            if (old != null && old.first[i] == score.tracks[i]) {
                old.second[i]
            } else {
                Afterglow.render(id, rate, score.starts(i))
            }
        }
        if (currentCoroutineContext().isActive) rendered = score.tracks to samples
    }

    suspend fun play() = withContext(Dispatchers.IO) {
        while (rendered == null) kotlinx.coroutines.delay(8)
        val length = requireNotNull(rendered).second.first().size
        val left = FloatArray(256)
        val right = FloatArray(256)
        val buffer = ShortArray(512)
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build(),
            )
            .setAudioFormat(
                AudioFormat.Builder().setSampleRate(rate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build(),
            ).setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(
                maxOf(
                    4096,
                    AudioTrack.getMinBufferSize(
                        rate,
                        AudioFormat.CHANNEL_OUT_STEREO,
                        AudioFormat.ENCODING_PCM_16BIT,
                    ),
                ),
            ).build()
        try {
            track.play()
            var cursor = 0
            while (currentCoroutineContext().isActive) {
                val levels = mix
                val samples = requireNotNull(rendered).second
                left.fill(0f)
                right.fill(0f)
                for ((row, stem) in samples.withIndex()) {
                    val (l, r) = levels.gains(row)
                    for (i in left.indices) {
                        val sample = stem[(cursor + i) % length]
                        left[i] += sample * l
                        right[i] += sample * r
                    }
                }
                for (i in left.indices) {
                    buffer[2 * i] = left[i].toInt().coerceIn(-32768, 32767).toShort()
                    buffer[2 * i + 1] = right[i].toInt().coerceIn(-32768, 32767).toShort()
                }
                val count = track.write(buffer, 0, buffer.size)
                check(count > 0) { "Audio output stopped" }
                cursor = (cursor + count / 2) % length
                frame = (track.playbackHeadPosition.toUInt().toLong() % length).toInt()
            }
        } finally {
            frame = -1
            track.release()
        }
    }
}
