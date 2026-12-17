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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lennie.exploded.domain.Bench
import com.lennie.exploded.domain.Decoder
import com.lennie.exploded.domain.Engine
import com.lennie.exploded.domain.Score
import com.lennie.exploded.domain.Station
import com.lennie.exploded.domain.Study
import com.lennie.exploded.domain.Workload
import com.lennie.exploded.domain.percent
import com.lennie.exploded.domain.reading
import com.lennie.exploded.state.ExplodedStore
import com.lennie.exploded.state.SidePanel
import com.lennie.exploded.state.UiState
import com.pico.spatial.ui.design.Slider

private val tracks = listOf("Kick", "Hat", "Bass", "Lead")

internal fun labTitle(id: String?) = when (id) {
    "jet_engine" -> "Two-spool cycle"
    "computer" -> "Frame pipeline"
    "language_model" -> "Attention × prediction"
    "paper" -> "Rhythm replication"
    else -> "Afterglow   /   Sequencer"
}

internal fun labMetric(id: String?, b: Bench) = when (id) {
    "jet_engine" -> b.engine.thrust?.let {
        "${it.reading()} kN STATIC   •   ${b.engine.pressure.reading()}× PRESSURE"
    } ?: "NO CORE EXPANSION   /   CYCLE LIMIT"
    "computer" -> "${b.pc.fps.reading()} FPS   •   ${b.pc.frame.reading()} ms   •   ${b.pc.limit.uppercase()} LIMIT"
    "language_model" -> "${b.decoder.tokens.joinToString(" ")}    /    H = ${b.decoder.entropy.reading()} bits"
    "song" -> "96 BPM    /    ${b.score.tracks.sumOf { Integer.bitCount(it) }} STARTS PER BAR"
    else -> if (b.study.histogram) "4,096 PHASE SHIFTS" else "ONSET COUNTS    /    ONE BAR"
}

internal fun labNote(id: String?, b: Bench, songSlot: Int) = when (id) {
    "jet_engine", "computer" -> if (b.isolate) {
        val stations = if (id == "jet_engine") b.engine.stations else b.pc.stations
        "${stations[b.station].label}    /    Drag to rotate and tilt"
    } else if (id == "jet_engine") {
        "Core flow   /   Hot gas   /   Bypass spiral"
    } else {
        "Storage    →    RAM    →    CPU    →    PCIe    →    GPU"
    }
    "language_model" -> b.decoder.words.joinToString("                    ")
    "song" -> if (songSlot < 0) {
        "Tap any pad to edit   /   Drag to turn"
    } else {
        "${tracks[b.row]}    /    Step ${songSlot + 1} of 16"
    }
    else -> if (b.study.histogram) {
        "Coverage  0 – 16    /    Height = frequency"
    } else {
        "Step 1 – 16    /    Height = simultaneous starts"
    }
}

@Composable
private fun Options(labels: List<String>, active: Int, change: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        labels.forEachIndexed { i, label ->
            Key(label, Modifier.weight(1f), selected = i == active) { change(i) }
        }
    }
}

@Composable
private fun Dial(name: String, value: String, change: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Type(name, 24, Muted, true, Modifier.weight(1f))
        Key("−", Modifier.semantics { contentDescription = "Decrease $name" }) { change(-1) }
        Type(value, 26, Ink, true)
        Key("+", Modifier.semantics { contentDescription = "Increase $name" }) { change(1) }
    }
}

@Composable
private fun Reading(title: String, value: String, detail: String) {
    Column(
        Modifier.fillMaxWidth().background(Ink, RoundedCornerShape(22.dp)).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Type(title, 24, Foam, true)
        Type(value, 36, Color.White, true)
        Type(detail, 23, Foam)
    }
}

