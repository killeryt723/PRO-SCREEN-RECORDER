package com.proscreenrecorder.ui

import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.proscreenrecorder.data.DeviceInfo
import com.proscreenrecorder.data.Library

@Composable
private fun Panel(title: String, rows: List<Pair<String, String>>) {
    val p = LocalPreset.current
    val shape = RoundedCornerShape(12.dp)
    GlowCard {
        Text(title, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp, color = p.primary, fontSize = 13.sp)
        rows.forEach { (label, value) ->
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp).clip(shape)
                    .background(p.primary.copy(alpha = 0.07f))
                    .border(1.dp, p.primary.copy(alpha = 0.18f), shape)
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.4f))
                Text(value, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.6f))
            }
        }
    }
}

@Composable
fun ToolsScreen() {
    val context = LocalContext.current
    val device = remember { DeviceInfo.read(context) }
    val details = remember { DeviceInfo.details(context) }
    val support = remember { DeviceInfo.encoderSupport() }
    val memory = remember { DeviceInfo.memory(context) }
    val library = remember { Library(context) }
    Screen("Device") {
        Panel(
            device.model,
            listOf("Chipset ID" to device.cpu, "Display" to device.display, "Refresh" to device.refresh, "Android" to device.os),
        )
        GlowCard {
            val used = 1f - memory.first.toFloat() / memory.second
            Text("Memory in use ${(used * 100).toInt()}%", fontWeight = FontWeight.Bold)
            LinearProgressIndicator(progress = { used }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(10.dp))
            Spacer(Modifier.height(8.dp))
            Text("${Formatter.formatFileSize(context, memory.first)} available of ${Formatter.formatFileSize(context, memory.second)}")
            Text("${Formatter.formatFileSize(context, library.freeBytes())} storage free")
        }
        Panel("PROCESSOR & GRAPHICS", details)
        Panel(
            "RECORDING CAPABILITY (H.264)",
            support.map { (name, ok) -> name to if (ok) "Accepted by encoder" else "Not accepted" } +
                ("Suggested profile" to (support.lastOrNull { it.second && it.first.endsWith("30 FPS") }?.first ?: "720p 30 FPS")),
        )
        Text("Reported by Android. This is not a performance test.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
