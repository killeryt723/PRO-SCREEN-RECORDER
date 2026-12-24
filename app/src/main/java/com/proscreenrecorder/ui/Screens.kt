package com.proscreenrecorder.ui

import android.net.Uri
import android.os.Build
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import com.proscreenrecorder.data.DeviceInfo
import com.proscreenrecorder.data.Library
import com.proscreenrecorder.data.Recording
import com.proscreenrecorder.record.RecordConfig
import com.proscreenrecorder.record.RecorderState
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun Screen(title: String?, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        title?.let { Text(it, fontSize = 28.sp, fontWeight = FontWeight.Bold) }
        content()
    }
}

@Composable
private fun Heading(text: String) = Text(text, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)

@Composable
private fun Muted(text: String) = Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)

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
        item { Text("Videos", fontSize = 28.sp, fontWeight = FontWeight.Bold) }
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
fun ToolsScreen() {
    val context = LocalContext.current
    val support = remember { DeviceInfo.encoderSupport() }
    Screen("Tools") {
        GlowCard {
            Heading("Encoder check (H.264)")
            Muted("What this phone's encoder says it accepts. Not a performance test.")
            support.forEach { (name, ok) -> Text((if (ok) "✓  " else "✗  ") + name) }
        }
        GlowCard {
            Heading("Capture features")
            Text("✓  Internal audio (apps may block it)")
            Text(if (Build.VERSION.SDK_INT >= 34) "✓  Single app capture" else "✗  Single app capture (Android 14+)")
        }
        GlowCard {
            Heading("Storage")
            Muted("${Formatter.formatFileSize(context, Library(context).freeBytes())} free")
        }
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
