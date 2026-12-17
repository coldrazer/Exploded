package com.lennie.exploded.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.lennie.exploded.state.ExplodedStore
import com.lennie.exploded.state.UiState
import kotlinx.coroutines.delay

@Composable
internal fun Academy(s: UiState, store: ExplodedStore) {
    val m = s.training
    SectionTitle("Exploded Academy")
    if (m == null) {
        Body("${s.awards.size} / 10 repair badges")
        subjects.forEach { (id, name, _) ->
            val guided = if ("$id/guided" in s.awards)"✓" else "–"
            val timed = if ("$id/timed" in s.awards)"✓" else "–"
            Type("$name    $guided Guided    $timed Timed", 21, Muted)
        }
        Body("Repair the active model and explain the fix.")
        Row {
            Key("Guided repair", Modifier.weight(1f)) { store.startMission(false) }
            Key("60 second test", Modifier.weight(1f)) { store.startMission(true) }
        }
        return
    }
    var now by remember(m.start) { mutableLongStateOf(store.missionTime()) }
    LaunchedEffect(m) {
        while (m.timed && !m.complete && !m.expired(now)) {
            delay(250)
            now = store.missionTime()
        }
    }
    val status = if (m.timed)"${m.remaining(now)} s left" else "Guided repair"
    Type("$status    ·    ${m.mistakes} misses", 23, Ocean, true)
    Body(m.case.symptom)
    if (m.feedback.isNotBlank())Type(m.feedback, 25, Ocean, true)
    when {
        m.complete -> {
            SectionTitle("Repair badge earned")
            Key("View progress") { store.exitMission() }
        }
        m.expired(now) -> Key("Retry timed repair") { store.startMission(true) }
        m.repaired -> {
            Body(m.case.question)
            m.case.answers.forEachIndexed { index, text ->
                Key(
                    text,
                    Modifier.fillMaxWidth(),
                ) { store.answerMission(index) }
            }
        }
        else -> {
            if (!m.timed)Body("Find " + s.model?.spec?.parts?.find { it.id == m.case.target }?.name)
            Body("Pull the faulty part away and let go. Hold it still for a second to reseat it.")
        }
    }
}
