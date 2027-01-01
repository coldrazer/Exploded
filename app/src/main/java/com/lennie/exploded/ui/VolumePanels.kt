package com.lennie.exploded.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.lennie.exploded.domain.ChallengeEngine
import com.lennie.exploded.domain.Fields
import com.lennie.exploded.domain.Part
import com.lennie.exploded.domain.PoseEngine
import com.lennie.exploded.domain.RealScale
import com.lennie.exploded.domain.SceneSpec
import com.lennie.exploded.state.Backdrop
import com.lennie.exploded.state.ChallengeUi
import com.lennie.exploded.state.ExplodedStore
import com.lennie.exploded.state.Generation
import com.lennie.exploded.state.RoomWalk
import com.lennie.exploded.state.SidePanel
import com.lennie.exploded.state.Tabletop
import com.lennie.exploded.state.TourUi
import com.lennie.exploded.state.UiState
import com.lennie.exploded.state.ViewController
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.ButtonDefaults
import com.pico.spatial.ui.design.Slider
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.TextField
import kotlinx.coroutines.delay

/** Docked under the model. Shows whichever control set fits the moment: free, steps, tour, challenge. */
@Composable
fun ControlsStrip(state: UiState, store: ExplodedStore, onResetView: () -> Unit) {
    state.roomWalk?.let { walk ->
        val vertical = walk.room == Backdrop.ELECTRONICS
        val recording = walk.room == Backdrop.RECORDING
        val buttons: @Composable () -> Unit = {
            if (vertical || recording || walk.room == Backdrop.LIBRARY || !walk.touring) {
                fun current() = walk.sample(System.nanoTime())
                Key("Turn L") { store.walkRoom(current().turn(-1)) }
                Key("Left") { store.walkRoom(current().step(0f, -.32f)) }
                Key("Forward") { store.walkRoom(current().step(.32f, 0f)) }
                Key("Back") { store.walkRoom(current().step(-.32f, 0f)) }
                Key("Right") { store.walkRoom(current().step(0f, .32f)) }
                Key("Turn R") { store.walkRoom(current().turn(1)) }
            }
            Key(if (walk.touring) "Stop" else "Walk around", primary = true) {
                val now = System.nanoTime()
                store.walkRoom(if (walk.touring) walk.sample(now) else RoomWalk(room = walk.room, started = now))
            }
            Key(if (state.explode > .5f) "Assemble" else "Explode") {
                store.setExplode(if (state.explode > .5f) 0f else 1f)
            }
            if (recording) {
                val label = if (state.muted) "Unmute" else if (state.songRequested) "Stop song" else "Play song"
                Key(label) {
                    if (state.muted) store.toggleMute() else store.view.toggleMotion()
                }
            }
            Key("Home") { store.walkRoom(RoomWalk(room = walk.room)) }
            Key("Exit walk") { store.walkRoom(null) }
        }
        if (vertical) {
            Column(
                modifier = Modifier.panel(238.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Space.sm),
            ) { buttons() }
        } else {
            val width = when {
                recording -> 1640.dp
                walk.room == Backdrop.LIBRARY -> 1450.dp
                walk.touring -> Sizes.controlsWidth
                else -> 1450.dp
            }
            Row(Modifier.panel(width), horizontalArrangement = Arrangement.spacedBy(Space.sm)) { buttons() }
        }
        return
    }
    Column(modifier = Modifier.panel(Sizes.controlsWidth), verticalArrangement = Arrangement.spacedBy(Space.md)) {
        if (state.studio) {
            if (state.asset == null) {
                Body("Open a file or build a stack from the Studio panel.")
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.sm),
                ) {
                    Key("Assemble") { store.spreadAsset(0f) }
                    Slider(
                        value = state.assetSpread,
                        onValueChange = store::spreadAsset,
                        modifier = Modifier.weight(1f),
                    )
                    Key("Separate") { store.spreadAsset(1f) }
                    Key("Reset view") { onResetView() }
                }
            }
            return@Column
        }
        val model = state.model
        val running = state.generation as? Generation.Running
        val spec = state.shownSpec ?: model?.spec
        when {
            running != null && state.streamPreview != null -> {
                SectionTitle("Building \"${running.prompt}\"")
                Body(
                    "${state.streamPreview.parts.size} parts so far. Claude adds each one as it designs it.",
                    secondary = true,
                )
            }
            model == null && state.modelError != null -> Banner(state.modelError, isError = true)
            model == null || spec == null -> Body("Opening the Library…", secondary = true)
            else -> {
                val challenge = state.challenge
                val tour = state.tour
                val step = state.stepIndex
                when {
                    state.training != null -> {
                        SectionTitle("Academy   /   " + spec.title)
                        Key("Leave mission") { store.exitMission() }
                    }
                    state.detail != null -> DetailControls(state, store, onResetView)
                    state.experiment != null -> LabDock(state, store, onResetView)
                    challenge != null -> ChallengeControls(challenge, spec, store)
                    tour != null -> TourControls(tour, state, store)
                    step != null -> StepControls(spec, step, store)
                    else -> FreeControls(state, spec, store, onResetView)
                }
            }
        }
    }
}

