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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.proscreenrecorder.BuildConfig
import com.proscreenrecorder.data.Library
import com.proscreenrecorder.record.RecordConfig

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
    onPreset: (Preset) -> Unit,
    mode: ThemeMode,
    onMode: (ThemeMode) -> Unit,
    /** True while the plain dark look is showing, where themes have no effect. */
    dark: Boolean,
    onDevice: () -> Unit,
) {
    val context = LocalContext.current
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var preview by remember { mutableStateOf<Preset?>(null) }
    val toggle = { value: String? -> open = value }
    fun granted(permission: String) = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    Screen("Settings") {
        Section("Capture mode", "${if (config.singleApp) "Single app" else "Full screen"} · ${config.orientation.label}", open, toggle) {
            CaptureOptions(config, onConfig)
        }
        Section("Video quality", "${config.shortSide}p · ${config.fps} FPS · ${config.mbps} Mbps", open, toggle) {
            QualityOptions(config, onConfig)
        }
        Section("Audio", config.audio.label, open, toggle) { AudioOptions(config, onConfig) }
        Section("Appearance", "${preset.label} · ${mode.label}", open, toggle) {
            Text("Mode", fontWeight = FontWeight.SemiBold)
            Chips(ThemeMode.entries, mode, { it.label }, onMode)
            Text("Theme", fontWeight = FontWeight.SemiBold)
            Chips(Presets, preview ?: preset, { it.label }) { preview = it }
            Text(
                "Themes are for light mode. Dark is one plain dark look without any lighting; " +
                    "applying a theme switches to Light.",
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = { onPreset(Presets[0]) }) { Text("Reset to default") }
        }
        Section("Device & performance", "Specs and encoder support", open, toggle) {
            OutlinedButton(onClick = onDevice) { Text("Open device dashboard") }
        }
        Section("Storage", "${Formatter.formatFileSize(context, Library(context).freeBytes())} free", open, toggle) {
            Text("New recordings are in the Gallery (Movies/ProScreenRecorder). Videos you Save in App are private to this app; uninstalling or clearing data deletes them.")
        }
        Section("Privacy & permissions", "Recordings stay on this phone", open, toggle) {
            Text("Microphone and audio capture: ${if (granted(Manifest.permission.RECORD_AUDIO)) "allowed" else "not allowed"}")
            Text("Android asks before every screen capture.")
            OutlinedButton(onClick = {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")),
                )
            }) { Text("Manage permissions") }
        }
        Section("Updates & about", "Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", open, toggle) {
            UpdatePanel()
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
                        if (dark) onMode(ThemeMode.LIGHT)
                        preview = null
                    }) { Text("Apply") }
                },
                dismissButton = { TextButton(onClick = { preview = null }) { Text("Cancel") } },
            )
        }
    }
}
