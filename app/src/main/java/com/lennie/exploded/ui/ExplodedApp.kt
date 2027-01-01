package com.lennie.exploded.ui

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.lennie.exploded.audio.SongPlayer
import com.lennie.exploded.audio.Sounds
import com.lennie.exploded.domain.LabelLayout
import com.lennie.exploded.domain.PoseEngine
import com.lennie.exploded.domain.PullMath
import com.lennie.exploded.domain.RealScale
import com.lennie.exploded.domain.Score
import com.lennie.exploded.domain.SongRack
import com.lennie.exploded.domain.Vec3
import com.lennie.exploded.domain.ViewMode
import com.lennie.exploded.scene.RenderDirector
import com.lennie.exploded.scene.SceneController
import com.lennie.exploded.state.Backdrop
import com.lennie.exploded.state.ExplodedStore
import com.lennie.exploded.state.Tabletop
import com.lennie.exploded.state.UiState
import com.lennie.exploded.state.lesson
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.ViewCoordinateSpace
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.foundation.gesture.TargetEntity
import com.pico.spatial.ui.foundation.gesture.detectSpatialDragGesture
import com.pico.spatial.ui.foundation.gesture.detectSpatialTapGesture
import com.pico.spatial.ui.foundation.layout.depth
import com.pico.spatial.ui.platform.containers.OpenStageResult
import com.pico.spatial.ui.platform.containers.StageStyle
import com.pico.spatial.ui.platform.containers.closeStage
import com.pico.spatial.ui.platform.containers.openStage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

private const val TAG = "EXPLODED/ui"
private const val DRAG_RADIANS_PER_PX = 0.004f
private const val PANEL_CONTROLS = "controls"
private const val PANEL_NAV = "navigator"
private const val PANEL_BOARD = "board"
private const val PANEL_SCALE = "scale"
private const val PANEL_CMP_A = "compare_a"
private const val PANEL_CMP_B = "compare_b"
private const val LABEL_PREFIX = "label_"
private const val MAX_LABELS_SHOWN = 16
const val TABLETOP_STAGE = "tabletop"

/** Everything the frame loop needs from state, so it restarts only when one of these changes. */
fun renderInputs(state: UiState, lifeScale: Float?): RenderDirector.Inputs {
    state.asset?.let {
        return RenderDirector.Inputs(
            it.spec,
            ViewMode.Free(state.assetSpread),
            asset = it,
            selected = state.assetPart,
            handsEnabled = true,
            reducedMotion = state.reducedMotion,
            layoutRevision = state.layoutRevision,
        )
    }
    state.detail?.let { d ->
        return RenderDirector.Inputs(
            d.scene,
            ViewMode.Free(d.spread),
            selected = d.scene.parts[d.selected].id,
            close = d.close,
            highlight = state.lesson.highlights,
            detail = d,
            gauge = state.ruler,
            dial = state.dial,
            physical = state.physical,
            handsEnabled = state.directHands, depth = state.trail.size, layoutRevision = state.layoutRevision,
            motionOn = d.running,
            motionSpeed = if (d.slow) .25f else 1f,
            spread = d.zoom,
            colorblind = state.a11y.colorblind,
            reducedMotion = state.reducedMotion,
            animate = d.spread == 0f || d.spread == 1f || d.spread == .88f,
        )
    }
    val preview = state.streamPreview
    val free = state.freeExplore
    val lab = state.experiment
    val station = when (state.model?.id) {
        "jet_engine" -> lab?.engine?.stations?.getOrNull(lab.station)
        "golden_gate" -> lab?.bridge?.stations?.getOrNull(lab.station)
        "computer" -> lab?.pc?.stations?.getOrNull(lab.station)
        else -> null
    }
    return RenderDirector.Inputs(
        physical = state.physical,
        handsEnabled = state.directHands, layoutRevision = state.layoutRevision,
        bench = lab, spread = state.explode,
        spec = preview ?: state.model?.spec,
        mode = if (preview != null) ViewMode.Free(0.5f) else state.mode,
        pulls = if (free && preview == null) state.view.pulls else emptyMap(),
        selected = state.training?.takeUnless { it.timed }?.case?.target ?: station?.id ?: state.selectedPartId,
        highlight = state.highlight + if (state.directHands) state.lesson.highlights else emptySet(),
        gauge = state.ruler,
        dial = state.dial,
        overlay = state.field,
        cascade = state.simulation,
        failed = state.simulation?.damaged ?: state.failedParts,
        cutaway = if (free) state.view.cutaway else null,
        stopped = state.simulation?.damaged?.toSet() ?: state.diagnosis?.stopped.orEmpty(),
        motionOn = !(lab!=null && state.model?.id=="golden_gate") && state.view.motionOn && free && preview == null &&
            !(state.model?.id=="jet_engine" && lab!=null && lab.engine.thrust==null),
        motionSpeed = when {
            lab == null -> state.view.motionSpeed
            state.model?.id == "jet_engine" -> lab.engine.throttle / 75f
            else -> lab.pc.power.toFloat() / 220f
        },
        animate = state.animate,
        reducedMotion = state.reducedMotion,
        colorblind = state.a11y.colorblind,
        compareSpec = state.compare.other?.spec?.takeIf { preview == null },
        lifeScale = lifeScale,
    )
}

