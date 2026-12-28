package com.proscreenrecorder.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.proscreenrecorder.record.RecorderState
import com.proscreenrecorder.update.Updater

/** Asks about a new version as soon as it is found. */
@Composable
fun UpdatePopup() {
    val context = LocalContext.current
    val update = Updater.available ?: return
    if (Updater.dismissed == update.version || RecorderState.recording) return
    AlertDialog(
        onDismissRequest = { Updater.dismiss() },
        title = { Text("New update available") },
        text = {
            Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                Text("Version ${update.version}", fontWeight = FontWeight.Bold)
                if (Updater.status.isNotEmpty()) Text(Updater.status, color = MaterialTheme.colorScheme.primary)
                Text(update.notes.take(600), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { Button(onClick = { Updater.install(context) }, enabled = !Updater.busy) { Text("Update") } },
        dismissButton = { TextButton(onClick = { Updater.dismiss() }) { Text("Later") } },
    )
}

@Composable
fun UpdatePanel() {
    val context = LocalContext.current
    var automatic by remember { mutableStateOf(Updater.automatic(context)) }
    var tests by remember { mutableStateOf(Updater.testBuilds(context)) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Updater.available?.let { update ->
            Text("Update available: ${update.version}", fontWeight = FontWeight.Bold)
            Text(update.notes.take(600), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(
                onClick = { Updater.install(context) },
                enabled = !Updater.busy && !RecorderState.recording,
            ) { Text("Download & update") }
        }
        if (Updater.status.isNotEmpty()) Text(Updater.status, fontSize = 13.sp)
        Button(onClick = { Updater.check(context) }, enabled = !Updater.busy) { Text("Check for updates") }
        @Composable
        fun toggle(label: String, on: Boolean, change: (Boolean) -> Unit) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f), fontSize = 13.sp)
                Switch(on, change)
            }
        }
        toggle("Check when the app opens", automatic) { automatic = it; Updater.setAutomatic(context, it) }
        toggle("Include experimental builds", tests) { tests = it; Updater.setTestBuilds(context, it) }
        TextButton(onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Updater.RELEASES))) }) {
            Text("Open releases page")
        }
    }
}
