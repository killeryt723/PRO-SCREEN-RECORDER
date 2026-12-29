package com.proscreenrecorder.ui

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

/** Asks about a new version as soon as the app is opened. */
@Composable
fun UpdatePopup() {
    val context = LocalContext.current
    val update = Updater.available ?: return
    if (Updater.dismissed == update.version || RecorderState.recording) return
    AlertDialog(
        onDismissRequest = { Updater.dismiss() },
        title = { Text("Naya update aa gaya hai") },
        text = {
            Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                Text("Version ${versionLabel(update.version)}", fontWeight = FontWeight.Bold)
                if (Updater.status.isNotEmpty()) Text(Updater.status, color = MaterialTheme.colorScheme.primary)
                Text(update.notes.take(600), fontSize = 13.sp)
                Text(
                    "\"Update later\" dabane par baad mein Settings > New version se update kar sakte ho.",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { Button(onClick = { Updater.install(context) }, enabled = !Updater.busy) { Text("Update now") } },
        dismissButton = { TextButton(onClick = { Updater.dismiss() }) { Text("Update later") } },
    )
}

/** The waiting update with its button; shown on Home and in Settings. */
@Composable
fun UpdateCard() {
    val context = LocalContext.current
    val update = Updater.available ?: return
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Naya version ${versionLabel(update.version)} aa gaya hai", fontWeight = FontWeight.Bold)
        Text(update.notes.take(600), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (Updater.status.isNotEmpty()) Text(Updater.status, fontSize = 13.sp)
        Button(onClick = { Updater.install(context) }, enabled = !Updater.busy && !RecorderState.recording) {
            Text("Update now")
        }
    }
}

/** Settings > New version. */
@Composable
fun UpdatePanel() {
    val context = LocalContext.current
    var automatic by remember { mutableStateOf(Updater.automatic(context)) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "Naya version aane par app kholte hi message aata hai.\n" +
                "1. \"Update now\" dabao, app update download karega.\n" +
                "2. Android poochhe to \"Install\" dabao. Aapke videos aur settings waise hi rahenge.\n" +
                "Agar \"Update later\" dabaya tha, to yahin se kabhi bhi update kar sakte ho.",
            fontSize = 13.sp,
        )
        if (Updater.available != null) {
            UpdateCard()
        } else {
            if (Updater.status.isNotEmpty()) {
                Text(Updater.status, fontSize = 13.sp)
            } else {
                Text("Aapke paas sabse naya version hai.", fontWeight = FontWeight.SemiBold)
            }
            Button(onClick = { Updater.check(context) }, enabled = !Updater.busy) { Text("Naya version check karo") }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("App kholte hi update check karo", Modifier.weight(1f), fontSize = 13.sp)
            Switch(automatic, { automatic = it; Updater.setAutomatic(context, it) })
        }
    }
}
