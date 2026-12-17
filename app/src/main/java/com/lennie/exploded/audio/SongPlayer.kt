package com.lennie.exploded.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.lennie.exploded.domain.Afterglow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

/** The transport keeps running when a stem is isolated. Playback never blocks the UI thread. */
class SongPlayer {
    @Volatile
    var solo: String? = null

    @Volatile
    var slot: Int = -1
        private set

    private val rate = SoundSynth.SAMPLE_RATE
    private val stems by lazy { Afterglow.pattern.keys.associateWith { Afterglow.render(it, rate) } }

    suspend fun play() = withContext(Dispatchers.IO) {
        val samples = stems
        val length = samples.values.first().size
        val buffer = ShortArray(512)
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build(),
            )
            .setAudioFormat(
                AudioFormat.Builder().setSampleRate(rate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build(),
            ).setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(
                maxOf(
                    4096,
                    AudioTrack.getMinBufferSize(
                        rate,
                        AudioFormat.CHANNEL_OUT_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                    ),
                ),
            ).build()
        try {
            track.play()
            var cursor = 0
            while (currentCoroutineContext().isActive) {
                val selected = solo
                buffer.fill(0)
                for ((id, stem) in samples) {
                    if (selected != null && selected != id) continue
                    for (i in buffer.indices) {
                        val value = buffer[i] + stem[(cursor + i) % length]
                        buffer[i] = value.coerceIn(-32768, 32767).toShort()
                    }
                }
                val count = track.write(buffer, 0, buffer.size)
                check(count > 0) { "Audio output stopped" }
                cursor = (cursor + count) % length
                slot = ((track.playbackHeadPosition.toUInt().toLong() % length) * 64 / length).toInt() % 16
            }
        } finally {
            slot = -1
            track.release()
        }
    }
}
