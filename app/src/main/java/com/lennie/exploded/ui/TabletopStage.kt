package com.lennie.exploded.ui

import android.util.Log
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import com.lennie.exploded.domain.TablePicker
import com.lennie.exploded.domain.Vec3
import com.lennie.exploded.scene.RenderDirector
import com.lennie.exploded.scene.SceneController
import com.lennie.exploded.state.ExplodedStore
import com.lennie.exploded.state.Tabletop
import com.pico.spatial.core.container.SpatialViewContent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.ViewCoordinateSpace
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.sense.base.SemanticLabelType
import com.pico.spatial.sense.plane.PlaneOrientation
import com.pico.spatial.sense.plane.PlaneTrackingManager
import com.pico.spatial.ui.foundation.content.SpatialView
import kotlinx.coroutines.delay

private const val TAG = "EXPLODED/tabletop"
private const val PANEL_STAGE = "tabletop_card"
private const val SEARCH_ATTEMPTS = 6
private const val SEARCH_INTERVAL_MS = 1_000L

/** Fallback placement in the stage's own space when no table is found, meters. */
private val VIRTUAL_TABLE_TOP = Vec3(0f, -0.35f, -0.9f)
private const val VIRTUAL_HALF_EXTENT = 0.2f

/**
 * Tabletop mode (add-on 10): a Mixed stage with passthrough where the model sits on a real table
 * found by plane detection, or on a virtual table when none is found within a few seconds.
 * The model is the same store state as the window; only the placement differs.
 */
@Composable
fun TabletopStage(store: ExplodedStore) {
    val state by store.state.collectAsState()
    val scene = remember { SceneController() }
    val director = remember(scene) { RenderDirector(scene) }
    var content by remember { mutableStateOf<SpatialViewContent?>(null) }

    DisposableEffect(scene) {
        onDispose {
            scene.destroy()
            // Closed from the system UI rather than our button: tell the window the mode ended.
            if (store.state.value.view.tabletop != Tabletop.OFF) store.view.exitTabletop()
        }
    }

    val inputs = renderInputs(state, lifeScale = null).copy(compareSpec = null)
    LaunchedEffect(inputs, content) {
        if (content == null || !director.update(inputs)) return@LaunchedEffect
        do {
            val more = withFrameNanos { director.frame(it) }
        } while (more)
    }

    LaunchedEffect(content) {
        val c = content ?: return@LaunchedEffect
        val plane = findTable()
        val local = plane?.let { p ->
            try {
                val v = c.convertPosition(
                    Vector3(p.center.x, p.center.y, p.center.z),
                    ViewCoordinateSpace.Global,
                    c.localSpatialCoordinateSpace,
                )
                Vec3(v.x, v.y, v.z)
            } catch (e: IllegalStateException) {
                Log.w(TAG, "couldn't convert the table position: ${e.message}")
                null
            }
        }
        if (plane != null && local != null) {
            val half = TablePicker.halfExtentFor(plane)
            scene.setBounds(half, 0)
            scene.placeOwner(TablePicker.placement(plane.copy(center = local), half * SceneController.FILL))
            store.view.tabletopPlaced(onTable = true)
        } else {
            scene.setBounds(VIRTUAL_HALF_EXTENT, 0)
            val lift = VIRTUAL_HALF_EXTENT * SceneController.FILL
            scene.placeOwner(VIRTUAL_TABLE_TOP + Vec3(0f, lift, 0f))
            scene.showTable(true, Vec3(0f, -lift, 0f))
            store.view.tabletopPlaced(onTable = false)
        }
    }

    CompositionLocalProvider(LocalTextScale provides state.a11y.textScale) {
        SpatialView(
            modifier = Modifier.fillMaxSize(),
            update = { _, attachments ->
                attachments.entity(PANEL_STAGE)?.let { panel ->
                    scene.adopt(panel)
                    panel.components[TransformComponent::class.java]?.setPosition(
                        Vector3(0f, -scene.halfExtent * 1.1f, scene.halfExtent * 0.9f),
                    )
                }
            },
            attachments = {
                AttachmentPanel(PANEL_STAGE) {
                    TabletopCard(state.view.tabletop, onExit = store.view::exitTabletop)
                }
            },
        ) { c, attachments ->
            scene.attach(c)
            attachments.entity(PANEL_STAGE)?.let { scene.adopt(it) }
            content = c
        }
    }
}

/** Polls plane detection for an upward-facing table for a few seconds. Null means "use a virtual table". */
private suspend fun findTable(): TablePicker.Plane? {
    try {
        PlaneTrackingManager.start()
    } catch (e: RuntimeException) {
        Log.w(TAG, "plane tracking unavailable: ${e.message}")
        return null
    }
    try {
        repeat(SEARCH_ATTEMPTS) {
            val anchors = try {
                PlaneTrackingManager.loadAllAnchors()
            } catch (e: RuntimeException) {
                Log.w(TAG, "plane query failed: ${e.message}")
                emptyArray()
            }
            val planes = anchors.map { a ->
                val p = a.transform.position
                TablePicker.Plane(
                    isTable = a.semantics == SemanticLabelType.TABLE,
                    upward = a.planeOrientation == PlaneOrientation.HORIZONTAL_UPWARD,
                    width = a.boundingBoxSize.x,
                    depth = a.boundingBoxSize.y,
                    center = Vec3(p.x, p.y, p.z),
                )
            }
            TablePicker.pick(planes)?.let { return it }
            delay(SEARCH_INTERVAL_MS)
        }
        return null
    } finally {
        try {
            PlaneTrackingManager.stop()
        } catch (e: RuntimeException) {
            Log.w(TAG, "plane tracking stop failed: ${e.message}")
        }
    }
}
