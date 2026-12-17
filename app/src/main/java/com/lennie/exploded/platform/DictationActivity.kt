package com.lennie.exploded.platform

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import com.lennie.exploded.AppGraph
import com.lennie.exploded.state.lessonKey

/** The system recognizer owns the microphone. Review the transcript before sending it. */
class DictationActivity : Activity() {
    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null)return
        val voice = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        try {
            startActivityForResult(voice, 1)
        } catch (
            e: android.content.ActivityNotFoundException,
        ) {
            finish()
        } catch (e: SecurityException) {
            finish()
        }
    }

    @Deprecated("System recognition result")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val store = AppGraph.get().store
        val active = store.state.value.lessonKey == intent.getStringExtra("target")
        if (requestCode == 1 && resultCode == RESULT_OK && active) {
            data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let(store.instructor::edit)
        }
        finish()
    }
}
