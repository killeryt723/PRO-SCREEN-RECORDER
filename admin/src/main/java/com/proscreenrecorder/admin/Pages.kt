package com.proscreenrecorder.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.proscreenrecorder.shared.AppConfig
import com.proscreenrecorder.shared.LinkSpec
import com.proscreenrecorder.shared.Notice
import org.json.JSONObject
import kotlin.math.roundToInt

/** "@name" becomes an Instagram address; anything else must be a secure web address. */
private fun linkAddress(typed: String): String {
    val text = typed.trim()
    if (text.startsWith("@") && text.length > 1) return AppConfig.safeUrl("https://instagram.com/" + text.drop(1))
    return AppConfig.safeUrl(if (text.contains("://") || text.isEmpty()) text else "https://$text")
}

@Composable
fun AdminActivity.LinksPage() {
    var title by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var onHome by remember { mutableStateOf(false) }
    draft.links.forEachIndexed { i, link ->
        SoftPanel {
            Text(link.title, fontWeight = FontWeight.Bold)
            Text("${link.url}\n${if (link.onHome) "Home aur Settings mein" else "Settings > Follow us mein"}", fontSize = 12.sp)
            TextButton(onClick = { edit(draft.copy(links = draft.links.filterIndexed { n, _ -> n != i })) }) { Text("Hatao") }
        }
    }
    SoftPanel {
        Text("Naya link", fontWeight = FontWeight.Bold)
        OutlinedTextField(title, { title = it.take(30) }, Modifier.fillMaxWidth(), label = { Text("Naam (jaise Instagram)") })
        OutlinedTextField(address, { address = it.take(500) }, Modifier.fillMaxWidth(), label = { Text("Link, ya @instagram_id") })
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Home screen par bhi dikhao", Modifier.weight(1f), fontSize = 13.sp)
            Switch(onHome, { onHome = it })
        }
        Button(
            onClick = {
                edit(draft.copy(links = draft.links + LinkSpec(title.trim(), linkAddress(address), onHome)))
                title = ""
                address = ""
            },
            enabled = title.isNotBlank() && linkAddress(address).isNotEmpty() && draft.links.size < 20,
        ) { Text("Link jodo") }
    }
}

@Composable
fun AdminActivity.MessagePage() {
    var message by remember { mutableStateOf("") }
    SoftPanel {
        Text("Users ko message (popup)", fontWeight = FontWeight.Bold)
        draft.notice?.let { Text("Pichhla: ${it.text}", fontSize = 12.sp) }
        OutlinedTextField(message, { message = it.take(1500) }, Modifier.fillMaxWidth(), label = { Text("Message") }, maxLines = 6)
        Button(
            onClick = {
                edit(draft.copy(notice = Notice(System.currentTimeMillis(), "Message", message.trim())))
                message = ""
                status = "Message tayyar hai. ✎ menu mein \"Publish\" dabao."
            },
            enabled = message.isNotBlank(),
        ) { Text("Message tayyar karo") }
    }
    var version by remember { mutableStateOf(draft.whatsNewVersion) }
    var text by remember { mutableStateOf(draft.whatsNew) }
    SoftPanel {
        Text("Update ke baad \"Naya kya hai\"", fontWeight = FontWeight.Bold)
        Text("Khaali chhodo to har version ka apna text apne aap dikhega. Badalna ho to version aur text likho.", fontSize = 12.sp)
        OutlinedTextField(version, { version = it.take(30) }, Modifier.fillMaxWidth(), label = { Text("Version, jaise 0.4.0-test.12") })
        OutlinedTextField(text, { text = it.take(1500) }, Modifier.fillMaxWidth(), label = { Text("Text") }, maxLines = 8)
        Button(onClick = {
            edit(draft.copy(whatsNewVersion = version.trim(), whatsNew = text.trim()))
            status = "Save ho gaya. ✎ menu mein \"Publish\" dabao."
        }) { Text("Save") }
    }
}

@Composable
fun AdminActivity.ReleasesPage(builds: List<String>) {
    var confirm by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    var editing by remember { mutableStateOf<Release?>(null) }
    SoftPanel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Sirf \"stable\" versions users ko do", Modifier.weight(1f), fontSize = 13.sp)
            Switch(!draft.includeTest, { edit(draft.copy(includeTest = !it)) })
        }
        Text("Band ho to har naya version sabko update mein aata hai.", fontSize = 12.sp)
    }
    Button(
        onClick = {
            confirm = "Naya version banayein? Pehle saare tests chalenge (lagbhag ek ghanta), pass hone par hi users tak jayega." to
                { loadReleases("Build shuru ho gaya") { it.buildAndPublish() } }
        },
        enabled = !busy,
    ) { Text("Naya version banao aur bhejo") }
    OutlinedButton(onClick = { loadReleases() }, enabled = !busy) { Text("Refresh") }
    if (builds.isNotEmpty()) SoftPanel {
        Text("Haal ke builds", fontWeight = FontWeight.Bold)
        builds.forEach { Text(it, fontSize = 12.sp) }
    }
    releases.forEach { release ->
        SoftPanel {
            Text(release.tag, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            val state = when {
                release.draft -> "Wapas liya gaya"
                release.prerelease -> "Test (experimental)"
                else -> "Stable"
            }
            Text("$state · rollout ${rolloutOf(release.notes)}% · ${release.downloads} downloads", fontSize = 12.sp)
            TextButton(onClick = { editing = release }) { Text("Notes aur rollout") }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    val hide = !release.draft
                    val word = if (hide) "Wapas lo" else "Publish karo"
                    confirm = "$word: ${release.tag}?" to {
                        loadReleases("$word ${release.tag}") { it.update(release.id, JSONObject().put("draft", hide)) }
                    }
                }, enabled = !busy) { Text(if (release.draft) "Publish" else "Wapas lo") }
                OutlinedButton(onClick = {
                    val test = !release.prerelease
                    val word = if (test) "test" else "stable"
                    confirm = "${release.tag} ko $word mark karein? Stable tabhi karo jab asli phone par check kar liya ho." to {
                        loadReleases("Marked ${release.tag} $word") { it.update(release.id, JSONObject().put("prerelease", test)) }
                    }
                }, enabled = !busy) { Text(if (release.prerelease) "Stable karo" else "Test karo") }
            }
        }
    }
    confirm?.let { (question, yes) ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            text = { Text(question) },
            confirmButton = { Button(onClick = { confirm = null; yes() }) { Text("Haan") } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Nahi") } },
        )
    }
    editing?.let { release ->
        var notes by remember(release) { mutableStateOf(withRollout(release.notes, 100)) }
        var percent by remember(release) { mutableStateOf(rolloutOf(release.notes).toFloat()) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(release.tag) },
            text = {
                Column {
                    OutlinedTextField(notes, { notes = it }, Modifier.fillMaxWidth(), label = { Text("Release notes") }, maxLines = 10)
                    Text("${percent.roundToInt()}% phones ko do", Modifier.padding(top = 8.dp))
                    Slider(percent, { percent = it }, valueRange = 0f..100f, steps = 19)
                }
            },
            confirmButton = {
                Button(onClick = {
                    editing = null
                    val body = withRollout(notes, percent.roundToInt())
                    loadReleases("Edited ${release.tag}") { it.update(release.id, JSONObject().put("body", body)) }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } },
        )
    }
}
