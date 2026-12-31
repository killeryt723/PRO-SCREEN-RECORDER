package com.proscreenrecorder.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.text.format.Formatter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.proscreenrecorder.BuildConfig
import com.proscreenrecorder.data.Library
import com.proscreenrecorder.record.RecordConfig
import com.proscreenrecorder.update.Remote
import com.proscreenrecorder.update.Updater

@Composable
private fun Section(title: String, summary: String, open: String?, onOpen: (String?) -> Unit, body: @Composable () -> Unit) {
    val expanded = open == title
    GlowCard {
        Row(Modifier.fillMaxWidth().clickable { onOpen(if (expanded) null else title) }) {
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(summary, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(if (expanded) "−" else "+", fontSize = 24.sp, color = MaterialTheme.colorScheme.primary)
        }
        AnimatedVisibility(expanded) { Column(Modifier.padding(top = 8.dp)) { body() } }
    }
}

@Composable
fun SettingsScreen(
    config: RecordConfig,
    preset: Preset,
    onConfig: (RecordConfig) -> Unit,
    onPreset: (Preset?) -> Unit,
    mode: ThemeMode,
    onMode: (ThemeMode) -> Unit,
    /** True while a dark look is showing. */
    dark: Boolean,
    onDevice: () -> Unit,
) {
    val context = LocalContext.current
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var preview by remember { mutableStateOf<Preset?>(null) }
    val toggle = { value: String? -> open = value }
    fun granted(permission: String) = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    Screen("Settings") {
        Section("Language", Words.language.label, open, toggle) { LanguageList() }
        Section("Your name", Profile.name.ifEmpty { "Not set" }, open, toggle) {
            var typed by remember { mutableStateOf(Profile.name) }
            NameField(typed) { typed = it }
            TextButton(onClick = { Profile.save(context, typed); open = null }) { Text("Save name") }
        }
        Section("Capture mode", "${tr(if (config.singleApp) "Single app" else "Full screen")} · ${tr(config.orientation.label)}", open, toggle) {
            CaptureOptions(config, onConfig)
        }
        Section("Video quality", "${config.shortSide}p · ${config.fps} FPS · ${config.mbps} Mbps", open, toggle) {
            QualityOptions(config, onConfig)
        }
        Section("Audio", config.audio.label, open, toggle) { AudioOptions(config, onConfig) }
        Section("Appearance", "${tr(preset.label)} · ${tr(mode.label)}", open, toggle) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Light / Dark", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                ThemeToggle()
            }
            if (mode == ThemeMode.SYSTEM) {
                Text("Following the phone's setting", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                TextButton(onClick = { onMode(ThemeMode.SYSTEM) }) { Text("Follow the phone's setting") }
            }
            Text("Theme", fontWeight = FontWeight.SemiBold)
            Chips(allThemes(Remote.config.themes), preview ?: preset, { it.label }) { preview = it }
            Text(
                "Some themes have their own dark colours. The others are light only; applying one switches to Light.",
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = { onPreset(null) }) { Text("Reset to default") }
        }
        Section("Device & performance", "Specs and encoder support", open, toggle) {
            OutlinedButton(onClick = onDevice) { Text("Open device dashboard") }
        }
        Section("Storage", tr("%s free", Formatter.formatFileSize(context, Library(context).freeBytes())), open, toggle) {
            Text("New recordings are in the Gallery (Movies/ProScreenRecorder). Videos you Save in App are private to this app; uninstalling or clearing data deletes them.")
        }
        Section("Privacy & permissions", "Recordings stay on this phone", open, toggle) {
            Text(tr(if (granted(Manifest.permission.RECORD_AUDIO)) "Microphone and audio capture: allowed" else "Microphone and audio capture: not allowed"))
            Text("Android asks before every screen capture.")
            OutlinedButton(onClick = {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")),
                )
            }) { Text("Manage permissions") }
        }
        val links = Remote.config.links
        if (links.isNotEmpty()) {
            Section("Follow us", links.joinToString(" · ") { it.title }, open, toggle) {
                links.forEach { link -> OutlinedButton(onClick = { openLink(context, link.url) }) { Text(link.title) } }
            }
        }
        val latest = Updater.available
        Section(
            "New version",
            if (latest != null) tr("New version %s available", versionLabel(latest.version)) else tr("Your version %s", versionLabel()),
            open, toggle,
        ) { UpdatePanel() }
        Section("About", "${BuildConfig.APP_NAME} ${versionLabel()}", open, toggle) {
            Text("Screen recording with game sound and your voice. Recordings stay on your phone.")
        }
    }
    preview?.let { candidate ->
        AppTheme(candidate.lightLook()) {
            AlertDialog(
                onDismissRequest = { preview = null },
                title = { Text(candidate.label) },
                text = {
                    GlowCard {
                        Text("Ready to record", fontWeight = FontWeight.Bold)
                        Text("Preview of cards, text and buttons")
                        Button(onClick = {}) { Text("Start Recording") }
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        onPreset(candidate)
                        if (dark && candidate.night == null) onMode(ThemeMode.LIGHT)
                        preview = null
                    }) { Text("Apply") }
                },
                dismissButton = { TextButton(onClick = { preview = null }) { Text("Cancel") } },
            )
        }
    }
}
