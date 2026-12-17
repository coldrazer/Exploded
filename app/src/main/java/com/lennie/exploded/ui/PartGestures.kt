package com.lennie.exploded.ui

import android.content.Context
import android.util.Log
import androidx.compose.ui.input.pointer.PointerInputScope
import com.lennie.exploded.BuildConfig
import com.lennie.exploded.domain.HandAssembly
import com.lennie.exploded.domain.Quat4
import com.lennie.exploded.domain.Vec3
import com.lennie.exploded.scene.RenderDirector
import com.lennie.exploded.scene.SceneController
import com.lennie.exploded.state.ExplodedStore
import com.pico.spatial.ui.foundation.gesture.SpatialPointerInfo
import com.pico.spatial.ui.foundation.gesture.TargetEntity
import com.pico.spatial.ui.foundation.gesture.data.InteractionKind
import com.pico.spatial.ui.foundation.gesture.detectSpatialPointerEvent

private fun SpatialPointerInfo.contact(scene: SceneController, close: Boolean): HandAssembly.Contact {
    val rot = inputDevicePose.rawRotation
    val axis = Vec3(rot.axis.x, rot.axis.y, rot.axis.z)
    val wrist = if (axis.length() < 1e-6f) {
        Quat4.IDENTITY
    } else {
        Quat4.axisAngle(axis, rot.degree * Math.PI.toFloat() / 180f)
    }
    return HandAssembly.Contact(
        pointerId.value,
        uptimeMillis,
        scene.dragToOwner(x, y, z),
        wrist,
        kind == InteractionKind.DirectPinch,
        close,
    )
}

/** Capture the initial hit per pointer. A moving part can pass over its neighbours. */
internal suspend fun PointerInputScope.detectPartGestures(
    context: Context,
    scene: SceneController,
    director: RenderDirector,
    inputs: RenderDirector.Inputs,
    store: ExplodedStore,
    audioSlot: () -> Int,
    feedback: (String?, Boolean) -> Unit,
) {
    val captured = mutableMapOf<Long, String>()
    val target = TargetEntity.any { e -> scene.partIdFor(e) != null }
    val sceneId = inputs.spec?.id ?: return
    try {
        detectSpatialPointerEvent(context, target) { events ->
            val hands = director.hands ?: return@detectSpatialPointerEvent false
            if (hands.spec.id != sceneId || scene.loadedSpecId != sceneId) return@detectSpatialPointerEvent false
            events.forEach { info ->
                val id = info.pointerId.value
                val part = captured[id] ?: scene.partIdFor(info.targetedEntity) ?: return@forEach
                if (info.isDownEvent()) {
                    val pose = director.shown(part) ?: return@forEach
                    val contact = info.contact(scene, inputs.close)
                    if (hands.press(contact, pose, scene.primary.handFrame)) captured[id] = part
                } else if (info.pressed && id in captured) {
                    hands.move(info.contact(scene, inputs.close))
                    val message = hands.hint(id)?.let { hint ->
                        hands.spec.parts.first { it.id == part }.name + "    /    " + hint
                    }
                    feedback(message, false)
                    if (hands.active) director.frame(System.nanoTime(), audioSlot())
                } else if (info.isUpEvent() && captured.remove(id) != null) {
                    val action = hands.release(
                        id,
                        info.uptimeMillis,
                        System.nanoTime(),
                        store.state.value.reducedMotion,
                    )
                    if (BuildConfig.DEBUG) Log.i("EXPLODED/hands", "$sceneId $part $action")
                    store.onModelGesture(sceneId, part, action)
                    feedback(null, true)
                }
            }
            true
        }
    } finally {
        if (captured.isNotEmpty()) {
            director.hands?.takeIf { it.spec.id == sceneId }?.cancel()
            feedback(null, true)
        }
    }
}
