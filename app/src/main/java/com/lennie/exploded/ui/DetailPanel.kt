package com.lennie.exploded.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.lennie.exploded.state.ExplodedStore
import com.lennie.exploded.state.SidePanel
import com.lennie.exploded.state.UiState
import com.pico.spatial.ui.design.Slider

@Composable
internal fun DetailPanel(state: UiState, store: ExplodedStore) {
    val d = state.detail ?: return
    val depth = state.trail.size
    val focus = d.focus
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Key("Up one level", Modifier.weight(1f), selected = true) { store.backInside(depth - 1) }
        Key("Whole model", Modifier.weight(1f)) { store.backInside(0) }
    }
    key(d.key) {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (!d.close)GaugePanel(state, store)
            TimePanel(state, store)
            InstructorPanel(state, store)
            LensPanel(d)
            if (!d.close) TrayPanel()
            Type(state.model?.spec?.title.orEmpty(), 25, Ocean, true)
            Type("Pinch to open   /   Hold to go up   /   Drag grid to orbit", 21, Muted)
            if (depth > 1) Type(state.trail.dropLast(1).joinToString("   ›   ") { it.node.title }, 23, Muted)
            Type(d.node.title, 38, bold = true)
            Type(d.node.text, 24, Muted)
            Type(d.drawing.instruction, 23, Ocean, true)
            d.node.children.forEachIndexed { i, child ->
                val marker = if (child.children.isEmpty()) "" else "    ›"
                Key("0${i + 1}    ${child.title}$marker", Modifier.fillMaxWidth(), selected = i == d.selected) {
                    store.focusInside(i)
                }
            }
            Column(
                Modifier.fillMaxWidth().background(Ink, RoundedCornerShape(22.dp)).padding(21.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Type(focus.title, 31, Color.White, true)
                Type(focus.text, 25, Foam)
                if (focus.children.isNotEmpty()) {
                    Key("Explode inside", Modifier.fillMaxWidth(), primary = true, onClick = store::descend)
                } else {
                    Type("Finest detail   /   Try another element", 22, Foam, true)
                }
            }
        }
    }
}

@Composable
internal fun DetailControls(state: UiState, store: ExplodedStore, reset: () -> Unit) {
    val d = state.detail ?: return
    val count = d.node.children.size
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Key(if (d.close) "Zoom out" else "Assemble") { store.detailSpread(0f) }
        Slider(
            value = if (d.close) d.zoom else d.spread,
            onValueChange = store::detailSpread,
            modifier = Modifier.weight(1f).heightIn(min = 66.dp)
                .background(Muted, RoundedCornerShape(18.dp)).padding(horizontal = 14.dp),
            valueRange = 0f..1f,
        )
        Key(if (d.close) "Zoom in" else "Explode", primary = true) { store.detailSpread(1f) }
    }
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Key("Previous") { store.focusInside((d.selected + count - 1) % count) }
        Key("Next") { store.focusInside((d.selected + 1) % count) }
        if (d.focus.children.isNotEmpty()) Key("Go deeper", primary = true, onClick = store::descend)
        Key(if (d.close) "Show all" else "Isolate", selected = d.close, onClick = store::toggleDetailFocus)
        if (state.dial == null) {
            Key(if (d.running) "Pause" else "Run", selected = d.running) { store.playDetail() }
        } else {
            Key("Resume controls") { store.setDial(null) }
        }
        if (state.dial == null && !d.key.startsWith("song_")) {
            Key(if (d.slow) "0.25×" else "1×", selected = d.slow) { store.playDetail(speed = true) }
        }
        Key("Reset", onClick = reset)
        Key("All subjects") { store.showPanel(SidePanel.LAB) }
    }
}
