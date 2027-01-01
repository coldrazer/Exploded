package com.lennie.exploded.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lennie.exploded.domain.Bench
import com.lennie.exploded.domain.Diagnosis
import com.lennie.exploded.domain.FaultLab
import com.lennie.exploded.domain.RepairPhase
import com.lennie.exploded.state.ExplodedStore
import com.lennie.exploded.state.SidePanel
import com.lennie.exploded.state.UiState
import com.pico.spatial.ui.design.Text

internal val Paper = Color(0xFFF3F5F2)
internal val Ink = Color(0xFF102834)
internal val Muted = Color(0xFF45616B)
internal val Ocean = Color(0xFF006F70)
internal val Foam = Color(0xFFD2EDE7)
internal val Signal = Color(0xFFFFAC56)

@Composable
internal fun Type(text: String, size: Int, color: Color = Ink, bold: Boolean = false, lines: Int = Int.MAX_VALUE) {
    Type(text, size, color, bold, Modifier, lines)
}

@Composable
internal fun Type(
    text: String,
    size: Int,
    color: Color,
    bold: Boolean,
    modifier: Modifier,
    lines: Int = Int.MAX_VALUE,
) {
    Text(
        text,
        modifier = modifier,
        color = color,
        style = TextStyle(
            fontSize = size.sp,
            lineHeight = (size * 1.24f).sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
        ),
        maxLines = lines,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
internal fun Key(
    label: String,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    selected: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        modifier.clip(RoundedCornerShape(18.dp))
            .background(if (primary) Ocean else if (selected) Ink else Color(0xFFE2E8E7))
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 66.dp).padding(horizontal = 15.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Type(label, 23, if (primary || selected) Color.White else Ink, true, lines = 1)
    }
}

/** A recessed registration grid keeps fine edges legible against different room backgrounds. */
@Composable
internal fun DrawingBoard(state: UiState, slot: Int, feedback: String?, orbit: (Float, Float) -> Unit) {
    val spec = state.asset?.spec ?: state.detail?.scene ?: state.streamPreview ?: state.shownSpec
    Box(
        Modifier.width(1220.dp).height(1010.dp).clip(RoundedCornerShape(48.dp))
            .background(Brush.radialGradient(listOf(Color(0xFF325565), Color(0xFF102633))))
            .pointerInput(state.directHands) {
                if (state.directHands) detectDragGestures { _, delta -> orbit(delta.x, delta.y) }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val tick = size.width / 24
            val grid = Color.White.copy(alpha = 0.07f)
            for (i in -12..12) {
                val x = center.x + i * tick
                val y = center.y + i * tick
                drawLine(grid, Offset(x, 0f), Offset(x, size.height), 1.5f)
                drawLine(grid, Offset(0f, y), Offset(size.width, y), 1.5f)
                drawLine(
                    Signal,
                    Offset(x, size.height),
                    Offset(x, size.height - tick * if (i % 4 == 0) .32f else .15f),
                    3f,
                )
            }
            drawCircle(grid, tick * 7, style = Stroke(2f))
            drawCircle(grid, tick * 7.4f, style = Stroke(2f))
        }
        val subject = spec?.id
        val selected = spec?.parts?.find { it.id == state.selectedPartId }
        val note = state.asset?.let { a ->
            a.spec.parts.find { it.id == state.assetPart }?.name ?: "Pinch to inspect    /    Pull to separate"
        } ?: state.field?.legend ?: state.simulation?.message ?: state.detail?.let {
            "${it.selected + 1} / ${it.node.children.size}     ${it.focus.title}"
        } ?: state.experiment?.let {
            labNote(subject, it, songSlot = slot)
        } ?: if (selected != null && subject != "song") {
            selected.name
        } else {
            when (subject) {
                "song" -> {
                    val solo = spec.parts.find { it.id == state.selectedPartId }?.name ?: "Full mix"
                    if (slot < 0 && selected == null) {
                        "Pattern    /    Source    /    Envelope    /    Mix    /    Output"
                    } else if (slot < 0) {
                        "96 BPM     /     $solo"
                    } else {
                        "Step ${slot + 1} of 16     /     $solo"
                    }
                }
                "paper" -> "Study 01    /    Can four tracks leave gaps?"
                "golden_gate" -> "Deck    →    Suspenders    →    Cables    →    Towers"
                "computer" -> "Chassis    /    Compute    /    Power    /    Cooling"
                "jet_engine" -> "Intake    →    Compression    →    Combustion    →    Exhaust"
                else -> "Drag to rotate    /    Select a part to inspect"
            }
        }
        Type(feedback ?: note, 26, Foam, true, Modifier.align(Alignment.BottomCenter).padding(bottom = 46.dp))
        Column(
            Modifier.padding(horizontal = 46.dp, vertical = 30.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val count = spec?.parts?.size ?: 0
            val status = when {
                state.asset != null -> "LOCAL STUDIO"
                state.stepIndex != null -> "STEP ${(state.stepIndex ?: 0) + 1} / ${spec?.steps?.size}"
                state.streamPreview != null -> "BUILDING"
                state.diagnosis?.phase == RepairPhase.RESTORED -> "RESTORED"
                state.diagnosis != null -> "FAULT LAB"
                state.challenge != null -> "REASSEMBLY"
                else -> "EXPLODED VIEW"
            }
            if (state.detail != null) {
                Type("LEVEL ${state.trail.size}   /   $count ELEMENTS", 26, Signal, true)
            } else if (state.experiment != null) {
                Type("EXPERIMENT    /    ${labMetric(subject,state.bench)}", 26, Signal, true)
            } else {
                Type("$status    /    $count PARTS", 26, Signal, true)
            }
            Type(
                state.detail?.node?.title ?: state.experiment?.let {
                    labTitle(subject)
                } ?: spec?.title ?: "Opening workbench…",
                49,
                Color.White,
                true,
                lines = 1,
            )
        }
    }
}

@Composable
internal fun Navigation(state: UiState, store: ExplodedStore) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Canvas(Modifier.size(58.dp)) {
            val w = size.width
            repeat(3) {
                val y = (0.1f + it * 0.28f) * w
                val color = if (it == 0) Ocean else Ink
                drawLine(color, Offset(.08f * w, y), Offset(.5f * w, y + w * .20f), w * .12f)
                drawLine(color, Offset(.5f * w, y + .20f * w), Offset(.92f * w, y), w * .12f)
            }
        }
        Type("EXPLODED", 36, Ink, true, Modifier.weight(1f))
        if (state.model?.id in Bench.subjects && state.streamPreview == null &&
            state.freeExplore && state.diagnosis == null
        ) {
            Key("Lab", primary = true, onClick = { store.showPanel(SidePanel.EXPERIMENT) })
        }
        Key("Settings", selected = state.panel == SidePanel.SETTINGS) { store.showPanel(SidePanel.SETTINGS) }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        listOf(SidePanel.LAB, SidePanel.PARTS, SidePanel.MODEL, SidePanel.LEARN).forEach { tab ->
            Key(tab.label, Modifier.weight(if (tab == SidePanel.LAB) 1.3f else 1f), selected = state.panel == tab) {
                store.showPanel(tab)
            }
        }
    }
}