@Composable
private fun FreeControls(state: UiState, spec: SceneSpec, store: ExplodedStore, onResetView: () -> Unit) {
    val v = state.view
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
        Key("Assemble", selected = state.explode == 0f) { store.snap(0f) }
        Slider(
            value = state.explode,
            onValueChange = store::setExplode,
            modifier = Modifier.weight(1f).heightIn(min = Sizes.target)
                .background(Muted, RoundedCornerShape(18.dp)).padding(horizontal = Space.md),
            valueRange = 0f..1f,
        )
        Key("Explode", primary = true) { store.snap(1f) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (state.dial != null) {
            Key("Resume controls") { store.setDial(null) }
        } else if (spec.id == "song") {
            Key(if (state.muted) "Unmute" else if (state.songRequested) "Stop" else "Play song", primary = true) {
                if (state.muted) store.toggleMute() else store.view.toggleMotion()
            }
            if (state.selectedPartId != null) Key("Full mix", onClick = store::clearSelection)
        } else if (spec.motion != null) {
            Key(if (v.motionOn) "Stop" else "Run", selected = v.motionOn, onClick = store.view::toggleMotion)
        }
        if (state.diagnosis == null) {
            when (spec.id) {
                "jet_engine" -> Key("Diagnose", primary = true) { store.startCase(spec.id) }
                "song" -> Key("Tracks") { store.showPanel(SidePanel.PARTS) }
                "golden_gate", "paper" -> {
                    val name = if (spec.id == "paper") "Read study" else "Load path"
                    Key(name, primary = true) {
                        store.clearSelection()
                        store.selectPart(spec.parts.first().id)
                    }
                }
                else -> Key("Inspect") { store.showPanel(SidePanel.PARTS) }
            }
            Key("Walkthrough", onClick = store::enterSteps)
            Key("Tour", onClick = store.tour::start)
            Key("Rebuild", onClick = store.challenge::start)
        }
        Key("Labels", selected = v.labels, onClick = store.view::toggleLabels)
        Key("Reset", onClick = onResetView)
    }
}

@Composable
internal fun ViewTools(state: UiState, store: ExplodedStore) {
    val v = state.view
    val spec = state.model?.spec ?: return
    Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        Key("Cutaway", selected = v.cutaway != null, onClick = store.view::toggleCutaway)
        Key("Pull parts", selected = v.pullMode, onClick = store.view::togglePullMode)
        if (spec.realSizeMeters != null) Key("Real size", selected = v.lifeSize, onClick = store.view::toggleLifeSize)
    }
    if (state.directHands) {
        SectionTitle("Scientific overlays")
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Fields.options(spec.id).forEach { name ->
                Key(name, selected = state.layer == name) { store.setLayer(if (state.layer == name)null else name) }
            }
        }
        state.field?.let { field ->
            Body(field.legend)
            Body("Cool to warm · relative intensity or path order. Edit inputs in Lab.", secondary = true)
        }
    }
    if (state.canDrill) {
        Key("Assembly physics", selected = state.physical) { store.togglePhysics() }
        if (state.physical) Body("Assemble first. Pull along the joint to release it. Nearby pieces resist contact.")
    }
    Key("On a table", selected = v.tabletop != Tabletop.OFF) {
        if (v.tabletop == Tabletop.OFF) store.view.requestTabletop() else store.view.exitTabletop()
    }
    if (v.motionOn && spec.motion != null) {
        Body("Motion speed")
        Slider(
            value = v.motionSpeed,
            onValueChange = store.view::setMotionSpeed,
            valueRange = ViewController.MIN_SPEED..ViewController.MAX_SPEED,
        )
    }
    v.cutaway?.let { cut ->
        Body("Cut depth")
        Slider(value = cut, onValueChange = store.view::setCutaway)
    }
    if (v.pullMode) {
        Body("Drag a part to pull it out along its path.")
        Key("Snap back", onClick = store.view::releasePulls)
    }
}

@Composable
private fun StepControls(spec: SceneSpec, step: Int, store: ExplodedStore) {
    val k = PoseEngine.clampStep(spec, step)
    val caption = spec.steps.getOrNull(k)?.caption.orEmpty()
    Body("Step ${k + 1} of ${spec.steps.size}: $caption")
    Row(horizontalArrangement = Arrangement.spacedBy(Space.md)) {
        Button(onClick = store::previousStep, enabled = k > 0) { Text("Back") }
        Button(onClick = store::nextStep, enabled = k < spec.steps.size - 1) { Text("Next") }
        Button(onClick = store::exitSteps, size = ButtonDefaults.Small) { Text("Done") }
    }
}

