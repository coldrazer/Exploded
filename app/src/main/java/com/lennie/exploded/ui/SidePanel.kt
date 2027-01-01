package com.lennie.exploded.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import com.lennie.exploded.data.db.LibraryRow
import com.lennie.exploded.data.db.ModelSource
import com.lennie.exploded.domain.Badge
import com.lennie.exploded.domain.Cascade
import com.lennie.exploded.domain.Depth
import com.lennie.exploded.domain.GeometryLint
import com.lennie.exploded.domain.Language
import com.lennie.exploded.state.Backdrop
import com.lennie.exploded.state.EnvironmentMode
import com.lennie.exploded.state.ExplodedStore
import com.lennie.exploded.state.Generation
import com.lennie.exploded.state.RoomWalk
import com.lennie.exploded.state.SidePanel
import com.lennie.exploded.state.UiState
import com.lennie.exploded.state.ViewController
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.ButtonDefaults
import com.pico.spatial.ui.design.CircularProgressIndicator
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.SegmentControl
import com.pico.spatial.ui.design.SegmentItem
import com.pico.spatial.ui.design.Switch
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.TextField
import kotlinx.coroutines.delay

private val SUGGESTIONS = listOf(
    "How does a toaster work?",
    "How does a door lock work?",
    "How does a bicycle derailleur work?",
)

/** Contents of the left Subwindow: five tabs plus the toast. */
@Composable
fun SidePanelContent(state: UiState, store: ExplodedStore) {
    Column(
        modifier = Modifier.fillMaxSize().padding(Space.lg),
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        if (state.studio) {
            StudioPanel(state, store)
            return@Column
        }
        if (state.detail != null) {
            DetailPanel(state, store)
            return@Column
        }
        Navigation(state, store)
        state.modelError?.let { Banner(it, isError = true) }
        Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (state.panel) {
                SidePanel.LAB -> LabTab(state, store)
                SidePanel.EXPERIMENT -> LabPanel(state, store)
                SidePanel.PARTS -> PartsTab(state, store)
                SidePanel.LIBRARY -> LibraryTab(state, store)
                SidePanel.BUILD -> BuildTab(state, store)
                SidePanel.MODEL -> ModelTab(state, store)
                SidePanel.LEARN -> LearnTab(state, store)
                SidePanel.SETTINGS -> SettingsTab(state, store)
            }
        }
        state.toast?.let { toast ->
            Banner(
                message = toast.message,
                action = if (toast.undoModelId != null) "Undo" else "Dismiss",
                onAction = {
                    val id = toast.undoModelId
                    if (id != null) store.undoDelete(id) else store.dismissToast()
                },
            )
        }
    }
}

// ---- Library ----

@Composable
private fun LibraryTab(state: UiState, store: ExplodedStore) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        SectionTitle("Library")
        if (state.generationConfigured) ShareCodeEntry(state, store)
        when {
            !state.libraryLoaded -> repeat(6) { SkeletonRow() }
            state.libraryError != null -> Banner(
                state.libraryError,
                isError = true,
                action = "Retry",
                onAction = store::start,
            )
            state.visibleLibrary.isEmpty() -> Banner(
                "Your Library is empty. Ask for any machine to build your first model.",
                action = "Build one",
                onAction = { store.showPanel(SidePanel.BUILD) },
            )
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                items(state.visibleLibrary, key = { it.id }) { row ->
                    LibraryRowItem(
                        row = row,
                        selected = state.model?.id == row.id,
                        loading = state.loadingModelId == row.id,
                        onOpen = { store.openModel(row.id) },
                        onDelete = { store.deleteModel(row.id) },
                    )
                }
            }
        }
    }
}

/** Open a model someone shared (add-on 15). */
@Composable
private fun ShareCodeEntry(state: UiState, store: ExplodedStore) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        TextField(
            value = state.share.input,
            onValueChange = store.share::setInput,
            modifier = Modifier.weight(1f),
            placeholder = { Text("Share code, like 7KQ-M4P") },
            supportingText = state.share.error?.let { msg -> { Text(msg) } },
            isError = state.share.error != null,
            enabled = !state.share.opening,
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { store.share.open() }),
        )
        Button(
            onClick = store.share::open,
            enabled = !state.share.opening && state.share.input.isNotBlank(),
            size = ButtonDefaults.Small,
        ) {
            Text(if (state.share.opening) "Opening…" else "Open")
        }
    }
}

