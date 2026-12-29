package com.proscreenrecorder.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.proscreenrecorder.shared.AppConfig
import com.proscreenrecorder.shared.CardText
import com.proscreenrecorder.ui.Preset
import com.proscreenrecorder.ui.SoftWhite
import com.proscreenrecorder.ui.raised
import com.proscreenrecorder.ui.themedBackground
import com.proscreenrecorder.ui.toPreset

/** The part of the app being changed. */
enum class Part { HEADER, BANNER, RECORD, AUDIO, VIDEOS, LINKS }

/** The app's Home screen drawn with [look]; with [onTap] every part can be tapped to change it. */
@Composable
fun HomePreview(config: AppConfig, look: Preset, onTap: ((Part) -> Unit)? = null) {
    fun tap(part: Part) = if (onTap == null) Modifier else Modifier.clickable { onTap(part) }
    CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides look.text) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).themedBackground(look)
                .border(3.dp, look.muted.copy(alpha = 0.4f), RoundedCornerShape(28.dp)).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SoftPanel(tap(Part.HEADER), look) {
                Text(config.appTitle.ifBlank { "Pro Screen" }, fontWeight = FontWeight.ExtraBold, fontSize = 19.sp)
                Text(config.tagline.ifBlank { "RECORDER" }, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, color = look.primary)
            }
            if (config.banner.isNotBlank()) {
                SoftPanel(tap(Part.BANNER), look) { Text(config.banner, fontWeight = FontWeight.SemiBold) }
            } else if (onTap != null) {
                Text("+ Home par message jodo", tap(Part.BANNER).padding(8.dp), color = look.primary)
            }
            Card(look, config.record, "SCREEN RECORD", "Full screen or a single app", "SET UP & RECORD  →", tap(Part.RECORD))
            Card(look, config.audio, "AUDIO SOURCE", "Game sound, your voice, or both", "CHOOSE AUDIO  →", tap(Part.AUDIO))
            Card(look, config.videos, "MY VIDEOS", "Play and share your recordings", "OPEN VIDEOS  →", tap(Part.VIDEOS))
            config.links.filter { it.onHome }.forEach { Key(look, it.title, tap(Part.LINKS)) }
            if (onTap != null) Text("+ Link jodo / badlo", tap(Part.LINKS).padding(8.dp), color = look.primary)
            Row(
                Modifier.fillMaxWidth().raised(look, RoundedCornerShape(24.dp), 4f).padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                listOf("Home", "Videos", "● Record", "Tools", "Settings").forEachIndexed { i, name ->
                    Text(name, fontSize = 11.sp, color = if (i == 0 || i == 2) look.primary else look.muted)
                }
            }
        }
    }
}

@Composable
private fun Key(look: Preset, text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(46.dp).raised(look, RoundedCornerShape(16.dp), 4f), contentAlignment = Alignment.Center) {
        Text(text, color = look.primary, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
    }
}

@Composable
private fun Card(look: Preset, text: CardText, title: String, subtitle: String, action: String, modifier: Modifier) {
    SoftPanel(modifier, look) {
        Text(text.title.ifBlank { title }, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
        Text(text.subtitle.ifBlank { subtitle }, fontSize = 12.sp, color = look.muted)
        Box(Modifier.padding(top = 8.dp)) { Key(look, action) }
    }
}

/** The theme users get when they have not chosen one. */
fun AppConfig.defaultLook(dark: Boolean): Preset {
    val light = themes.firstOrNull { it.id == defaultTheme }?.toPreset() ?: SoftWhite
    return if (dark) light.night ?: light else light
}

@Composable
fun LightDarkChips(dark: Boolean, onChange: (Boolean) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(!dark, { onChange(false) }, { Text("Light") })
        FilterChip(dark, { onChange(true) }, { Text("Dark") })
    }
}

/** A dialog with one or two lines of text. Empty means: use the app's own words. */
@Composable
fun TextEditor(
    title: String,
    first: Pair<String, String>,
    second: Pair<String, String>?,
    limits: Pair<Int, Int>,
    onClose: () -> Unit,
    onSave: (String, String) -> Unit,
) {
    var a by remember { mutableStateOf(first.second) }
    var b by remember { mutableStateOf(second?.second.orEmpty()) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(a, { a = it.take(limits.first) }, label = { Text(first.first) })
                if (second != null) OutlinedTextField(b, { b = it.take(limits.second) }, label = { Text(second.first) })
                Text("Khaali chhodne par app ka apna text rahega.", fontSize = 12.sp)
            }
        },
        confirmButton = { Button(onClick = { onSave(a.trim(), b.trim()); onClose() }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}

@Composable
fun AdminActivity.Customize() {
    var dark by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Part?>(null) }
    Text("Preview mein kisi bhi hisse par tap karo aur badlo.", fontSize = 13.sp)
    LightDarkChips(dark) { dark = it }
    Button(onClick = { page = Page.THEMES }) { Text("Theme badlo") }
    HomePreview(draft, draft.defaultLook(dark)) { part ->
        if (part == Part.LINKS) page = Page.LINKS else editing = part
    }
    val close = { editing = null }
    @Composable
    fun card(name: String, value: CardText, save: (CardText) -> Unit) =
        TextEditor(name, "Title" to value.title, "Chhota text" to value.subtitle, 30 to 60, close) { a, b -> save(CardText(a, b)) }
    when (editing) {
        Part.HEADER -> TextEditor("Home ka heading", "App ka naam" to draft.appTitle, "Neeche ki line" to draft.tagline, 24 to 40, close) { a, b ->
            edit(draft.copy(appTitle = a, tagline = b))
        }
        Part.BANNER -> TextEditor("Home par message", "Message" to draft.banner, "Link (https://…, optional)" to draft.bannerLink, 160 to 500, close) { a, b ->
            edit(draft.copy(banner = a, bannerLink = AppConfig.safeUrl(b)))
        }
        Part.RECORD -> card("Screen record card", draft.record) { edit(draft.copy(record = it)) }
        Part.AUDIO -> card("Audio card", draft.audio) { edit(draft.copy(audio = it)) }
        Part.VIDEOS -> card("Videos card", draft.videos) { edit(draft.copy(videos = it)) }
        else -> Unit
    }
}