@Composable
private fun Probe(stations: List<Station>, b: Bench, store: ExplodedStore) {
    val s = stations[b.station]
    Reading("${b.station + 1} / ${stations.size}    ${s.label}", s.value, s.explanation)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Key("Previous") { store.probe((b.station + stations.lastIndex) % stations.size) }
        Key("Next station", primary = true) { store.probe((b.station + 1) % stations.size) }
        Key(
            if (b.isolate) "Show all" else "Isolate",
            selected = b.isolate,
        ) { store.adjust { it.copy(isolate = !it.isolate) } }
    }
}

@Composable
internal fun LabPanel(state: UiState, store: ExplodedStore) {
    val b = state.experiment ?: return
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        when (state.model?.id) {
            "jet_engine" -> {
                val e = b.engine
                fun engine(x: Engine) = store.adjust { it.copy(engine = x) }
                Type("Engine test stand", 35, bold = true)
                if (e.thrust == null) {
                    Type(
                        "Core pressure is below ambient. Reduce bypass or increase compressor efficiency.",
                        23,
                        Ocean,
                        true,
                    )
                }
                Probe(e.stations, b, store)
                Options(listOf("Idle", "Mid", "Max"), listOf(25, 75, 100).indexOf(e.throttle)) {
                    engine(e.copy(throttle = listOf(25, 75, 100)[it]))
                }
                Dial(
                    "Throttle",
                    "${e.throttle}%",
                ) { engine(e.copy(throttle = (e.throttle + 5 * it).coerceIn(25, 100))) }
                Dial("Bypass", "${e.bypass} ∶ 1") { engine(e.copy(bypass = (e.bypass + it).coerceIn(1, 8))) }
                Dial(
                    "Compressor η",
                    "${e.efficiency}%",
                ) { engine(e.copy(efficiency = (e.efficiency + 2 * it).coerceIn(80, 94))) }
                Type("Static cycle  /  Simplified", 25, Ocean, true)
                Type(
                    "Thrust = core flow × core speed + bypass flow × bypass speed. Try a " +
                        "higher bypass ratio and inspect the LP turbine.",
                    24,
                )
                Type(
                    "Air only, fixed heat capacity, ideal expansion and 90% turbine " +
                        "efficiency. Motion is slowed for inspection.",
                    22,
                    Muted,
                )
            }
            "computer" -> {
                val p = b.pc
                fun pc(x: Workload) = store.adjust { it.copy(pc = x) }
                Type("Frame profiler", 35, bold = true)
                Probe(p.stations, b, store)
                val sizes = listOf(1080, 1440, 2160)
                Options(listOf("1080p", "1440p", "4K"), sizes.indexOf(p.pixels)) { pc(p.copy(pixels = sizes[it])) }
                Dial(
                    "Draw calls",
                    p.drawCalls.toString(),
                ) { pc(p.copy(drawCalls = (p.drawCalls + it * 500).coerceIn(500, 8000))) }
                Dial("Assets", "${p.stream} MB") { pc(p.copy(stream = (p.stream + it * 6).coerceIn(0, 60))) }
                Options(listOf("Single channel", "Dual channel"), p.channels - 1) { pc(p.copy(channels = it + 1)) }
                Key("Find bottleneck", Modifier.fillMaxWidth(), primary = true) {
                    store.probe(p.stations.indexOfFirst { it.id == p.limit })
                }
                Type("Synthetic workload", 25, Ocean, true)
                Type(
                    "Overlapped frame time = slowest stage. A serial pass takes " +
                        "${p.costs.values.sum().reading()} ms. Compare both with an 11.1 ms budget at 90 Hz.",
                    24,
                )
                Type("These are estimates for the desktop model, independent of headset performance.", 22, Muted)
            }
            "language_model" -> {
                val d = b.decoder
                fun decoder(x: Decoder) = store.adjust { it.copy(decoder = x) }
                val q = d.query
                val k = d.key
                Type("Attention microscope", 34, bold = true)
                Reading(
                    "Q${q + 1}  ${d.tokens[q]}   →   K${k + 1}  ${d.tokens[k]}",
                    if (d.causal && k > q) "Masked" else d.weights[q][k].percent(),
                    "Q · K = ${d.dot(
                        q,
                        k,
                    ).reading()}    /    Value mix = ${d.context.reading()}\n" +
                        "Top candidate   ${d.words[d.best]}  ${d.probs[d.best].percent()}",
                )
                Options(listOf("Cat", "Dog"), if (d.dog) 1 else 0) { decoder(d.copy(dog = it == 1)) }
                Options(
                    listOf("Content head", "Local head"),
                    if (d.local) 1 else 0,
                ) { decoder(d.copy(local = it == 1)) }
                Options(listOf("Causal", "Unmasked"), if (d.causal) 0 else 1) { decoder(d.copy(causal = it == 0)) }
                Dial("Temperature", (d.temperature / 10.0).reading()) {
                    decoder(d.copy(temperature = (d.temperature + 2 * it).coerceIn(2, 20)))
                }
                Dial("Query row", "${q + 1}") { decoder(d.copy(query = (q + 5 + it) % 5)) }
                Dial("Key column", "${k + 1}") { decoder(d.copy(key = (k + 5 + it) % 5)) }
                Type("Toy head  /  Two dimensions", 25, Ocean, true)
                Type(
                    "Rows query columns in prompt order. Depth encodes attention. Each row " +
                        "uses softmax(QKᵀ / √2) after masking. Unmask row 1 to expose future information.",
                    24,
                )
                Type(
                    "Tap a lower bar for its probability. Temperature scales only output " +
                        "logits. Higher entropy H means less certainty. Weights are hand-designed.",
                    24,
                    Muted,
                )
            }
            "song" -> {
                val s = b.score
                val r = b.row
                val c = b.column
                fun score(x: Score) = store.adjust { it.copy(score = x) }
                Type("Step editor", 35, bold = true)
                Reading(
                    "${tracks[r]}   /   Step ${c + 1}   /   ${if (s.hit(r,c)) "On" else "Off"}",
                    "${s.starts(r).size} starts per bar",
                    listOf(
                        "Sine oscillator with a falling pitch and exponential decay.",
                        "Differenced noise emphasizes the high frequencies. Decay constant ≈ 22 ms.",
                        "Root and fifth pattern with a second harmonic at 27% amplitude.",
                        "Five-note phrase per chord with detuned second and third harmonics.",
                    )[r],
                )
                Options(tracks, r) { row -> store.adjust { it.copy(row = row) } }
                Dial("Step", "${c + 1}") { delta -> store.adjust { it.copy(column = (c + 16 + delta) % 16) } }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Key("Toggle hit", primary = true) { store.probe(16 * r + c) }
                    Key(if (s.solo == r) "Full mix" else "Solo") { score(s.copy(solo = if (s.solo == r) null else r)) }
                    Key("Clear row") { score(s.copy(tracks = s.tracks.mapIndexed { i, v -> if (i == r) 0 else v })) }
                }
                Dial(
                    "Level",
                    "${s.levels[r]}%",
                ) { n ->
                    score(
                        s.copy(
                            levels = s.levels.mapIndexed { i, v -> if (i == r)(v + n * 10).coerceIn(0, 100) else v },
                        ),
                    )
                }
                Dial(
                    "Pan L / R",
                    s.pans[r].toString(),
                ) { n ->
                    score(
                        s.copy(pans = s.pans.mapIndexed { i, v -> if (i == r)(v + n * 25).coerceIn(-100, 100) else v }),
                    )
                }
                Type(
                    "Tap 3D pads to edit all four bars. The paper lab uses these note " +
                        "starts, independent of level and solo. Outside Lab you hear the original.",
                    24,
                    Muted,
                )
                Key("Restore score") { score(Score()) }
            }
            "paper" -> {
                val s = b.study
                val e = s.analyze(b.score)
                fun study(x: Study) = store.adjust {
                    it.copy(study = x, column = if (x.histogram) x.analyze(it.score).coverage else 0)
                }
                Type("Test the claim", 35, bold = true)
                Reading(
                    if (b.score.tracks == Score().tracks) "Original score" else "Edited score",
                    "${e.coverage} of 16 occupied",
                    "${e.counts.sum()} starts  •  ${e.collisions} overlaps  •  ${16 - e.coverage} gaps\n" +
                        "Null mean ${e.mean.reading()}  •  Upper tail ${e.tail.percent()}",
                )
                Options(
                    listOf("Onsets", "Null distribution"),
                    if (s.histogram) 1 else 0,
                ) { study(s.copy(histogram = it == 1)) }
                Type("Exclude one instrument", 24, Muted, true)
                Options(tracks, s.excluded ?: -1) { study(s.copy(excluded = if (s.excluded == it) null else it)) }
                Dial("Bass shift", "${s.shift} / 16") { study(s.copy(shift = (16 + s.shift + it) % 16)) }
                Key("Reset analysis", Modifier.fillMaxWidth()) { study(Study()) }
                Type("Do these layers cover more time slots than a phase shift would predict?", 26, Ocean, true)
                Type(
                    "Hold the kick fixed. Rotate the other tracks independently by 0–15 " +
                        "steps. Count occupied slots for each of 16³ alignments.",
                    24,
                )
                Type(
                    "The upper tail is the fraction at least as dense as observed. This " +
                        "tests one bar under circular shifts. A gap means no new note, even if a note rings.",
                    24,
                    Muted,
                )
            }
        }
    }
}

