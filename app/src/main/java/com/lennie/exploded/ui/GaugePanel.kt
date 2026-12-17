package com.lennie.exploded.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import com.lennie.exploded.domain.Gauge
import com.lennie.exploded.domain.RealScale
import com.lennie.exploded.domain.Vec3
import com.lennie.exploded.state.ExplodedStore
import com.lennie.exploded.state.UiState
import com.lennie.exploded.state.lessonScene
import com.pico.spatial.ui.design.Slider
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
internal fun GaugePanel(s: UiState, store: ExplodedStore) {
    val spec = s.lessonScene ?: return
    val tray = LocalTray.current ?: return
    val director = tray.director
    val ruler = s.ruler
    Key(if (ruler == null)"Measure" else "Exit measure", selected = ruler != null) {
        store.measure(if (ruler == null)Gauge(spec.id) else null)
    }
    if (ruler == null)return
    val parts = ruler.ids.mapNotNull { id -> spec.parts.find { it.id == id } }
    var poses by remember(ruler) { mutableStateOf(ruler.ids.mapNotNull(director::shown)) }
    LaunchedEffect(ruler) {
        while (true) {
            poses = ruler.ids.mapNotNull(director::shown)
            delay(150)
        }
    }
    val boxes = parts.map { tray.scene.primary.bounds(it.id) ?: Gauge.Bounds(Vec3.ZERO, Gauge.size(it)) }
    var unit by remember { mutableStateOf("mm") }
    val real = RealScale.info(spec, 1f, 1f)?.lifeScale
    val scale = if (unit == "in")39.37008f else if (unit == "mm")1000f else 1f
    fun length(v: Float) = String.format(Locale.US, "%.2f", v * scale)
    Type("Pinch A and B for distance, then C for angle ABC.", 23, Ocean, true)
    Row {
        for (u in listOf("mm", "in", "m"))Key(u, selected = unit == u) { unit = u }
        Key("Clear") { store.measure(Gauge(spec.id)) }
    }
    Type("Diagram units · $unit", 22, Muted)
    Type(parts.joinToString(" → ") { it.name }, 24, bold = true)
    boxes.firstOrNull()?.let {
        val size = it.size
        Body("A bounds  ${length(size.x)} × ${length(size.y)} × ${length(size.z)}")
    }
    if (poses.size >= 2 && parts.size >= 2) {
        val dist = (poses[1].position - poses[0].position).length()
        val a = boxes[0].at(poses[0])
        val b = boxes[1].at(poses[1])
        val gap = if ((a.position - b.position).length() < 1e-6f) {
            "same center"
        } else {
            length(Gauge.gap(a, b, boxes[0].size, boxes[1].size))
        }
        Body("Centers  ${length(dist)}    ·    Projected box gap  $gap")
        if (real != null)Type("Scaled center estimate  ${length(dist * real)} $unit", 21, Muted)
        if (poses.size == 3) {
            val angle = Gauge.angle(poses[0].position, poses[1].position, poses[2].position)
            Body(if (angle == null)"Choose distinct centers" else String.format(Locale.US, "Angle  %.1f°", angle))
        }
    }
    val d = s.detail ?: return
    val part = parts.firstOrNull() ?: spec.parts[d.selected]
    var cut by remember(part.id) { mutableFloatStateOf(.5f) }
    val span = tray.scene.primary.bounds(part.id)?.size ?: Gauge.size(part)
    val lines = remember(part.id, cut) {
        d.drawing.layers(part).values.flatMap { Gauge.section(it, span.z * (cut - .5f)) }
    }
    Type("Section through ${part.name}  ·  ${(cut * 100).toInt()}%", 22, Ocean)
    Slider(value = cut, onValueChange = { cut = it }, modifier = Modifier.fillMaxWidth())
    Canvas(Modifier.fillMaxWidth().height(250.dp).background(Ink)) {
        val m = .94f * minOf(size.width / span.x, size.height / span.y)
        fun map(v: Vec3) = center + Offset(v.x, -v.y) * m
        lines.forEach { (a, b) -> drawLine(Foam, map(a), map(b), 3f) }
    }
}
