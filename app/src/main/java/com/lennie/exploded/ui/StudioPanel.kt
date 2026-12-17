package com.lennie.exploded.ui

import android.content.Intent
import android.media.MediaPlayer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.lennie.exploded.data.LocalFiles
import com.lennie.exploded.domain.UserAsset
import com.lennie.exploded.platform.ImportActivity
import com.lennie.exploded.state.ExplodedStore
import com.lennie.exploded.state.SidePanel
import com.lennie.exploded.state.UiState
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.TextField
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

@Composable
internal fun StudioPanel(s: UiState, store: ExplodedStore) {
    val asset = s.asset
    val scroll = rememberScrollState()
    LaunchedEffect(asset, s.assetPart) { scroll.scrollTo(0) }
    Column(Modifier.verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(Space.md)) {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            Key("Exit studio") { store.studio(false) }
            if (asset != null) Key("Inbox") { store.studio(true) }
        }
        if (asset == null) {
            StudioInbox(s, store)
            return@Column
        }
        SectionTitle(asset.spec.title)
        Body(asset.spec.summary)
        val parts = asset.spec.parts
        val index = parts.indexOfFirst { it.id == s.assetPart }
        if (index >= 0) {
            val part = parts[index]
            Type(part.name, 28, Ocean, true)
            Body(part.function)
            if (asset.source != null) {
                if (s.muted) Body("Muted in settings") else PlayWindow(requireNotNull(asset.source), index, s.audition)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            Key("Previous") { store.choosePiece(parts[if (index <= 0) parts.lastIndex else index - 1].id) }
            Key("Next part", primary = true) { store.choosePiece(parts[(index + 1) % parts.size].id) }
        }
        parts.forEach { piece ->
            Key(piece.name, Modifier.fillMaxWidth(), selected = piece.id == s.assetPart) { store.choosePiece(piece.id) }
        }
    }
}

@Composable
private fun PlayWindow(path: String, index: Int, revision: Int) {
    var error by remember(revision) { mutableStateOf(false) }
    LaunchedEffect(path, index, revision) {
        val player = MediaPlayer()
        try {
            player.setOnErrorListener { _, _, _ ->
                error = true
                true
            }
            withContext(Dispatchers.IO) {
                player.setDataSource(path)
                player.prepare()
            }
            val duration = player.duration.toLong()
            player.seekTo(duration * index / 8, MediaPlayer.SEEK_CLOSEST)
            player.start()
            delay(duration / 8)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = true
        } finally {
            player.release()
        }
    }
    if (error)Body("Audio unavailable. The spectrum remains interactive.")
}

@Composable
private fun StudioInbox(s: UiState, store: ExplodedStore) {
    val context = LocalContext.current
    val picker = remember { ImportActivity.picker().resolveActivity(context.packageManager) != null }
    var files by remember { mutableStateOf(emptyList<File>()) }
    var refresh by remember { mutableIntStateOf(0) }
    var opening by remember { mutableStateOf<File?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var text by remember { mutableStateOf("") }
    LaunchedEffect(refresh) {
        files = withContext(Dispatchers.IO) {
            LocalFiles.inbox(context).listFiles().orEmpty().filter { it.isFile && it.extension != "pending" }
                .sortedByDescending { it.lastModified() }
        }
    }
    LaunchedEffect(opening) {
        val file = opening ?: return@LaunchedEffect
        error = null
        try {
            store.displayAsset(withContext(Dispatchers.IO) { LocalFiles.read(file) })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = "Could not open ${file.name.take(36)}. Check the file format, size and limits."
            opening = null
        }
    }
    SectionTitle("Local studio")
    Body("GLB · embedded glTF · PDF · WAV · JPG · PNG · TXT   /   16 MiB max")
    error?.let { Banner(it, isError = true) }
    if (opening != null) {
        Body("Opening file…")
        return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        if (picker) {
            Key("Choose file", primary = true) {
                context.startActivity(
                    Intent(context, ImportActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
        Key("Refresh") { refresh++ }
    }
    if (files.isEmpty()) Body("Copy files to Android/data/${context.packageName}/files/imports/ then refresh.")
    files.forEach { file -> Key(file.name.take(45), Modifier.fillMaxWidth()) { opening = file } }
    SectionTitle("Build a stack")
    Body("Name 2–24 layers, bottom to top. Separate with commas.")
    TextField(
        value = text,
        onValueChange = { text = it.take(800) },
        modifier = Modifier.fillMaxWidth(),
        placeholder = { Text("Base, spacer, lens, cap") },
    )
    Key(if (text.isBlank())"Example stack" else "Build stack", primary = true) {
        runCatching { UserAsset.fromText(text.ifBlank { "Base, spacer, lens, cap" }) }
            .onSuccess(store::displayAsset).onFailure { error = "Use 2–24 comma-separated parts." }
    }
    if (s.generationConfigured) {
        Key("Describe to AI") {
            store.studio(false)
            store.showPanel(SidePanel.BUILD)
        }
    }
}