@Composable
private fun LibraryRowItem(
    row: LibraryRow,
    selected: Boolean,
    loading: Boolean,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Sizes.target)
            .clip(RoundedCornerShape(Radius.row))
            .background(if (selected) PicoTheme.colorScheme.fillSecondary else PicoTheme.colorScheme.fillTertiary)
            .clickable(role = Role.Button, onClick = onOpen)
            .semantics { contentDescription = "Open ${row.title}" }
            .padding(horizontal = Space.md, vertical = Space.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = row.title,
                style = PicoTheme.typography.bodyLarge,
                color = PicoTheme.colorScheme.labelPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val origin = when {
                row.source == ModelSource.CURATED -> "Curated"
                row.source == ModelSource.SHARED -> "Shared with you"
                row.parentId != null -> "Your remix"
                else -> "Made by you"
            }
            val badges = when {
                row.badges >= Badge.entries.size -> " · Mastered"
                row.badges > 0 -> " · ${row.badges} of ${Badge.entries.size} badges"
                else -> ""
            }
            Text(
                text = origin + badges,
                style = PicoTheme.typography.bodySmall,
                color = PicoTheme.colorScheme.labelSecondary,
            )
        }
        if (loading) CircularProgressIndicator(modifier = Modifier.size(Space.lg))
        if (row.source != ModelSource.CURATED) {
            Button(onClick = onDelete, size = ButtonDefaults.Small) { Text("Delete") }
        }
    }
}

// ---- Build ----

@Composable
private fun BuildTab(state: UiState, store: ExplodedStore) {
    val running = state.generation is Generation.Running
    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        SectionTitle("Ask how anything works")
        if (!state.generationConfigured) {
            Banner(
                "New models aren't set up in this build. All 24 Library models work offline.",
            )
        }
        TextField(
            value = state.prompt,
            onValueChange = store::setPrompt,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("How does a jet engine work?") },
            supportingText = state.promptError?.let { msg -> { Text(msg) } },
            enabled = !running && state.generationConfigured,
            isError = state.promptError != null,
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { store.submitPrompt() }),
        )
        Button(
            onClick = store::submitPrompt,
            enabled = !running && state.generationConfigured && state.prompt.isNotBlank(),
            modifier = Modifier.fillMaxWidth().heightIn(min = Sizes.target),
        ) { Text(if (running) "Building…" else "Build it") }
        when (val g = state.generation) {
            is Generation.Running -> GenerationProgress(g)
            is Generation.Failed -> Banner(
                message = g.message,
                isError = true,
                action = if (g.retryable) "Retry" else "Open the Library",
                onAction = { if (g.retryable) store.retryGeneration() else store.showPanel(SidePanel.LIBRARY) },
            )
            Generation.Idle -> Unit
        }
        if (!running && state.generationConfigured) {
            Caption("Try one of these:")
            SUGGESTIONS.forEach { s ->
                Button(
                    onClick = { store.setPrompt(s) },
                    size = ButtonDefaults.Small,
                ) { Text(s) }
            }
        }
    }
}

@Composable
private fun GenerationProgress(g: Generation.Running) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(g.startedAtMs) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1_000)
        }
    }
    val seconds = ((now - g.startedAtMs) / 1000).coerceAtLeast(0)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
        CircularProgressIndicator(modifier = Modifier.size(Space.xl))
        Column {
            Body("Claude is designing \"${g.prompt}\"")
            val parts = if (g.streamed.isEmpty()) "" else " · ${g.streamed.size} parts in"
            Caption("Usually 15 to 40 seconds · ${seconds}s$parts")
        }
    }
}

// ---- This model ----