@Composable
internal fun LabTab(state: UiState, store: ExplodedStore) {
    val spec = state.shownSpec ?: return
    val part = spec.parts.find { it.id == state.selectedPartId }
    val lab = state.diagnosis
    val scroll = rememberScrollState()
    androidx.compose.runtime.LaunchedEffect(part?.id, lab?.phase, spec.id) { scroll.scrollTo(0) }
    Column(
        Modifier.fillMaxWidth().verticalScroll(scroll),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        when {
            lab != null -> CaseSheet(state, store, lab)
            part != null -> {
                val index = spec.steps.indexOfFirst { part.id in it.partIds }
                PartCard(state, part, (index + 1).takeIf { it > 0 }, store)
            }
            else -> {
                Type("Pull it apart", 39, bold = true)
                Type("By Christopher Guerrero", 24, Muted, false)
                if (state.directHands) Type("Pinch to open   /   Pull to move   /   Twist to turn", 21, Ocean, true)
                subjects.forEachIndexed { i, (id, title, subtitle) ->
                    val active = id == state.model?.id
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                            .background(if (active) Ink else Color.White)
                            .clickable(role = Role.Button) { store.openModel(id) }
                            .padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(21.dp),
                    ) {
                        Type("0${i + 1}", 29, if (active) Signal else Ocean, true)
                        Column(Modifier.weight(1f)) {
                            Type(title, 29, if (active) Color.White else Ink, true)
                            Type(subtitle, 22, if (active) Foam else Muted, false)
                        }
                        Type(if (active) "●" else "›", 29, if (active) Signal else Ocean, true)
                    }
                }
                if (state.showOnboarding) {
                    Body(
                        "Pinch a part to open it. Pull to move, twist to turn. Drag the grid to orbit.",
                        secondary = true,
                    )
                    Key("Got it", onClick = store::dismissOnboarding)
                } else {
                    Body(spec.summary, secondary = true)
                }
            }
        }
    }
}

