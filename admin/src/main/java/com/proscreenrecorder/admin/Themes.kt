package com.proscreenrecorder.admin

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.proscreenrecorder.shared.ThemeSpec
import com.proscreenrecorder.ui.LightMotion
import com.proscreenrecorder.ui.Pattern
import com.proscreenrecorder.ui.colourOf
import com.proscreenrecorder.ui.themedBackground
import com.proscreenrecorder.ui.toPreset
import kotlin.math.roundToInt

/** Ready-made starting points, so a theme needs only a few taps. */
private val STARTS = listOf(
    ThemeSpec("", "Soft White", accent = "#0A6FE0"),
    ThemeSpec("", "Gold", lightBack = "#F6F1E7", lightCard = "#FBF7EF", darkBack = "#15130F", darkCard = "#1E1B15",
        accent = "#B8860B", light1 = "#FFD700", light2 = "#FF8C00"),
    ThemeSpec("", "Neon Pink", lightBack = "#F8ECF4", lightCard = "#FDF5FA", darkBack = "#140A12", darkCard = "#1F111C",
        accent = "#E0218A", light1 = "#FF4FD8", light2 = "#7C4DFF", motion = "DOUBLE"),
    ThemeSpec("", "Mint Glow", lightBack = "#E8F5F0", lightCard = "#F3FBF8", darkBack = "#0B1512", darkCard = "#12201B",
        accent = "#0B8F6A", light1 = "#3DFFC0", light2 = "#00B0FF", motion = "BREATHE"),
)

private fun hex(colour: Color) = "#%06X".format(colour.toArgb() and 0xFFFFFF)

@Composable
fun AdminActivity.ThemeStudio() {
    var editing by remember { mutableStateOf<ThemeSpec?>(null) }
    val open = editing
    if (open != null) {
        BackHandler { editing = null }
        ThemeEditor(open, onCancel = { editing = null }) { saved ->
            val others = draft.themes.filter { it.id != saved.id }
            val index = draft.themes.indexOfFirst { it.id == saved.id }.takeIf { it >= 0 } ?: others.size
            edit(draft.copy(themes = others.toMutableList().apply { add(index, saved) }))
            editing = null
            status = "Theme save ho gaya. App mein bhejne ke liye neeche \"Publish to app\" dabao."
        }
        return
    }
    Text("Naya theme kisi ek se shuru karo:", fontSize = 13.sp)
    Chips(STARTS, null, { "+ ${it.name}" }) { start ->
        editing = start.copy(id = "custom-${System.currentTimeMillis()}", name = "My ${start.name}")
    }
    SoftPanel {
        Text("Soft Black & White (built-in)", fontWeight = FontWeight.Bold)
        if (draft.defaultTheme.isEmpty()) Text("Default theme", fontSize = 12.sp, color = LocalLook.current.primary)
        else TextButton(onClick = { edit(draft.copy(defaultTheme = "")) }) { Text("Default banao") }
    }
    draft.themes.forEach { theme ->
        SoftPanel(look = theme.toPreset()) {
            val look = theme.toPreset()
            Text(theme.name, fontWeight = FontWeight.Bold, color = look.text)
            if (draft.defaultTheme == theme.id) Text("Default theme", fontSize = 12.sp, color = look.primary)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { editing = theme }) { Text("Edit", color = look.primary) }
                if (draft.defaultTheme != theme.id) {
                    TextButton(onClick = { edit(draft.copy(defaultTheme = theme.id)) }) { Text("Default", color = look.primary) }
                }
                TextButton(onClick = {
                    edit(draft.copy(
                        themes = draft.themes.filter { it.id != theme.id },
                        defaultTheme = draft.defaultTheme.takeIf { it != theme.id }.orEmpty(),
                    ))
                }) { Text("Delete", color = look.primary) }
            }
        }
    }
}

