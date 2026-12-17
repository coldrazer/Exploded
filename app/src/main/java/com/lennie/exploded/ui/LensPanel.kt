package com.lennie.exploded.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.lennie.exploded.domain.Detail
import com.lennie.exploded.domain.InspectionLens
import com.lennie.exploded.domain.Vec3

@Composable
internal fun LensPanel(d: Detail) {
    var open by remember { mutableStateOf(false) }
    Key(if (open) "Close lens" else "Inspection lens", selected = open) { open = !open }
    if (!open) return
    var level by remember(d.selected) { mutableIntStateOf(0) }
    var angle by remember(d.selected) { mutableIntStateOf(25) }
    var pan by remember(d.selected, level) { mutableStateOf(Offset.Zero) }
    val faces = remember(d.drawing, d.selected, angle) { InspectionLens.project(d, angle.toFloat()) }
    Type(d.focus.title, 28, bold = true)
    Type(InspectionLens.reference(d.key, level), 23, Ocean, true)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Key("−", Modifier.weight(1f)) { level = (level - 1).coerceAtLeast(0) }
        Key("Center", Modifier.weight(2f)) { pan = Offset.Zero }
        Key("Turn", Modifier.weight(2f)) { angle = (angle + 30) % 360 }
        Key("+", Modifier.weight(1f)) { level = (level + 1).coerceAtMost(5) }
    }
    Canvas(
        Modifier.fillMaxWidth().aspectRatio(1f).clip(CircleShape).background(Ink)
            .pointerInput(level, d.selected) {
                detectDragGestures { change, delta ->
                    change.consume()
                    val p = pan + delta / size.width.toFloat()
                    val limit = if (level < 4) .37f * (1 shl level) else .32f
                    pan = Offset(p.x.coerceIn(-limit, limit), p.y.coerceIn(-limit, limit))
                }
            },
    ) {
        val w = size.width
        val origin = center + pan * w
        val line = Stroke(width = w * .002f)
        if (level < 4) {
            val zoom = w * (1 shl level)
            fun map(v: Vec3) = origin + Offset(v.x, -v.y) * zoom
            val path = Path()
            for (face in faces) {
                val a = map(face.a)
                val b = map(face.b)
                val c = map(face.c)
                if (maxOf(a.x, b.x, c.x) < 0 || minOf(a.x, b.x, c.x) > w) continue
                if (maxOf(a.y, b.y, c.y) < 0 || minOf(a.y, b.y, c.y) > w) continue
                path.reset()
                path.moveTo(a.x, a.y)
                path.lineTo(b.x, b.y)
                path.lineTo(c.x, c.y)
                path.close()
                drawPath(path, Color(.18f + .45f * face.light, .36f + .57f * face.light, .48f + .5f * face.light))
                if (level >= 2) drawPath(path, Ink.copy(alpha = .45f), style = line)
            }
        } else if (d.key.startsWith("song_")) {
            for (i in -24 until 24) {
                val base = origin + Offset(i * w / 48, 0f)
                val sample = base + Offset(0f, InspectionLens.wave(i) * w * .24f)
                drawLine(Foam, base, sample, w * .003f)
                if (level == 5) drawCircle(Signal, w * .008f, sample)
            }
        } else {
            val paper = d.key.startsWith("paper_")
            val pitch = if (level == 4) w / 24 else w / 7
            for (i in -20..20) for (j in -20..20) {
                val offset = if (level == 4) .2f * kotlin.math.sin(i * 7f + j * 5f) else 0f
                val p = origin + Offset(i + (j and 1) * .5f + offset, j * .866f + offset) * pitch
                if ((center - p).getDistance() > w * .65f) continue
                if (level == 5) {
                    drawLine(Foam, p, p + Offset(pitch, 0f), pitch * .047f)
                    if (!paper) drawLine(Foam, p, p + Offset(.5f, .866f) * pitch, pitch * .047f)
                }
                drawCircle(if ((i + j) % 3 == 0) Signal else Foam, pitch * (if (level == 4).38f else .19f), p)
            }
        }
        drawCircle(Foam, w * .49f, style = line)
        drawLine(Signal, center - Offset(w * .04f, 0f), center + Offset(w * .04f, 0f), 3f)
        drawLine(Signal, center - Offset(0f, w * .04f), center + Offset(0f, w * .04f), 3f)
    }
    Type(
        if (level < 4) {
            "Drag to pan. Pinch the 3D model for the next assembly."
        } else {
            "Illustrative reference. No material measurement is implied."
        },
        22,
        Muted,
    )
}
