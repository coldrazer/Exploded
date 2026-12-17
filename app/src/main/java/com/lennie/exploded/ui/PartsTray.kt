package com.lennie.exploded.ui

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.lennie.exploded.domain.TrayLayout
import com.lennie.exploded.scene.RenderDirector
import com.lennie.exploded.scene.SceneController

internal val LocalTray = staticCompositionLocalOf<PartsTray?> { null }
internal class PartsTray(
    context: Context,
    val scene: SceneController,
    val director: RenderDirector,
    val refresh: () -> Unit,
) {
    private val prefs = context.getSharedPreferences("workbench", Context.MODE_PRIVATE)
    fun execute(action: String): String {
        val hands = director.hands ?: return "Wait for the model to finish loading."
        val rig = scene.primary
        val key = hands.spec.id
        if (scene.loadedSpecId != key) return "Opening model…"
        val message = when (action) {
            "Save" -> {
                val layout = hands.snapshot(rig.orientation)
                prefs.edit { putString(key, layout.encode()) }
                "Saved ${hands.count} loose pieces and view."
            }
            "Restore" -> {
                val layout = TrayLayout.read(prefs.getString(key, null), hands.spec) ?: return "No saved layout here."
                hands.restore(layout)
                rig.restoreOrientation(layout.yaw to layout.pitch)
                "Restored this level."
            }
            else -> {
                hands.arrange(rig.handFrame, action == "Sort all")
                if (hands.count == 0) "Pull a piece free first." else "Grab a miniature to lift it from the tray."
            }
        }
        refresh()
        return message
    }
}

@Composable
internal fun TrayPanel() {
    val tray = LocalTray.current ?: return
    var open by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("Place parts by hand or arrange them in rows.") }
    Key(if (open)"Close tray" else "Parts tray", selected = open) { open = !open }
    if (!open)return
    for (row in listOf(listOf("Sort all", "Sort loose"), listOf("Save", "Restore"))) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            row.forEach { action -> Key(action, Modifier.weight(1f)) { note = tray.execute(action) } }
        }
    }
    Type(note, 22, Muted)
}