@Composable
private fun AdminActivity.ThemeEditor(start: ThemeSpec, onCancel: () -> Unit, onSave: (ThemeSpec) -> Unit) {
    var theme by remember { mutableStateOf(start) }
    var dark by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var colour by remember { mutableStateOf<Pair<String, Pair<String, (String) -> ThemeSpec>>?>(null) }
    val look = theme.toPreset().let { if (dark) it.night ?: it else it }

    // The card stays on top of the settings so every change is seen at once.
    Box(Modifier.fillMaxWidth().clip(look.shape).themedBackground(look).padding(14.dp)) {
        SoftPanel(look = look) {
            Text(theme.name, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = look.text)
            Text("Aisa dikhega", fontSize = 12.sp, color = look.muted)
            Button(onClick = {}) { Text("SET UP & RECORD") }
        }
    }
    LightDarkChips(dark) { dark = it }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { testing = true }) { Text("Test (full preview)") }
        OutlinedButton(onClick = { onSave(theme.copy(name = theme.name.ifBlank { "My theme" })) }) { Text("Save theme") }
        TextButton(onClick = onCancel) { Text("Cancel") }
    }
    OutlinedTextField(theme.name, { theme = theme.copy(name = it.take(24)) }, Modifier.fillMaxWidth(), label = { Text("Theme ka naam") })

    Title("Animation")
    Chips(LightMotion.entries, LightMotion.entries.firstOrNull { it.name == theme.motion }, { it.label }) { theme = theme.copy(motion = it.name) }
    Title("Animation speed: ${"%.1f".format(theme.speed)}x")
    Slider(theme.speed.toFloat(), { theme = theme.copy(speed = (it * 10).roundToInt() / 10.0) }, valueRange = 0.2f..4f)
    Title("Kone ki golai: ${theme.corner}")
    Slider(theme.corner.toFloat(), { theme = theme.copy(corner = it.roundToInt()) }, valueRange = 0f..36f)
    Title("Ubhaar (shadow): ${theme.depth}")
    Slider(theme.depth.toFloat(), { theme = theme.copy(depth = it.roundToInt()) }, valueRange = 0f..10f)
    Title("Background pattern")
    Chips(Pattern.entries, Pattern.entries.firstOrNull { it.name == theme.pattern }, { it.name.lowercase() }) {
        theme = theme.copy(pattern = it.name)
    }

    val rows: List<Pair<String, Pair<String, (String) -> ThemeSpec>>> = listOf(
        "Button / accent colour" to (theme.accent to { v: String -> theme.copy(accent = v) }),
        "Light colour 1" to (theme.light1 to { v: String -> theme.copy(light1 = v) }),
        "Light colour 2" to (theme.light2 to { v: String -> theme.copy(light2 = v) }),
    ) + if (dark) {
        listOf(
            "Dark: background" to (theme.darkBack to { v: String -> theme.copy(darkBack = v) }),
            "Dark: card" to (theme.darkCard to { v: String -> theme.copy(darkCard = v) }),
            "Dark: text" to (theme.darkText to { v: String -> theme.copy(darkText = v) }),
        )
    } else {
        listOf(
            "Light: background" to (theme.lightBack to { v: String -> theme.copy(lightBack = v) }),
            "Light: card" to (theme.lightCard to { v: String -> theme.copy(lightCard = v) }),
            "Light: text" to (theme.lightText to { v: String -> theme.copy(lightText = v) }),
        )
    }
    Title("Colours (${if (dark) "dark" else "light"} mode)")
    rows.forEach { row ->
        Row(Modifier.fillMaxWidth().clickable { colour = row }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Swatch(colourOf(row.second.first), 32)
            Text(row.first, Modifier.padding(start = 12.dp))
        }
    }
    colour?.let { (name, value) ->
        ColourPicker(name, value.first, { colour = null }) { theme = value.second(it) }
    }
    if (testing) {
        Dialog(onDismissRequest = { testing = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Column(
                Modifier.fillMaxSize().themedBackground(look).safeDrawingPadding().verticalScroll(rememberScrollState()).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = { testing = false }) { Text("Band karo") }
                    Box(Modifier.padding(start = 12.dp)) { LightDarkChips(dark) { dark = it } }
                }
                AppPreview(look)
            }
        }
    }
}

@Composable
private fun Title(text: String) = Text(text, fontWeight = FontWeight.Bold, fontSize = 14.sp)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Chips(all: List<T>, selected: T?, label: (T) -> String, onPick: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        all.forEach { FilterChip(it == selected, { onPick(it) }, { Text(label(it)) }) }
    }
}

@Composable
private fun Swatch(colour: Color, size: Int, modifier: Modifier = Modifier) {
    Box(modifier.size(size.dp).clip(CircleShape).background(colour).border(1.dp, Color.Gray, CircleShape))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColourPicker(title: String, start: String, onClose: () -> Unit, onPick: (String) -> Unit) {
    var colour by remember { mutableStateOf(colourOf(start)) }
    var typed by remember { mutableStateOf(start) }
    fun set(value: Color) {
        colour = value
        typed = hex(value)
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        "#FFFFFF", "#EDECE8", "#161618", "#000000", "#0A6FE0", "#00C8FF", "#7C4DFF", "#E0218A",
                        "#FF3B30", "#FF8C00", "#FFD700", "#0B8F6A",
                    ).forEach { Swatch(colourOf(it), 34, Modifier.clickable { set(colourOf(it)) }) }
                }
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Swatch(colour, 56) }
                Slider(colour.red, { set(colour.copy(red = it)) })
                Slider(colour.green, { set(colour.copy(green = it)) })
                Slider(colour.blue, { set(colour.copy(blue = it)) })
                Text("Laal, hara, neela", fontSize = 11.sp)
                OutlinedTextField(typed, {
                    typed = it.take(7)
                    if (Regex("#[0-9A-Fa-f]{6}").matches(typed)) colour = colourOf(typed)
                }, label = { Text("Code (#RRGGBB)") })
            }
        },
        confirmButton = { Button(onClick = { onPick(hex(colour)); onClose() }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}

@Composable
fun LightDarkChips(dark: Boolean, onChange: (Boolean) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(!dark, { onChange(false) }, { Text("Light") })
        FilterChip(dark, { onChange(true) }, { Text("Dark") })
    }
}