internal val subjects = listOf(
    Triple("jet_engine", "Jet engine", "From intake to thrust"),
    Triple("golden_gate", "Golden Gate Bridge", "Follow the load path"),
    Triple("computer", "Computer", "Inside a desktop PC"),
    Triple("song", "Song", "Hear four separate tracks"),
    Triple("paper", "Research paper", "Trace a claim to its data"),
)

@Composable
internal fun PartsTab(state: UiState, store: ExplodedStore) {
    val spec = state.shownSpec ?: return
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Type(spec.title, 33, bold = true)
        Body(spec.summary)
        val headings = if (spec.id == "paper") spec.steps.map { it.partIds.first() } else emptyList()
        val ordered = if (headings.isEmpty()) spec.parts else spec.parts.sortedBy { it.id !in headings }
        ordered.forEachIndexed { i, p ->
            if (headings.isNotEmpty() && (i == 0 || i == headings.size)) {
                Type(if (i == 0) "Sections" else "Figures", 24, Ocean, true)
            }
            if (spec.id == "song" && i % 4 == 0) {
                Type(listOf("Patterns", "Sound sources", "Envelopes", "Mixers", "Outputs")[i / 4], 24, Ocean, true)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val number = if (headings.isEmpty() || i < headings.size) {
                    (i + 1).toString()
                } else {
                    val step = spec.steps.indexOfFirst { p.id in it.partIds }
                    "${step + 1}.${spec.steps[step].partIds.indexOf(p.id)}"
                }
                Key("$number    ${p.name}", Modifier.weight(1f)) { store.selectPart(p.id) }
                if (state.canDrill) {
                    Key(
                        "Inside",
                        primary = true,
                        modifier = Modifier.semantics {
                            contentDescription = "Explore ${p.name}"
                        },
                    ) { store.openInside(p.id) }
                }
            }
        }
    }
}

@Composable
internal fun FaultList(state: UiState, store: ExplodedStore) {
    Type("Fault Lab", 32, bold = true)
    Body("Spot a fault, test a component and restore motion. ${state.solved.size} of 4 solved.")
    FaultLab.cases.forEach { fault ->
        val title = state.library.find { it.id == fault.modelId }?.title ?: fault.title
        Key(title, Modifier.fillMaxWidth(), selected = fault.modelId in state.solved) { store.startCase(fault.modelId) }
    }
}

@Composable
private fun CaseSheet(state: UiState, store: ExplodedStore, lab: Diagnosis) {
    val spec = state.shownSpec ?: return
    val fault = lab.fault
    val part = spec.parts.find { it.id == state.selectedPartId }
    val index = FaultLab.cases.indexOf(fault)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Type("CASE  0${index + 1}", 23, Ocean, true, Modifier.weight(1f))
        Key("All cases", onClick = store::exitCase)
    }
    Type(fault.title, 39, bold = true)
    when (lab.phase) {
        RepairPhase.INSPECT -> {
            Body(fault.symptom)
            if (lab.clueVisible) Body(fault.clue, secondary = true) else Key("Show clue", onClick = store::revealClue)
            if (part == null) {
                Type("Select a part in 3D or below", 24, Ocean, true)
            } else {
                Type(part.name, 28, bold = true)
                if (part.id in lab.ruledOut) {
                    Body("This part passed. Check another component.")
                } else {
                    Key("Test part", Modifier.fillMaxWidth(), primary = true, onClick = store::testPart)
                }
                Body(part.function, secondary = true)
            }
            spec.parts.forEach { p ->
                val label = if (p.id in lab.ruledOut) "✓  ${p.name}" else p.name
                Key(label, Modifier.fillMaxWidth(), selected = p.id == part?.id) { store.selectPart(p.id) }
            }
        }
        RepairPhase.LOCATED -> {
            Type("Fault located", 26, Ocean, true)
            Type(part?.name.orEmpty(), 32, bold = true)
            Body(part?.failureEffect.orEmpty())
            Key("Repair and run", Modifier.fillMaxWidth(), primary = true, onClick = store::repair)
        }
        RepairPhase.RESTORED -> {
            Type("Repair complete", 27, Ocean, true)
            Body(fault.explanation)
            Body("${lab.ruledOut.size + 1} parts tested   /   ${state.solved.size} cases solved", secondary = true)
            val next = FaultLab.cases.drop(index + 1).plus(FaultLab.cases).firstOrNull { it.modelId !in state.solved }
            if (next != null) {
                Key("Next case", Modifier.fillMaxWidth(), primary = true) { store.startCase(next.modelId) }
            } else {
                Type("All four machines restored", 26, Ocean, true)
            }
            Key("Replay case") { store.startCase(fault.modelId) }
        }
    }
}