@Composable
internal fun LabDock(state: UiState, store: ExplodedStore, reset: () -> Unit) {
    val b = state.bench
    val id = state.model?.id
    val song = id == "song"
    val machine = id == "jet_engine" || id == "computer"
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Key(if (b.isolate) "Zoom out" else if (machine) "Assemble" else "Compact") { store.snap(0f) }
        Slider(
            value = state.explode,
            onValueChange = store::setExplode,
            modifier = Modifier.weight(1f).heightIn(min = 66.dp)
                .background(Muted, RoundedCornerShape(18.dp)).padding(horizontal = 14.dp),
            valueRange = 0f..1f,
        )
        Key(if (b.isolate) "Zoom in" else if (machine) "Explode" else "Expand", primary = true) { store.snap(1f) }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (machine || song) {
            Key(
                when {
                    song && state.muted -> "Unmute"
                    state.view.motionOn -> "Stop"
                    song -> "Play song"
                    else -> "Run"
                },
                primary = true,
            ) {
                if (song && state.muted) store.toggleMute() else store.view.toggleMotion()
            }
        }
        val hint = when (id) {
            "language_model" -> b.decoder.run {
                "${words[b.column]}   /   logit ${logits[b.column].reading()}    →    ${probs[b.column].percent()}"
            }
            "paper" -> b.study.analyze(b.score).run {
                if (b.study.histogram) {
                    "${b.column} occupied    /    ${distribution[b.column]} of 4,096"
                } else {
                    "Step ${b.column + 1}    /    ${counts[b.column]} starts"
                }
            }
            "song" -> "${tracks[b.row]}    /    ${b.score.solo?.let { "Solo " + tracks[it] } ?: "Stereo mix"}"
            else -> if (b.isolate) "Drag to rotate and tilt" else "Tap a part to probe it"
        }
        Type(hint, 24, Ink, true, Modifier.weight(1f), 1)
        if (id == "paper" || id == "language_model") {
            Key("Next bar") {
                val count = if (id == "language_model") 5 else if (b.study.histogram) 17 else 16
                store.adjust { it.copy(column = (it.column + 1) % count) }
            }
        }
        Key("Reset view", onClick = reset)
        Key("Exit lab", selected = true) { store.showPanel(SidePanel.LAB) }
    }
}
