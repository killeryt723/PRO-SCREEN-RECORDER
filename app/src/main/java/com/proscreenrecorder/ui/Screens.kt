package com.proscreenrecorder.ui

import android.net.Uri
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import com.proscreenrecorder.R
import com.proscreenrecorder.data.LibraryOps
import com.proscreenrecorder.data.Names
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.proscreenrecorder.data.Library
import com.proscreenrecorder.data.Recording
import com.proscreenrecorder.record.RecorderState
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
private fun Heading(text: String) =
    Text(text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)

@Composable
private fun Muted(text: String) = Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)

private enum class LibrarySort(val label: String) {
    NEWEST("Newest"),
    OLDEST("Oldest"),
    LARGEST("Largest"),
    LONGEST("Longest"),
}

private enum class LibraryFilter(val label: String) {
    ALL("All"),
    IN_APP("In App"),
    GALLERY("Gallery"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LibraryScreen(resumes: Int, onPlay: (Uri) -> Unit) {
    val context = LocalContext.current
    val library = remember { Library(context.applicationContext) }
    var items by remember { mutableStateOf<List<Recording>?>(null) }
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(LibrarySort.NEWEST) }
    var filter by remember { mutableStateOf(LibraryFilter.ALL) }
    var delete by remember { mutableStateOf<Recording?>(null) }
    var rename by remember { mutableStateOf<Recording?>(null) }
    var move by remember { mutableStateOf<Recording?>(null) }
    LaunchedEffect(LibraryOps.version, RecorderState.saving, RecorderState.recording, resumes) {
        items = withContext(Dispatchers.IO) { library.list() }
    }
    val visible = remember(items, query, sort, filter) {
        val q = query.trim()
        items.orEmpty()
            .filter { r ->
                (q.isEmpty() || r.name.contains(q, ignoreCase = true)) && when (filter) {
                    LibraryFilter.ALL -> true
                    LibraryFilter.IN_APP -> r.savedInApp
                    LibraryFilter.GALLERY -> !r.savedInApp
                }
            }
            .let { list ->
                when (sort) {
                    LibrarySort.NEWEST -> list.sortedByDescending { it.modified }
                    LibrarySort.OLDEST -> list.sortedBy { it.modified }
                    LibrarySort.LARGEST -> list.sortedByDescending { it.sizeBytes }
                    LibrarySort.LONGEST -> list.sortedByDescending { it.durationMs }
                }
            }
    }
    val idle = LibraryOps.busy == null
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { Text("Videos", fontSize = 28.sp, fontWeight = FontWeight.Bold) }
        LibraryOps.message?.let { item { Muted(it) } }
        if (!items.isNullOrEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Search recordings…") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LibraryFilter.entries.forEach { option ->
                            FilterChip(
                                selected = filter == option,
                                onClick = { filter = option },
                                label = { Text(option.label) },
                            )
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LibrarySort.entries.forEach { option ->
                            FilterChip(
                                selected = sort == option,
                                onClick = { sort = option },
                                label = { Text(option.label) },
                            )
                        }
                    }
                }
            }
        }
        if (items?.isEmpty() == true) {
            item { GlowCard { Text("No recordings yet.") } }
        } else if (items != null && visible.isEmpty()) {
            item { GlowCard { Text("No matching recordings.") } }
        }
        items(visible, key = { it.key }) { r ->
            GlowCard {
                Row {
                    r.thumbnail?.let { Image(it.asImageBitmap(), null, Modifier.size(72.dp)) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Heading(r.name.removeSuffix(".mp4"))
                        Muted("${DateUtils.formatElapsedTime(r.durationMs / 1000)} · ${r.resolution}")
                        Muted(Formatter.formatFileSize(context, r.sizeBytes))
                    }
                }
                Row {
                    TextButton(onClick = { onPlay(r.uri) }) { Text("Play") }
                    TextButton(onClick = { library.share(r) }) { Text("Share") }
                    TextButton(onClick = { delete = r }, enabled = idle) { Text("Delete") }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = { rename = r }, enabled = idle) {
                        Icon(painterResource(R.drawable.ic_rename), "Rename")
                    }
                }
                when {
                    LibraryOps.busy == r.key -> OutlinedButton(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) {
                        Text("Working…")
                    }
                    r.savedInApp -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.ic_check), null, tint = SavedGreen)
                        Spacer(Modifier.width(6.dp))
                        Text("Saved in App", color = SavedGreen, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        OutlinedButton(onClick = { move = r }, enabled = idle) { Text("Unsave") }
                    }
                    else -> OutlinedButton(onClick = { move = r }, enabled = idle, modifier = Modifier.fillMaxWidth()) {
                        Text("Save in App")
                    }
                }
            }
        }
    }
    delete?.let { r ->
        Confirm(
            "Delete recording?",
            when {
                r.file == null -> "This permanently deletes the video. It is in the Gallery and will disappear there too."
                r.gallery != null -> "This permanently deletes both the app copy and the Gallery copy."
                else -> "This permanently deletes the video saved in the app. There is no other copy made by this app."
            },
            "Delete", { delete = null },
        ) { LibraryOps.run(r, "Deleted") { library.delete(r) } }
    }
    move?.let { r ->
        val file = r.file
        if (file == null) {
            Confirm(
                "Save in App?",
                "The video is moved out of the Gallery into this app's private storage. Deleting Gallery " +
                    "files cannot remove it, but uninstalling the app or clearing its data deletes it.",
                "Save", { move = null },
            ) { LibraryOps.run(r, "Saved in App") { library.saveInApp(r) } }
        } else {
            Confirm(
                "Unsave video?",
                "Nothing is deleted. The video goes back to the Gallery (Movies/ProScreenRecorder) " +
                    "and is no longer kept in app-private storage.",
                "Unsave", { move = null },
            ) { LibraryOps.run(r, "Unsaved: the video is in the Gallery") { library.moveToGallery(file) } }
        }
    }
    rename?.let { r ->
        var typed by remember(r.key) { mutableStateOf(r.name.removeSuffix(".mp4")) }
        AlertDialog(
            onDismissRequest = { rename = null },
            title = { Text("Rename recording") },
            text = { OutlinedTextField(typed, { typed = it }, singleLine = true) },
            confirmButton = {
                Button(
                    enabled = Names.fileName(typed) != null,
                    onClick = { rename = null; LibraryOps.run(r, "Renamed") { library.rename(r, typed) } },
                ) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { rename = null }) { Text("Cancel") } },
        )
    }
}

private val SavedGreen = Color(0xFF2E9E52)

@Composable
private fun Confirm(title: String, text: String, action: String, close: () -> Unit, run: () -> Unit) {
    AlertDialog(
        onDismissRequest = close,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { Button(onClick = { close(); run() }) { Text(action) } },
        dismissButton = { TextButton(onClick = close) { Text("Cancel") } },
    )
}

@Composable
fun PlayerScreen(video: Uri, onClose: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        TextButton(onClick = onClose) { Text("Back") }
        AndroidView(
            modifier = Modifier.fillMaxWidth().weight(1f),
            factory = { context ->
                VideoView(context).apply {
                    val controls = MediaController(context)
                    controls.setAnchorView(this)
                    setMediaController(controls)
                    setVideoURI(video)
                    setOnPreparedListener { start() }
                }
            },
        )
    }
}