@Composable
private fun ModelTab(state: UiState, store: ExplodedStore) {
    val model = state.model
    val spec = state.shownSpec ?: model?.spec
    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        if (model == null || spec == null) {
            Banner("Open a model from the Library first.")
            return@Column
        }
        if (state.directHands) Key("Create model", Modifier.fillMaxWidth()) { store.studio(true) }
        Key("More models", Modifier.fillMaxWidth(), primary = true) { store.showPanel(SidePanel.LIBRARY) }
        if (state.generationConfigured) {
            Key("Build with AI", Modifier.fillMaxWidth()) { store.showPanel(SidePanel.BUILD) }
        }
        val failure = state.simulation
        if (state.canDrill && spec.id in Cascade.cases) {
            if (failure == null) {
                Key("Failure simulator", Modifier.fillMaxWidth()) { store.simulate(Cascade(spec.id)) }
            } else {
                SectionTitle(failure.path.trigger)
                Body("Sequence ${failure.step} / 3   ·   Illustrative")
                Body(failure.message)
                Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    Key("Rewind") { store.simulate(failure.seek(failure.step - 1)) }
                    Key("Advance") { store.simulate(failure.seek(failure.step + 1)) }
                    Key(if (failure.running)"Pause fault" else "Run fault", primary = true) {
                        val index = if (failure.step == 3) 0 else failure.step
                        store.simulate(failure.seek(index, !failure.running))
                    }
                }
                Key("Restore system") { store.simulate(null) }
                return@Column
            }
        }
        if (state.directHands) GaugePanel(state, store)
        if (state.directHands) TimePanel(state, store)
        if (state.directHands) InstructorPanel(state, store)
        if (state.directHands) TrayPanel()
        ViewTools(state, store)
        FaultList(state, store)
        SectionTitle(spec.title)
        val origin = when {
            model.source == ModelSource.SHARED -> "Shared with you"
            model.parentId != null -> "Remix, version ${model.version}"
            model.source == ModelSource.GENERATED -> "Made by you"
            else -> "Curated"
        }
        Caption("$origin · ${spec.parts.size} parts · ${spec.steps.size} steps")
        state.quality?.let { QualityCard(it) }

        if (state.generationConfigured) {
            // Remix (add-on 4)
            SectionTitle("Remix it")
            TextField(
                value = state.remix.instruction,
                onValueChange = store.remix::setInstruction,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Make it electric, add a second stage…") },
                supportingText = state.remix.error?.let { msg -> { Text(msg) } },
                isError = state.remix.error != null,
                enabled = !state.remix.running && state.generationConfigured,
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { store.remix.submit() }),
            )
            Button(
                onClick = store.remix::submit,
                enabled = !state.remix.running && state.generationConfigured && state.remix.instruction.isNotBlank(),
                size = ButtonDefaults.Small,
            ) { Text(if (state.remix.running) "Remixing…" else "Remix") }

            // Share (add-on 15)
            SectionTitle("Share it")
            val code = state.share.code
            if (code != null) {
                SectionTitle("${code.take(3)}-${code.drop(3)}")
                Caption("Anyone with EXPLODED can open this code for 90 days.")
            }
            Button(
                onClick = store.share::create,
                enabled = !state.share.creating && state.generationConfigured,
                size = ButtonDefaults.Small,
            ) {
                Text(
                    when {
                        state.share.creating -> "Making a code…"
                        code == null -> "Get a share code"
                        else -> "New code"
                    },
                )
            }
            if (state.share.input.isBlank()) state.share.error?.let { Banner(it, isError = true) }
        }
        // Compare (add-on 16)
        SectionTitle("Compare with")
        CompareSection(state, store)
    }
}

/** Geometry check (add-on 17): the same checks the proxy uses to send a model back for repair. */
@Composable
private fun QualityCard(report: GeometryLint.Report) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Body("Geometry check: ${report.score} of 100")
        if (report.issues.isEmpty()) {
            Caption("No overlapping, floating or stuck parts.")
        } else {
            report.issues.take(4).forEach { Caption("· ${it.message}") }
        }
    }
}