/** Narrated tour (add-on 13): the caption is the line being spoken, or the only narration if muted. */
@Composable
private fun TourControls(tour: TourUi, state: UiState, store: ExplodedStore) {
    val stop = tour.stop
    Caption("Tour · ${tour.index + 1} of ${tour.stops.size}${if (tour.speaking) " · speaking" else ""}")
    if (stop != null && (state.a11y.captions || state.muted || !tour.speaking)) Body(stop.text)
    Row(horizontalArrangement = Arrangement.spacedBy(Space.md)) {
        Button(onClick = store.tour::previous, enabled = tour.index > 0) { Text("Back") }
        if (tour.playing) {
            Button(onClick = store.tour::pause) { Text("Pause") }
        } else {
            Button(
                onClick = store.tour::resume,
            ) { Text(if (tour.index >= tour.stops.size - 1) "Replay last" else "Play") }
        }
        Button(onClick = store.tour::next, enabled = tour.index < tour.stops.size - 1) { Text("Next") }
        Button(onClick = store.tour::stop, size = ButtonDefaults.Small) { Text("End tour") }
    }
}

/** Reassembly challenge (add-on 8). */
@Composable
private fun ChallengeControls(ui: ChallengeUi, spec: SceneSpec, store: ExplodedStore) {
    val s = ui.state
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(s.startedAtMs, s.finished) {
        while (!s.finished) {
            now = System.currentTimeMillis()
            delay(500)
        }
    }
    val seconds = ChallengeEngine.elapsedSeconds(s, now)
    if (s.finished && ui.score != null) {
        SectionTitle("Rebuilt in ${seconds}s · ${"★".repeat(ui.stars ?: 1)}${"☆".repeat(3 - (ui.stars ?: 1))}")
        Body("Score ${ui.score} · ${s.mistakes} wrong picks${ui.best?.let { " · best $it" }.orEmpty()}")
        Row(horizontalArrangement = Arrangement.spacedBy(Space.md)) {
            Button(onClick = store.challenge::start) { Text("Play again") }
            Button(onClick = store.challenge::quit, size = ButtonDefaults.Small) { Text("Done") }
        }
        return
    }
    val stepParts = s.steps.getOrNull(s.stepIndex).orEmpty()
    val caption = spec.steps.firstOrNull { it.partIds.toSet() == stepParts }?.caption
    Body(
        "Rebuild it: select the parts in assembly order. " +
            "${s.placedCount} of ${s.totalToPlace} placed · ${seconds}s · ${s.mistakes} wrong",
    )
    caption?.let { Caption("Next: $it") }
    when (ui.last) {
        ChallengeEngine.Outcome.WRONG -> Body(
            if (ChallengeEngine.hints(
                    s,
                ).isNotEmpty()
            ) {
                "Not yet. The glowing parts go next."
            } else {
                "Not yet. That part goes on later."
            },
            secondary = true,
        )
        ChallengeEngine.Outcome.STEP_COMPLETE -> Body("Step done.", secondary = true)
        else -> Unit
    }
    Button(onClick = store.challenge::quit, size = ButtonDefaults.Small) { Text("Give up") }
}

