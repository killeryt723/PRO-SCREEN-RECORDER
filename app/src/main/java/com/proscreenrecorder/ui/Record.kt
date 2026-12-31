package com.proscreenrecorder.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.proscreenrecorder.record.Limits
import com.proscreenrecorder.data.DeviceInfo
import com.proscreenrecorder.data.Library
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.proscreenrecorder.R
import com.proscreenrecorder.record.AudioMode
import com.proscreenrecorder.record.FloatingControlsService
import com.proscreenrecorder.record.FloatingState
import com.proscreenrecorder.record.Orientation
import com.proscreenrecorder.record.RecordConfig
import com.proscreenrecorder.record.RecorderState
import kotlinx.coroutines.delay

@Composable
private fun Option(selected: Boolean, enabled: Boolean, icon: Int, title: String, detail: String, onClick: () -> Unit) {
    val p = LocalPreset.current
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().padding(top = 10.dp).clip(shape)
            .background(p.primary.copy(alpha = if (selected) 0.14f else 0.04f))
            .border(if (selected) 2.dp else 1.dp, p.primary.copy(alpha = if (selected) 1f else 0.2f), shape)
            .clickable(enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), null, tint = if (enabled) p.primary else p.muted)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Bold, color = if (enabled) p.text else p.muted)
            Text(detail, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        RadioButton(selected, onClick = null, enabled = enabled)
    }
}