/**
 * A single volume holds the model, subject browser, recessed drawing board and control dock.
 */
@Composable
fun ExplodedApp(store: ExplodedStore) {
    val state by store.state.collectAsState()
    val latest by rememberUpdatedState(state)
    val context = LocalContext.current
    val scene = remember { SceneController(workbench = true) }
    val director = remember(scene) { RenderDirector(scene) }
    val sounds = remember { Sounds() }
    val song = remember { SongPlayer() }
    var songSlot by remember { mutableIntStateOf(-1) }
    val solo = state.detail?.key?.substringAfter("song_")?.substringBefore('_') ?: state.selectedPartId
    val playing = state.songRequested && !state.muted
    val mix = state.simulation?.mix() ?: if (state.detail == null && state.experiment != null) {
        state.bench.score
    } else {
        remember(solo) { Score(solo = SongRack.solo(solo)) }
    }
    LaunchedEffect(state.simulation?.subject, state.simulation?.step, state.simulation?.running) {
        val fault = state.simulation ?: return@LaunchedEffect
        if (fault.running) {
            delay(1800)
            latest.simulation?.takeIf { it.subject == fault.subject && it.step == fault.step && it.running }?.let {
                store.simulate(it.seek(it.step + 1, true))
            }
        }
    }
    LaunchedEffect(mix) { song.mix = mix }
    LaunchedEffect(mix.tracks, playing) { if (playing) song.prepare(mix) }
    LaunchedEffect(playing) {
        songSlot = -1
        if (!playing) return@LaunchedEffect
        val playback = launch {
            try {
                song.play()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: RuntimeException) {
                Log.w(TAG, "Song playback unavailable", e)
                store.audioUnavailable()
            }
        }
        while (playback.isActive) {
            songSlot = song.slot
            if (latest.detail == null && latest.experiment == null && !latest.reducedMotion) {
                scene.primary.meters(song.peaks(), song.mix)
            }
            delay(32)
        }
    }
    var sceneReady by remember { mutableStateOf(false) }
    // Bumped whenever entity positions change so the SpatialView update lambda re-places panels.
    var revision by remember { mutableIntStateOf(0) }
    var handRevision by remember { mutableIntStateOf(0) }
    var feedback by remember(state.asset, state.detail?.key, state.model?.id, state.directHands) {
        mutableStateOf<String?>(null)
    }
    var widthPx by remember { mutableIntStateOf(0) }
    var stageOpen by remember { mutableStateOf<String?>(null) }

    DisposableEffect(scene) {
        onDispose {
            scene.destroy()
            sounds.release()
        }
    }
    LaunchedEffect(store) {
        store.sounds.collect { event -> if (!store.state.value.muted) sounds.play(event) }
    }

    // Life size (add-on 11): 1:1 when it fits the volume, otherwise the card and a reference figure explain the scale.
    val drawSpec = state.streamPreview ?: state.model?.spec
    val comparing = state.compare.other != null
    val fitScale = drawSpec?.let { PoseEngine.fit(it, scene.halfExtent * SceneController.FILL).scale }
    val maxShown = 2f * scene.halfExtent * SceneController.FILL
    val fitInfo = if (!state.studio && state.detail == null && drawSpec != null && fitScale != null && !comparing) {
        RealScale.info(
            drawSpec,
            fitScale,
            maxShown,
        )
    } else {
        null
    }
    val lifeScale = fitInfo?.takeIf { state.view.lifeSize && it.fits }?.lifeScale
    val shownInfo = if (lifeScale != null && drawSpec != null) {
        RealScale.info(
            drawSpec,
            lifeScale,
            maxShown,
        )
    } else {
        fitInfo
    }

    LaunchedEffect(
        songSlot,
        mix,
        state.explode,
        playing,
        state.reducedMotion,
        state.experiment != null,
        state.dial != null,
    ) {
        if (state.dial != null)return@LaunchedEffect
        scene.primary.playhead(
            if (playing && !state.reducedMotion && state.experiment == null) songSlot else -1,
            mix,
        )
        if (!playing || state.reducedMotion || state.experiment != null) {
            scene.primary.meters(emptyList(), mix)
        }
        scene.instruments.playhead(if (playing && !state.reducedMotion) songSlot else -1)
    }
    var firstModelReady by remember { mutableStateOf(false) }
    val inputs = remember(state, lifeScale) { renderInputs(state, lifeScale) }
    LaunchedEffect(inputs, sceneReady, handRevision) {
        if (!sceneReady || !director.update(inputs)) return@LaunchedEffect
        if (latest.roomWalk != null) scene.primary.root.enabled = false
        firstModelReady = true
        if (scene.primary.failedParts > 0) store.reportSkipped(scene.primary.failedParts)
        do {
            val more = withFrameNanos { director.frame(it, songSlot) }
            if (latest.detail == null && latest.view.labels && latest.experiment == null) revision++
        } while (more)
    }

    val tabletop = state.view.tabletop != Tabletop.OFF
    LaunchedEffect(tabletop, firstModelReady) {
        if (!tabletop && !firstModelReady) return@LaunchedEffect
        val target = if (tabletop) TABLETOP_STAGE else ENVIRONMENT_STAGE
        if (stageOpen == target) return@LaunchedEffect
        if (stageOpen != null) {
            closeStage()
            stageOpen = null
        }
        val style = if (tabletop) StageStyle.Mixed else StageStyle.Full
        val result = try {
            context.openStage(target, style)
        } catch (e: IllegalStateException) {
            Log.w(TAG, "openStage failed", e)
            null
        }
        Log.i(TAG, "Stage $target: $result")
        if (result is OpenStageResult.Allowed) stageOpen = target else if (tabletop) store.view.tabletopFailed()
    }

    val shown = state.shownSpec ?: state.model?.spec
    val labelIds = if (state.roomWalk == null && !state.studio &&
        state.detail == null && state.view.labels && state.experiment == null && !comparing &&
        state.streamPreview == null && shown != null
    ) {
        remember(shown.id, shown.parts.size) { LabelLayout.pick(shown, MAX_LABELS_SHOWN) }
    } else {
        emptyList()
    }
    val labelNames = shown?.parts?.associate { it.id to it.name }.orEmpty()

    val tray = remember(scene) { PartsTray(context, scene, director) { handRevision++ } }
    CompositionLocalProvider(LocalTextScale provides state.a11y.textScale, LocalTray provides tray) {
        SpatialView(
            modifier = Modifier
                .fillMaxSize()
                .depth(1280.dp)
                .onSizeChanged { widthPx = it.width }
                .pointerInput(scene, inputs.spec?.id, state.directHands, inputs.close, inputs.layoutRevision) {
                    if (!state.directHands) return@pointerInput
                    detectPartGestures(context, scene, director, inputs, store, { songSlot }) { message, redraw ->
                        feedback = message
                        if (redraw) handRevision++
                    }
                }
                .pointerInput(scene, state.directHands, state.studio) {
                    if (state.directHands || state.studio) return@pointerInput
                    detectSpatialTapGesture(
                        context,
                        TargetEntity.any { e -> scene.partIdFor(e) != null || scene.instruments.index(e) != null },
                    ) { tap ->
                        val cell = scene.instruments.index(tap.targetEntity)
                        if (cell != null) store.probe(cell) else store.selectPart(scene.partIdFor(tap.targetEntity))
                    }
                }
                .pointerInput(scene, state.directHands, state.studio) {
                    if (state.directHands || state.studio) return@pointerInput
                    // Pull mode drags a part along its explode axis (add-on 7); otherwise drags turn the model.
                    var dragPart: String? = null
                    var pullStart = 0f
                    var travel = Vec3.ZERO
                    detectSpatialDragGesture(
                        context,
                        TargetEntity.any { e -> scene.partIdFor(e) != null || scene.instruments.index(e) != null },
                        onDragStart = { _, value ->
                            val s = latest
                            val pulling = s.detail == null && s.view.pullMode && s.freeExplore
                            dragPart = if (pulling) scene.partIdFor(value.targetEntity) else null
                            pullStart = dragPart?.let { s.view.pulls[it] } ?: 0f
                            travel = Vec3.ZERO
                        },
                        onDragEnd = { dragPart = null },
                        onDragCancel = { dragPart = null },
                    ) { drag ->
                        val a = drag.dragAmount
                        val id = dragPart
                        val part = id?.let { pid -> latest.model?.spec?.parts?.firstOrNull { it.id == pid } }
                        if (id == null || part == null) {
                            scene.rotateBy(a.x * DRAG_RADIANS_PER_PX)
                            scene.primary.tilt(a.y * DRAG_RADIANS_PER_PX)
                            if (latest.view.cutaway != null) director.frame(System.nanoTime())
                        } else {
                            travel += scene.dragToOwner(a.x, a.y, a.z)
                            val delta = PullMath.ownerDeltaToModel(travel, scene.primaryFit(), scene.primary.yawRadians)
                            store.view.setPull(id, pullStart + PullMath.project(part, delta))
                        }
                        revision++
                    }
                },
            update = { content, attachments ->
                // Reading these makes the lambda re-run when they change.
                val rev = revision
                val corner = try {
                    content.convertPosition(
                        Vector3.ZERO,
                        ViewCoordinateSpace.Local,
                        content.localSpatialCoordinateSpace,
                    )
                } catch (e: IllegalStateException) {
                    Log.w(TAG, "SpatialView not measurable yet: ${e.message}")
                    null
                }
                if (corner != null) {
                    val hx = abs(corner.x)
                    val hy = abs(corner.y)
                    val hz = abs(corner.z)
                    if (hx > 0f && hy > 0f) {
                        scene.setBounds(
                            if (hz > 0.05f) minOf(hx, hy, hz) else minOf(hx, hy),
                            widthPx,
                            hx,
                        )
                    }
                }
                val h = scene.halfExtent

                fun place(id: String, visible: Boolean, x: Float, y: Float, z: Float) {
                    attachments.entity(id)?.let { panel ->
                        scene.adopt(panel)
                        panel.enabled = visible && rev >= 0
                        if (visible) panel.components[TransformComponent::class.java]?.setPosition(Vector3(x, y, z))
                    }
                }
                val cx = h * .46f
                val walking = state.roomWalk != null
                val clear = state.environment.backdrop(state.model?.id).walkable && state.freeExplore &&
                    state.detail == null && !state.studio && state.experiment == null && !comparing
                scene.primary.root.enabled = !walking && !scene.instruments.plotting
                if (state.roomWalk?.room == Backdrop.ELECTRONICS) {
                    place(PANEL_CONTROLS, true, -1.17f * h, 0f, .86f * h)
                } else {
                    place(PANEL_CONTROLS, true, if (walking) 0f else cx, -h * (if (walking) .91f else .75f), h * .10f)
                }
                place(PANEL_NAV, !walking, -h * .92f, 0f, h * .10f)
                place(PANEL_BOARD, !walking && !clear, cx, h * .19f, -h * .50f)
                place(PANEL_SCALE, state.view.lifeSize && shownInfo != null, h * .98f, h * .67f, h * .35f)
                place(PANEL_CMP_A, comparing, 0f, h * .49f, 0f)
                place(PANEL_CMP_B, comparing, h * .91f, h * .49f, 0f)
                scene.updateReference(shownInfo, state.view.lifeSize)

                if (labelIds.isEmpty()) {
                    scene.updateLeaders(emptyList())
                } else {
                    val anchors = labelIds.mapNotNull { id ->
                        scene.partPositionInOwner(
                            id,
                        )?.let { id to Vec3(it.x, it.y, it.z) }
                    }.toMap()
                    val labels = if (shown?.id in setOf("computer", "golden_gate", "jet_engine")) {
                        // Keep tags in front of deep exhibits and their outermost parts.
                        LabelLayout.layout(anchors, scene.primary.offset, h * .74f, h * .09f, h * .52f).map {
                            it.copy(position = it.position.copy(z = h * .16f))
                        }
                    } else {
                        LabelLayout.layout(anchors, scene.primary.offset, h * .66f, h * .085f, h * .52f)
                    }
                    labels.forEach { l ->
                        place(
                            "$LABEL_PREFIX${l.partId}",
                            true,
                            l.position.x,
                            l.position.y,
                            l.position.z,
                        )
                    }
                    scene.updateLeaders(labels)
                }
            },
            attachments = {
                AttachmentPanel(PANEL_CONTROLS) {
                    ControlsStrip(state, store, onResetView = {
                        scene.resetRotation()
                        director.resetHands()
                        handRevision++
                        revision++
                    })
                }
                AttachmentPanel(PANEL_NAV) {
                    Box(Modifier.width(558.dp).height(1160.dp).clip(RoundedCornerShape(38.dp)).background(Paper)) {
                        SidePanelContent(state, store)
                    }
                }
                AttachmentPanel(PANEL_BOARD) {
                    DrawingBoard(state, songSlot, feedback) { dx, dy ->
                        scene.rotateBy(dx * DRAG_RADIANS_PER_PX)
                        scene.primary.tilt(dy * DRAG_RADIANS_PER_PX)
                        if (latest.view.cutaway != null) director.frame(System.nanoTime())
                        revision++
                    }
                }
                AttachmentPanel(PANEL_SCALE) {
                    if (state.view.lifeSize) shownInfo?.let { ScaleCard(it) }
                }
                AttachmentPanel(PANEL_CMP_A) {
                    if (comparing) shown?.let { CompareTag(it.title) }
                }
                AttachmentPanel(PANEL_CMP_B) {
                    state.compare.other?.let { CompareTag(it.spec.title) }
                }
                labelIds.forEach { id ->
                    AttachmentPanel("$LABEL_PREFIX$id") { LabelTag(labelNames[id].orEmpty()) }
                }
            },
        ) { content, attachments ->
            scene.attach(content)
            listOf(PANEL_CONTROLS, PANEL_NAV, PANEL_BOARD, PANEL_SCALE, PANEL_CMP_A, PANEL_CMP_B).forEach { id ->
                attachments.entity(id)?.let { scene.adopt(it) }
            }
            sceneReady = true
        }
    }
}
