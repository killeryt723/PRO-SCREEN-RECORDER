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
import androidx.compose.material3.MaterialTheme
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
import com.proscreenrecorder.data.Library
import com.proscreenrecorder.data.Recording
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