@Composable
fun RecordScreen(
    config: RecordConfig,
    onConfig: (RecordConfig) -> Unit,
    onStart: () -> Unit,
    onControl: (String) -> Unit,
) {
    var elapsed by remember { mutableLongStateOf(0) }
    LaunchedEffect(RecorderState.recording, RecorderState.paused) {
        do {
            elapsed = RecorderState.elapsedMs()
            delay(500)
        } while (RecorderState.recording && !RecorderState.paused)
    }
    Screen("Record") {
        GlowCard {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    when {
                        RecorderState.saving -> "Saving…"
                        RecorderState.waiting -> "Waiting for your game…"
                        RecorderState.paused -> "Paused"
                        RecorderState.recording -> "● Recording"
                        else -> "Ready to record"
                    },
                    fontWeight = FontWeight.Bold,
                )
                Text(formatTime(elapsed), fontSize = 56.sp, fontWeight = FontWeight.Light)
                Spacer(Modifier.height(8.dp))
                if (RecorderState.recording) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(onClick = { onControl(if (RecorderState.paused) "resume" else "pause") }) {
                            Text(if (RecorderState.paused) "Resume" else "Pause")
                        }
                        OutlinedButton(onClick = { onControl("stop") }) { Text("Stop & save") }
                    }
                } else if (RecorderState.waiting) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(onClick = { onControl("now") }) { Text("Record now") }
                        OutlinedButton(onClick = { onControl("stop") }) { Text("Cancel") }
                    }
                } else {
                    GradientButton("START RECORDING", Color(0xFFE5484D), onStart, enabled = !RecorderState.saving)
                }
            }
        }
        val context = LocalContext.current
        GlowCard {
            var hide by remember(FloatingState.configVersion) { mutableStateOf(FloatingState.hideWhileRecording(context)) }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Floating bubble", fontWeight = FontWeight.Bold)
                    Text(
                        "Open your game or app, tap the round button, then Record. While recording it offers pause, stop, brush and tools.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedButton(
                    onClick = {
                        if (!Settings.canDrawOverlays(context)) {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${context.packageName}"),
                                ),
                            )
                        } else if (FloatingState.active) {
                            FloatingControlsService.stop(context)
                        } else {
                            FloatingControlsService.start(context)
                        }
                    },
                ) {
                    Text(
                        when {
                            !Settings.canDrawOverlays(context) -> "Allow"
                            FloatingState.active -> "Hide"
                            else -> "Show"
                        },
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Hide button while recording")
                    Text(
                        if (hide) "The video stays clean. Pause or stop from the notification; no brush."
                        else "The button fades to the edge. In a full-screen recording it, the brush panel and " +
                            "drawings are in the video.",
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(hide, { hide = it; FloatingState.setHideWhileRecording(context, it) })
            }
            Text(
                "If the button's Record, Home or Settings do nothing, open App info and allow " +
                    "pop-up windows from the background (the name differs between phones).",
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")),
                )
            }) { Text("Open App info") }
        }
        RecorderState.message?.let { GlowCard { Text(it) } }
        if (!RecorderState.recording) {
            RecommendedCard(config, onConfig)
            GlowCard {
                Text("Capture mode", fontWeight = FontWeight.Bold)
                CaptureOptions(config, onConfig)
            }
            GlowCard {
                Text("Audio source", fontWeight = FontWeight.Bold)
                AudioOptions(config, onConfig)
            }
            GlowCard {
                Text("Quality", fontWeight = FontWeight.Bold)
                QualityOptions(config, onConfig)
                val minutes = Limits.minutes(
                    Library(context).freeBytes(), config.mbps, config.audio != AudioMode.NONE,
                    Limits.maxFile(Build.VERSION.SDK_INT),
                )
                Text(
                    tr(
                        if (Build.VERSION.SDK_INT >= 30) {
                            "No time limit: recording goes on until you stop it. Free storage is about %s min at this quality; if the phone fills up, the video is saved."
                        } else {
                            "On Android 10 one recording stops at 3.8 GB, about %s min at this quality, and is saved."
                        },
                        minutes,
                    ),
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun CaptureOptions(config: RecordConfig, onConfig: (RecordConfig) -> Unit) {
    val singleAppSupported = Build.VERSION.SDK_INT >= 34
    val single = config.singleApp && singleAppSupported
    Option(!single, true, R.drawable.ic_phone, "Full screen", "Everything shown on your phone") {
        onConfig(config.copy(singleApp = false))
    }
    Option(
        single, singleAppSupported, R.drawable.ic_tools, "Single app",
        if (singleAppSupported) "In Android's prompt, choose \"A single app\", then pick the app"
        else "Needs Android 14 or newer. This phone can record the full screen.",
    ) { onConfig(config.copy(singleApp = true)) }
    Text("Video shape", Modifier.padding(top = 12.dp), fontWeight = FontWeight.SemiBold)
    Chips(Orientation.entries, config.orientation, { it.label }) { onConfig(config.copy(orientation = it)) }
    Text(
        "Auto: after Start, open your game. Recording begins when the screen turns landscape; " +
            "for portrait tap Record now in the notification, or wait 30 seconds. A video keeps one " +
            "shape: if the screen turns later, that part is fitted with black bars. For games use " +
            "Sharp gaming: a square video that keeps full sharpness in portrait and landscape.",
        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
fun AudioOptions(config: RecordConfig, onConfig: (RecordConfig) -> Unit) {
    AudioMode.entries.forEach { mode ->
        val (icon, detail) = when (mode) {
            AudioMode.BOTH -> R.drawable.ic_mic to "App sound mixed with your voice"
            AudioMode.SYSTEM -> R.drawable.ic_speaker to "Only apps that allow capture; your voice is not recorded"
            AudioMode.MIC -> R.drawable.ic_mic to "Your voice and surroundings"
            AudioMode.NONE -> R.drawable.ic_mute to "Video without sound"
        }
        Option(config.audio == mode, true, icon, mode.label, detail) { onConfig(config.copy(audio = mode)) }
    }
    if (config.audio.usesSystem) {
        Text(tr("System volume %s", "${(config.systemGain * 100).toInt()}%"), Modifier.padding(top = 10.dp))
        Slider(config.systemGain, { onConfig(config.copy(systemGain = it)) }, valueRange = 0f..2f)
    }
    if (config.audio.usesMic) {
        Text(tr("Mic volume %s", "${(config.micGain * 100).toInt()}%"), Modifier.padding(top = 10.dp))
        Slider(config.micGain, { onConfig(config.copy(micGain = it)) }, valueRange = 0f..2f)
    }
}

@Composable
fun QualityOptions(config: RecordConfig, onConfig: (RecordConfig) -> Unit) {
    Text("Resolution", color = MaterialTheme.colorScheme.onSurfaceVariant)
    Chips(listOf(720, 1080, 1440), config.shortSide, { "${it}p" }) { onConfig(config.copy(shortSide = it)) }
    Text("Frame rate", color = MaterialTheme.colorScheme.onSurfaceVariant)
    Chips(listOf(30, 60), config.fps, { "$it FPS" }) { onConfig(config.copy(fps = it)) }
    Text("Bitrate", color = MaterialTheme.colorScheme.onSurfaceVariant)
    Chips(listOf(4, 8, 16, 24), config.mbps, { "$it Mbps" }) { onConfig(config.copy(mbps = it)) }
}

/** Wraps onto new lines, so long labels are never squeezed. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> Chips(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { option ->
            FilterChip(selected = option == selected, onClick = { onSelect(option) }, label = { Text(label(option)) })
        }
    }
}

/** Settings chosen from what this phone's screen and encoder can do. */
@Composable
fun RecommendedCard(config: RecordConfig, onConfig: (RecordConfig) -> Unit) {
    val context = LocalContext.current
    val device = remember { DeviceInfo.read(context) }
    val best = remember(config) { DeviceInfo.recommended(context, config) }
    GlowCard {
        Text(tr("Recommended for %s", device.model), fontWeight = FontWeight.Bold)
        Text(
            "${tr(best.orientation.label)} · ${tr("Up to %sp", best.shortSide)} · ${best.fps} FPS · ${best.mbps} Mbps\n" +
                tr("A game keeps the screen's full sharpness even if you start in portrait. The video is square: crop it to 16:9 when editing a game."),
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (best == config) {
            Text("In use", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        } else {
            OutlinedButton(onClick = { onConfig(best) }) { Text("Use recommended") }
        }
    }
}
