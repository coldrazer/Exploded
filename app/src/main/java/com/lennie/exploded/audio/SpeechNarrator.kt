package com.lennie.exploded.audio

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.lennie.exploded.domain.Language
import com.lennie.exploded.state.Narrator
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.resume

/**
 * Narrated tour speech (add-on 13) on the platform TextToSpeech engine. PICO OS may ship without a
 * voice for some languages; then [speak] returns false and the tour runs on captions alone.
 */
class SpeechNarrator(context: Context) : Narrator {
    private val ready = CompletableDeferred<Boolean>()
    private val pending = ConcurrentHashMap<String, (Boolean) -> Unit>()
    private val ids = AtomicLong()

    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        ready.complete(status == TextToSpeech.SUCCESS)
    }.also { engine ->
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String) = Unit
            override fun onDone(utteranceId: String) {
                pending.remove(utteranceId)?.invoke(true)
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String) {
                pending.remove(utteranceId)?.invoke(false)
            }

            override fun onError(utteranceId: String, errorCode: Int) {
                pending.remove(utteranceId)?.invoke(false)
            }

            override fun onStop(utteranceId: String, interrupted: Boolean) {
                pending.remove(utteranceId)?.invoke(false)
            }
        })
    }

    private var currentLanguage: Language? = null

    override suspend fun speak(text: String, language: Language): Boolean {
        val ok = withTimeoutOrNull(INIT_TIMEOUT_MS) { ready.await() } ?: false
        if (!ok) return false
        if (currentLanguage != language) {
            val result = tts.setLanguage(Locale.forLanguageTag(language.code))
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                Log.i(TAG, "no voice for ${language.code}; captions only")
                return false
            }
            currentLanguage = language
        }
        val id = "tour-${ids.incrementAndGet()}"
        return suspendCancellableCoroutine { cont ->
            pending[id] = { spoke -> if (cont.isActive) cont.resume(spoke) }
            cont.invokeOnCancellation {
                pending.remove(id)
                tts.stop()
            }
            if (tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, id) != TextToSpeech.SUCCESS) {
                pending.remove(id)
                if (cont.isActive) cont.resume(false)
            }
        }
    }

    override fun stop() {
        tts.stop()
    }

    fun release() {
        tts.shutdown()
    }

    private companion object {
        const val TAG = "EXPLODED/tts"
        const val INIT_TIMEOUT_MS = 2_000L
    }
}