/** Opens beside the selected part: what it does, ask about it, and what happens if it fails. */
@Composable
fun PartCard(state: UiState, part: Part?, stepNumber: Int?, store: ExplodedStore) {
    if (part == null) return
    val ask = state.ask.takeIf { it.partId == null || it.partId == part.id }
    val whatIf = state.whatIf?.takeIf { it.partId == part.id }
    val spec = state.shownSpec ?: state.model?.spec
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Key("Back to parts") { store.showPanel(SidePanel.PARTS) }
        Type(part.name, 36, bold = true)
        if (state.canDrill) {
            Key("Explode inside", Modifier.fillMaxWidth(), primary = true) { store.openInside(part.id) }
        }
        if (spec?.id == "song") {
            val track = spec.parts.firstOrNull { it.id == part.id.substringBefore('_') }
            Type("SOLO    /    ${track?.name ?: part.name}", 23, Ocean, true)
        }
        if (spec?.id == "paper") {
            val section = spec.steps.indexOfFirst { part.id in it.partIds }
            if (section >= 0) {
                val ids = spec.steps[section].partIds
                val figure = ids.indexOf(part.id)
                val position = if (figure == 0) "Overview" else "Figure ${section + 1}.$figure"
                Type("Section ${section + 1} of ${spec.steps.size}    /    $position", 22, Muted)
            }
        } else if (stepNumber != null) {
            Type("Step $stepNumber", 22, Muted)
        }
        if (spec != null && spec.id in setOf("paper", "golden_gate", "song")) {
            val i = spec.parts.indexOfFirst { it.id == part.id }
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                if (i > 0) Key("Previous") { store.selectPart(spec.parts[i - 1].id) }
                if (i in 0 until spec.parts.lastIndex) {
                    Key("Next", primary = true) { store.selectPart(spec.parts[i + 1].id) }
                } else if (spec.id == "paper") {
                    Key("Hear the data", primary = true) { store.openModel("song") }
                }
            }
        }
        Body(part.function)
        Type(if (spec?.id == "paper") "Why it matters" else "Without it", 23, Ocean, true)
        Body(part.failureEffect)
        if (spec?.id == "paper" && state.canDrill) {
            Key("Test in Lab") {
                store.showPanel(SidePanel.EXPERIMENT)
                if (part.id in setOf("shifts", "tail")) {
                    store.adjust { bench ->
                        val study = bench.study.copy(histogram = true)
                        bench.copy(study = study, column = study.analyze(bench.score).coverage)
                    }
                } else {
                    store.adjust { it.copy(study = it.study.copy(histogram = false)) }
                }
            }
        }

        if (ask != null && state.generationConfigured) {
            TextField(
                value = ask.question,
                onValueChange = store.parts::setQuestion,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Ask about the ${part.name.lowercase()}…") },
                supportingText = ask.error?.let { msg -> { Text(msg) } },
                isError = ask.error != null,
                enabled = !ask.loading,
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { store.parts.ask() }),
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(Space.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = store.parts::ask,
                    enabled = !ask.loading && ask.question.isNotBlank(),
                    size = ButtonDefaults.Small,
                ) {
                    Text(if (ask.loading) "Asking…" else "Ask")
                }
                Button(
                    onClick = { store.parts.whatIf() },
                    enabled = whatIf?.loading != true,
                    size = ButtonDefaults.Small,
                ) {
                    Text(if (whatIf?.loading == true) "Tracing…" else "What if it fails?")
                }
            }
            ask.answer?.let { a ->
                if (ask.offline) Caption("Offline, so this is from the model's own notes")
                Body(a.answer)
            }
        }
        whatIf?.let { w ->
            w.error?.let { Banner(it, isError = true) }
            w.chain?.let { chain ->
                Caption(if (chain.offline) "Failure chain (offline)" else "Failure chain")
                Body(chain.summary)
                chain.links.take(w.revealed).forEachIndexed { i, link ->
                    val name = spec?.parts?.firstOrNull { it.id == link.partId }?.name ?: link.partId
                    Body("${i + 1}. $name: ${link.effect}")
                }
                if (w.revealed >= chain.links.size) {
                    Button(onClick = store.parts::clearWhatIf, size = ButtonDefaults.Small) { Text("Clear") }
                }
            }
        }
        Button(
            onClick = store::clearSelection,
            size = ButtonDefaults.Small,
            modifier = Modifier.padding(top = Space.sm),
        ) {
            Text("Close")
        }
    }
}

/** Real size (add-on 11): what the volume shows against the real object. */
@Composable
fun ScaleCard(info: RealScale.Info) {
    Column(modifier = Modifier.panel(Sizes.scaleCardWidth), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        SectionTitle("Real size ${RealScale.describe(info.realSize)}")
        if (info.fits) {
            Body("Shown at real size (1:1).")
        } else {
            Body("Too big for this space, shown at ${info.ratioText}.")
            Caption("Beside it: ${info.reference.label}, at the same scale")
        }
    }
}

/** Compare mode (add-on 16): a title over each model. */
@Composable
fun CompareTag(title: String) = LabelTag(title)

/** Shown in the tabletop stage (add-on 10). */
@Composable
fun TabletopCard(tabletop: Tabletop, onExit: () -> Unit) {
    Column(modifier = Modifier.panel(Sizes.stageCardWidth), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        SectionTitle(
            when (tabletop) {
                Tabletop.SEARCHING -> "Looking for a table…"
                Tabletop.ON_TABLE -> "On your table"
                Tabletop.VIRTUAL_TABLE -> "On a virtual table"
                Tabletop.OFF -> "Tabletop"
            },
        )
        if (tabletop == Tabletop.VIRTUAL_TABLE) {
            Body(
                "No table was found nearby, so the model sits on a virtual one.",
                secondary = true,
            )
        }
        Button(
            onClick = onExit,
            modifier = Modifier.fillMaxWidth().heightIn(min = Sizes.target),
        ) { Text("Back to the window") }
    }
}
