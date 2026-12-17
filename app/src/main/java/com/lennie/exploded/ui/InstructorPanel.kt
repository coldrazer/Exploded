package com.lennie.exploded.ui

import android.content.Intent
import android.speech.RecognizerIntent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.lennie.exploded.domain.TimeDial
import com.lennie.exploded.platform.DictationActivity
import com.lennie.exploded.state.ExplodedStore
import com.lennie.exploded.state.UiState
import com.lennie.exploded.state.lesson
import com.lennie.exploded.state.lessonPart
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.TextField

@Composable
internal fun InstructorPanel(s: UiState, store: ExplodedStore) {
    var open by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val teacher = store.instructor
    val l = s.lesson
    val part = s.lessonPart ?: return
    Key(if (open)"Close instructor" else "Instructor", selected = open) { open = !open }
    if (!open)return
    DisposableEffect(l.target, s.muted) { onDispose { teacher.stop() } }
    val voice =
        remember { Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).resolveActivity(ctx.packageManager) != null }
    Type(part.name, 28, Ocean, true)
    Body(
        if (s.generationConfigured) {
            "Ask sends this question and model context to the AI service."
        } else {
            "Offline notes · choose a question or ask about function, flow or failure."
        },
        secondary = true,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("Function", "Flow", "Failure").forEach { label ->
            Key(label, Modifier.weight(1f)) {
                teacher.edit("Explain the $label of ${part.name}")
                teacher.ask()
            }
        }
    }
    TextField(
        value = l.question,
        onValueChange = teacher::edit,
        modifier = Modifier.fillMaxWidth(),
        placeholder = { Text("Ask about this part") },
        singleLine = true,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (voice) {
            Key("Dictate") {
                ctx.startActivity(
                    Intent(ctx, DictationActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        .putExtra("target", l.target),
                )
            }
        }
        Key(if (l.pending)"Thinking…" else "Ask", primary = true) { teacher.ask() }
        if (l.text.isNotEmpty() && !s.muted)Key("Read aloud") { teacher.read() }
    }
    if (l.text.isNotBlank()) {
        Type(if (l.generated)"AI explanation" else "From the model notes", 22, Ocean)
        Body(l.text)
        Key("Show motion") {
            if (s.detail == null && s.model?.id == "paper") {
                store.setDial(TimeDial("paper", 0f, System.nanoTime(), 1f))
            } else {
                store.setDial(null)
                if (s.detail != null) {
                    if (s.detail?.running == false) store.playDetail()
                } else if (!s.view.motionOn) store.view.toggleMotion()
            }
        }
    }
}