@Composable
private fun CompareSection(state: UiState, store: ExplodedStore) {
    val cmp = state.compare
    val other = cmp.other
    if (other != null) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            Body("Side by side with ${other.spec.title}", modifier = Modifier.weight(1f))
            if (cmp.loading) CircularProgressIndicator(modifier = Modifier.size(Space.lg))
            Button(onClick = store.compare::clear, size = ButtonDefaults.Small) { Text("Stop comparing") }
        }
        cmp.comparison?.let { c ->
            Body(c.summary)
            if (c.similarities.isNotEmpty()) {
                Caption("Alike")
                c.similarities.forEach { Body("· $it") }
            }
            Caption("Different")
            c.differences.forEach { Body("· $it") }
            if (c.offline) Caption("Facts only. Connect for Claude's comparison.")
        }
        cmp.error?.let { Banner(it, isError = true) }
        return
    }
    cmp.error?.let { Banner(it, isError = true) }
    val candidates = state.visibleLibrary.filter { it.id != state.model?.id }.take(12)
    candidates.forEach { row ->
        Button(
            onClick = { store.compare.pick(row.id) },
            enabled = cmp.loadingId == null,
            size = ButtonDefaults.Small,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(row.title) }
    }
}

// ---- Learn ----

@Composable
private fun LearnTab(state: UiState, store: ExplodedStore) {
    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        val review = state.learn.review
        if (review != null) {
            ReviewSection(state, store)
            return@Column
        }
        if (state.directHands) Academy(state, store)
        if (state.training != null)return@Column
        MasteryRow(state, store)
        QuizSection(state, store)
    }
}

/** Mastery and review (add-on 14). */
@Composable
private fun MasteryRow(state: UiState, store: ExplodedStore) {
    val l = state.learn
    val badges = Badge.entries.joinToString(
        "  ",
    ) { b -> if (b in l.badges) "${b.symbol} ${b.label}" else "· ${b.label}" }
    Body(badges)
    Caption("${l.mastered} models mastered${l.bestChallenge?.let { " · best rebuild $it" }.orEmpty()}")
    if (l.dueCount > 0) {
        Button(onClick = store.learn::startReview, modifier = Modifier.fillMaxWidth().heightIn(min = Sizes.target)) {
            Text("Review ${l.dueCount} question${if (l.dueCount == 1) "" else "s"} due")
        }
    }
}

@Composable
private fun ReviewSection(state: UiState, store: ExplodedStore) {
    val session = state.learn.review ?: return
    val card = session.card
    if (card == null) {
        SectionTitle(
            if (session.cards.isEmpty()) {
                "Nothing due right now"
            } else {
                "Review done: ${session.correct} of ${session.cards.size}"
            },
        )
        Caption("Missed questions come back after 1, 3, 7 and 21 days until they stick.")
        Button(onClick = store.learn::endReview) { Text("Done") }
        return
    }
    Caption("Review · ${session.index + 1} of ${session.cards.size} · ${card.modelTitle}")
    Body(card.quiz.question)
    card.quiz.options.forEachIndexed { oi, option ->
        val label = when {
            session.chosen != null && oi == card.quiz.answerIndex -> "✓ $option"
            session.chosen == oi -> "✗ $option"
            else -> option
        }
        Button(
            onClick = { store.learn.answerReview(oi) },
            enabled = session.chosen == null,
            size = ButtonDefaults.Small,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(label) }
    }
    if (session.chosen != null) {
        Body(card.quiz.explanation, secondary = true)
        Button(onClick = store.learn::nextReview) { Text("Next") }
    }
    Button(onClick = store.learn::endReview, size = ButtonDefaults.Small) { Text("Stop reviewing") }
}

