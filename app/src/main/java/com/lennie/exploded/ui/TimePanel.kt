package com.lennie.exploded.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lennie.exploded.domain.MotionEngine
import com.lennie.exploded.domain.TimeDial
import com.lennie.exploded.state.ExplodedStore
import com.lennie.exploded.state.UiState
import com.pico.spatial.ui.design.Slider

@Composable
internal fun TimePanel(s: UiState, store: ExplodedStore) {
    val scene = s.detail?.scene ?: s.model?.spec ?: return
    val rig = LocalTray.current?.director ?: return
    val dial = s.dial
    Key(if (dial == null)"Time control" else "Exit time control", selected = dial != null) {
        store.setDial(if (dial == null)TimeDial(scene.id, rig.currentCycle, System.nanoTime()) else null)
    }
    if (dial == null)return
    val seconds = s.detail?.drawing?.seconds ?: 1f / MotionEngine.CYCLES_PER_SECOND
    var t by remember(dial) { mutableFloatStateOf(dial.position) }
    LaunchedEffect(dial) {
        while (dial.speed != 0f) withFrameNanos { t = dial.cycle(it, seconds) }
    }
    Type("Frame ${(t * 240).toInt() + 1} / 240   ·   ${dial.speed}×", 24, Ocean, true)
    Slider(value = t, onValueChange = {
        store.setDial(dial.seek(it.coerceAtMost(.99999f)))
    }, modifier = Modifier.fillMaxWidth())
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(-1f, 0f, .01f, 1f).forEach { rate ->
            val label = when (rate) {
                -1f -> "Reverse"
                0f -> "Freeze"
                .01f -> "0.01×"
                else -> "Play"
            }
            Key(label, selected = dial.speed == rate) { store.setDial(dial.play(rate, System.nanoTime(), seconds)) }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Key("− frame") { store.setDial(dial.seek(t).step(-1)) }
        Key("+ frame") { store.setDial(dial.seek(t).step(1)) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (first in listOf(true, false)) {
            val name = if (first)"A" else "B"
            Key("Mark $name") { store.setDial(dial.capture(first, t)) }
            val mark = if (first)dial.a else dial.b
            if (mark != null)Key(name) { store.setDial(dial.seek(mark)) }
        }
    }
    Body("Visual cycle only. Mark two moments and switch between A and B.", secondary = true)
}
