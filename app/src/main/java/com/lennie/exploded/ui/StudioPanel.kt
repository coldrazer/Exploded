package com.lennie.exploded.ui

import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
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
import com.lennie.exploded.domain.AudioImport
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
            asset.audio?.let { audio ->
                if (s.muted) Body("Muted in settings") else PlayWindow(audio, index, s.audition)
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
private fun PlayWindow(clip: AudioImport.Clip, index: Int, revision: Int) {
    var error by remember(revision) { mutableStateOf(false) }
    LaunchedEffect(clip, index, revision) {
        try {
            withContext(Dispatchers.IO) { audition(clip, index) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = true
        }
    }
    if (error) Body("Audio unavailable. The spectrum remains interactive.")
}

// Static PCM bounds playback to precisely the analyzed frames, including very short clips.
private suspend fun audition(clip: AudioImport.Clip, index: Int) {
    val data = clip.window(index)
    val mask = if (clip.channels == 1) AudioFormat.CHANNEL_OUT_MONO else AudioFormat.CHANNEL_OUT_STEREO
    val player = AudioTrack.Builder()
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
        .setAudioFormat(
            AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(clip.rate).setChannelMask(mask).build(),
        )
        .setTransferMode(AudioTrack.MODE_STATIC)
        .setBufferSizeInBytes(data.size).build()
    try {
        check(player.write(data, 0, data.size) == data.size)
        player.play()
        val frames = data.size / (2 * clip.channels)
        delay(frames * 1000L / clip.rate)
        repeat(50) {
            if (player.playbackHeadPosition >= frames) return
            delay(10)
        }
    } finally {
        player.release()
    }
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
        val request = store.beginImport()
        try {
            store.displayAsset(withContext(Dispatchers.IO) { LocalFiles.read(file) }, request)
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
                    Intent(context, ImportActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        .putExtra("request", store.beginImport()),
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
            .onSuccess { store.displayAsset(it) }.onFailure { error = "Use 2–24 comma-separated parts." }
    }
    if (s.generationConfigured) {
        Key("Describe to AI") {
            store.studio(false)
            store.showPanel(SidePanel.BUILD)
        }
    }
}