@Composable
private fun QuizSection(state: UiState, store: ExplodedStore) {
    val model = state.model
    val spec = state.shownSpec ?: model?.spec
    val quiz = state.quiz
    SectionTitle(spec?.let { "Quiz: ${it.title}" } ?: "Quiz")
    when {
        model == null || spec == null -> Banner("Open a model first, then test yourself on it.")
        quiz == null || quiz.modelId != model.id -> repeat(3) { SkeletonRow() }
        else -> {
            spec.quiz.forEachIndexed { qi, item ->
                Body("${qi + 1}. ${item.question}")
                item.options.forEachIndexed { oi, option ->
                    val chosen = quiz.answers.getOrNull(qi) == oi
                    val label = when {
                        quiz.submitted && oi == item.answerIndex -> "✓ $option"
                        quiz.submitted && chosen -> "✗ $option"
                        chosen -> "● $option"
                        else -> option
                    }
                    Button(
                        onClick = { store.answer(qi, oi) },
                        enabled = !quiz.submitted,
                        size = ButtonDefaults.Small,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(label) }
                }
                if (quiz.submitted) Body(item.explanation, secondary = true)
                Spacer(Modifier.size(Space.sm))
            }
            if (quiz.submitted) {
                SectionTitle("You scored ${quiz.score} of ${spec.quiz.size}")
                quiz.best?.let { Caption("Best on this model: $it of ${spec.quiz.size}") }
                if ((quiz.score ?: 0) < spec.quiz.size) Caption("Missed questions are added to your review.")
                Button(onClick = store::retakeQuiz) { Text("Try again") }
            } else {
                Button(
                    onClick = store::submitQuiz,
                    enabled = quiz.answers.none { it == null },
                    modifier = Modifier.fillMaxWidth().heightIn(min = Sizes.target),
                ) { Text("Check answers") }
            }
        }
    }
}

// ---- Settings ----

@Composable
private fun SettingsTab(state: UiState, store: ExplodedStore) {
    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        SectionTitle("Exploded   /   Christopher Guerrero")
        SectionTitle("Environment")
        EnvironmentMode.entries.forEach { mode ->
            Toggle(mode.label, state.environment == mode) { store.setEnvironment(mode) }
        }
        val room = state.environment.backdrop(state.model?.id)
        if (room.walkable && state.freeExplore &&
            state.model != null && state.compare.other == null && !state.view.lifeSize
        ) {
            val label = when (room) {
                Backdrop.ELECTRONICS -> "Walk electronics lab"
                Backdrop.HANGAR -> "Walk hangar"
                Backdrop.BAY -> "Walk bay pier"
                Backdrop.LIBRARY -> "Walk library"
                Backdrop.RECORDING -> "Walk recording studio"
                else -> "Walk lab"
            }
            Key(label, primary = true) {
                store.walkRoom(RoomWalk(room = room))
            }
        }
        if (state.generationConfigured) {
            // Explanation depth (add-on 5)
            SectionTitle("Explain it for")
            SegmentControl(modifier = Modifier.fillMaxWidth()) {
                Depth.entries.forEach { d ->
                    SegmentItem(
                        selected = state.texts.depth == d,
                        onClick = { store.texts.setDepth(d) },
                        title = { Text(d.label) },
                    )
                }
            }
            // Language (add-on 20)
            SectionTitle("Language")
            Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                Language.entries.forEach { lang ->
                    Toggle(lang.label, state.texts.language == lang, onToggle = { store.texts.setLanguage(lang) })
                }
            }
            if (state.texts.loading) Caption("Rewriting this model's text…")
            state.texts.error?.let { Banner(it) }
            Caption("Model text changes; menus stay in English.")
        }
        SectionTitle("Accessibility")
        LabeledRow("Colorblind-safe colors") {
            Switch(checked = state.a11y.colorblind, onCheckedChange = store.view::setColorblind)
        }
        LabeledRow(
            "Captions for the tour",
        ) { Switch(checked = state.a11y.captions, onCheckedChange = store.view::setCaptions) }
        LabeledRow("Text size") {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                ViewController.TEXT_SCALES.forEachIndexed { i, scale ->
                    Toggle(
                        listOf("A", "A+", "A++")[i],
                        state.a11y.textScale == scale,
                        onToggle = { store.view.setTextScale(scale) },
                    )
                }
            }
        }
        LabeledRow("Sound") { Switch(checked = !state.muted, onCheckedChange = { store.toggleMute() }) }
        LabeledRow(
            "Reduce motion",
        ) { Switch(checked = state.reducedMotion, onCheckedChange = { store.toggleReducedMotion() }) }
    }
}
