package com.proscreenrecorder.ui

import android.net.Uri
import android.text.format.DateUtils
import android.text.format.Formatter
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.proscreenrecorder.BuildConfig
import com.proscreenrecorder.data.Library
import com.proscreenrecorder.data.Recording
import com.proscreenrecorder.record.AudioMode
import com.proscreenrecorder.record.RecordConfig
import com.proscreenrecorder.record.RecorderState
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
private fun Screen(title: String, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(title, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        content()
    }
}

@Composable
private fun Heading(text: String) = Text(text, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)

@Composable
private fun Muted(text: String) = Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
fun HomeScreen(config: RecordConfig, onStart: () -> Unit, onControl: (String) -> Unit) {
    val context = LocalContext.current
    var elapsed by remember { mutableLongStateOf(0) }
    LaunchedEffect(RecorderState.recording, RecorderState.paused) {
        do {
            elapsed = RecorderState.elapsedMs()
            delay(500)
        } while (RecorderState.recording && !RecorderState.paused)
    }
    Screen("Pro Screen Recorder") {
        GlowCard {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Heading(
                    when {
                        RecorderState.saving -> "Saving…"
                        RecorderState.paused -> "Paused"
                        RecorderState.recording -> "Recording"
                        else -> "Ready to record"
                    },
                )
                Text(DateUtils.formatElapsedTime(elapsed / 1000), fontSize = 46.sp, fontWeight = FontWeight.Light)
                Spacer(Modifier.height(8.dp))
                if (RecorderState.recording) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(onClick = { onControl(if (RecorderState.paused) "resume" else "pause") }) {
                            Text(if (RecorderState.paused) "Resume" else "Pause")
                        }
                        Button(onClick = { onControl("stop") }) { Text("Stop") }
                    }
                } else {
                    Button(onClick = onStart, enabled = !RecorderState.saving, modifier = Modifier.fillMaxWidth()) {
                        Text("Start Recording", fontSize = 18.sp)
                    }
                }
            }
        }
        RecorderState.message?.let { GlowCard { Text(it) } }
        GlowCard {
            Heading("Current setup")
            Muted("Up to ${config.shortSide}p · ${config.fps} FPS · ${config.mbps} Mbps")
            Muted("Audio: ${config.audio.label}")
            Muted("Free storage: ${Formatter.formatFileSize(context, Library(context).freeBytes())}")
        }
        if (Library(context).freeBytes() < 1_000_000_000L) {
            GlowCard { Text("Low storage: under 1 GB free. Long recordings may fail.") }
        }
    }
}

@Composable
private fun <T> Choices(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    options.chunked(3).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { option ->
                FilterChip(selected = option == selected, onClick = { onSelect(option) }, label = { Text(label(option)) })
            }
        }
    }
}

@Composable
fun SettingsScreen(config: RecordConfig, preset: Preset, onConfig: (RecordConfig) -> Unit, onPreset: (Preset) -> Unit) {
    var preview by remember { mutableStateOf<Preset?>(null) }
    Screen("Settings") {
        GlowCard {
            Heading("Video quality")
            Muted("Resolution")
            Choices(listOf(720, 1080, 1440), config.shortSide, { "${it}p" }) { onConfig(config.copy(shortSide = it)) }
            Muted("Frame rate")
            Choices(listOf(30, 60), config.fps, { "$it FPS" }) { onConfig(config.copy(fps = it)) }
            Muted("Bitrate")
            Choices(listOf(4, 8, 16), config.mbps, { "$it Mbps" }) { onConfig(config.copy(mbps = it)) }
        }
        GlowCard {
            Heading("Audio")
            Choices(AudioMode.entries, config.audio, { it.label }) { onConfig(config.copy(audio = it)) }
            Muted("Some apps block internal audio capture; their sound will be silent.")
            if (config.audio.usesSystem) {
                Muted("System volume")
                Slider(config.systemGain, { onConfig(config.copy(systemGain = it)) }, valueRange = 0f..2f)
            }
            if (config.audio.usesMic) {
                Muted("Mic volume")
                Slider(config.micGain, { onConfig(config.copy(micGain = it)) }, valueRange = 0f..2f)
            }
        }
        GlowCard {
            Heading("Theme Studio")
            Muted("Current: ${preset.label}")
            Choices(Presets, preview ?: preset, { it.label }) { preview = it }
            TextButton(onClick = { onPreset(Presets[0]) }) { Text("Reset to default") }
        }
        GlowCard {
            Heading("About")
            Muted("Version ${BuildConfig.VERSION_NAME}. Recordings stay on this device.")
            Muted("Uninstalling the app removes its private copies. Gallery exports remain.")
        }
    }
    preview?.let { candidate ->
        AppTheme(candidate) {
            AlertDialog(
                onDismissRequest = { preview = null },
                title = { Text(candidate.label) },
                text = {
                    GlowCard {
                        Heading("Ready to record")
                        Muted("Preview of cards, text and buttons")
                        Button(onClick = {}) { Text("Start Recording") }
                    }
                },
                confirmButton = { Button(onClick = { onPreset(candidate); preview = null }) { Text("Apply") } },
                dismissButton = { TextButton(onClick = { preview = null }) { Text("Cancel") } },
            )
        }
    }
}

@Composable
fun LibraryScreen(onPlay: (File) -> Unit) {
    val context = LocalContext.current
    val library = remember { Library(context) }
    var items by remember { mutableStateOf<List<Recording>?>(null) }
    var version by remember { mutableStateOf(0) }
    var delete by remember { mutableStateOf<Recording?>(null) }
    LaunchedEffect(version, RecorderState.saving, RecorderState.recording) {
        items = withContext(Dispatchers.IO) { library.list() }
    }
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { Text("Library", fontSize = 28.sp, fontWeight = FontWeight.Bold) }
        if (items?.isEmpty() == true) item { GlowCard { Text("No recordings yet.") } }
        items(items.orEmpty(), key = { it.file.name }) { r ->
            GlowCard {
                Row {
                    r.thumbnail?.let { Image(it.asImageBitmap(), null, Modifier.size(72.dp)) }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Heading(r.file.nameWithoutExtension)
                        Muted("${DateUtils.formatElapsedTime(r.durationMs / 1000)} · ${r.resolution}")
                        Muted(Formatter.formatFileSize(context, r.sizeBytes))
                    }
                }
                Row {
                    TextButton(onClick = { onPlay(r.file) }) { Text("Play") }
                    TextButton(onClick = { library.share(r.file) }) { Text("Share") }
                    TextButton(onClick = { delete = r }) { Text("Delete") }
                }
            }
        }
    }
    delete?.let { r ->
        AlertDialog(
            onDismissRequest = { delete = null },
            title = { Text("Delete recording?") },
            text = { Text("This removes the app copy. The Gallery copy is not affected.") },
            confirmButton = { Button(onClick = { r.file.delete(); delete = null; version++ }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { delete = null }) { Text("Cancel") } },
        )
    }
}

@Composable
fun PlayerScreen(file: File, onClose: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        TextButton(onClick = onClose) { Text("Back") }
        AndroidView(
            modifier = Modifier.fillMaxWidth().weight(1f),
            factory = { context ->
                VideoView(context).apply {
                    val controls = MediaController(context)
                    controls.setAnchorView(this)
                    setMediaController(controls)
                    setVideoURI(Uri.fromFile(file))
                    setOnPreparedListener { start() }
                }
            },
        )
    }
}
