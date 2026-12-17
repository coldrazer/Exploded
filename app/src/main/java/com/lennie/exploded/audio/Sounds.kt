package com.lennie.exploded.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import com.lennie.exploded.domain.ColorToken
import com.lennie.exploded.state.SoundEvent
import com.lennie.exploded.state.SoundKind
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * Plays synthesized sounds (add-on 19) through one streaming AudioTrack on a background thread,
 * so overlapping taps mix instead of cutting each other off. Rendered sounds are cached per
 * kind and material. If the audio system refuses a track, the app stays silent.
 */
class Sounds {
    private val cache = ConcurrentHashMap<Pair<SoundKind, ColorToken?>, ShortArray>()
    private val queue = LinkedBlockingQueue<ShortArray>(QUEUE_CAP)
    private val mixer = SoundMixer()

    @Volatile
    private var running = true

    private val track: AudioTrack? = try {
        val min = AudioTrack.getMinBufferSize(
            SoundSynth.SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(SoundSynth.SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .build(),
            )
            .setBufferSizeInBytes(maxOf(min, CHUNK * 2 * 4))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
    } catch (e: UnsupportedOperationException) {
        Log.w(TAG, "audio track unavailable: ${e.message}")
        null
    } catch (e: IllegalArgumentException) {
        Log.w(TAG, "audio track rejected: ${e.message}")
        null
    }

    private val thread = Thread(::loop, "exploded-audio").also {
        it.isDaemon = true
        if (track != null) it.start()
    }

    fun play(event: SoundEvent) {
        if (track == null) return
        val pcm = cache.getOrPut(event.kind to event.material) { SoundSynth.render(event.kind, event.material) }
        queue.offer(pcm)
    }

    private fun loop() {
        val t = track ?: return
        val chunk = ShortArray(CHUNK)
        var idleChunks = 0
        try {
            while (running) {
                // Sleep on the queue while silent; wake on the next sound.
                val first = if (mixer.active) queue.poll() else queue.poll(IDLE_WAIT_MS, TimeUnit.MILLISECONDS)
                if (first != null) {
                    if (t.playState != AudioTrack.PLAYSTATE_PLAYING) t.play()
                    mixer.add(first)
                    while (true) mixer.add(queue.poll() ?: break)
                    idleChunks = 0
                }
                if (mixer.active) {
                    mixer.mix(chunk)
                    t.write(chunk, 0, chunk.size)
                } else if (t.playState == AudioTrack.PLAYSTATE_PLAYING && ++idleChunks > 2) {
                    t.pause()
                    t.flush()
                }
            }
        } catch (e: IllegalStateException) {
            Log.w(TAG, "audio stopped: ${e.message}")
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }

    fun release() {
        running = false
        thread.interrupt()
        try {
            track?.stop()
        } catch (e: IllegalStateException) {
            // Never started.
        }
        track?.release()
    }

    private companion object {
        const val TAG = "EXPLODED/audio"
        const val CHUNK = 512
        const val QUEUE_CAP = 16
        const val IDLE_WAIT_MS = 250L
    }
}
