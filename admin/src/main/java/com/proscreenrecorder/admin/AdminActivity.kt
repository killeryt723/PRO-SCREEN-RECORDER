package com.proscreenrecorder.admin

import android.app.Activity
import android.app.KeyguardManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import kotlin.concurrent.thread
import kotlin.math.roundToInt

class AdminActivity : ComponentActivity() {
    private var unlocked by mutableStateOf(false)
    private var releases by mutableStateOf(listOf<Release>())
    private var builds by mutableStateOf(listOf<String>())
    private var status by mutableStateOf("")
    private var busy by mutableStateOf(false)

    private val unlock = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == Activity.RESULT_OK) unlocked = true else finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Keeps the token and release controls out of screenshots and screen recordings.
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val keyguard = getSystemService(KeyguardManager::class.java)
        @Suppress("DEPRECATION")
        val ask = keyguard.createConfirmDeviceCredentialIntent("PSR Admin", "Unlock to manage releases")
        if (ask == null) unlocked = true else unlock.launch(ask)
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize()) {
                    if (unlocked) Screen() else Text("Locked", Modifier.safeDrawingPadding().padding(24.dp))
                }
            }
        }
    }

    /** Runs one GitHub action off the main thread, then reloads the lists. */
    private fun run(done: String, action: (GitHub) -> Unit) {
        val token = TokenStore.load(this) ?: return
        if (busy) return
        busy = true
        status = "Working…"
        thread {
            val github = GitHub(token)
            val result = runCatching {
                action(github)
                if (done.isNotEmpty()) TokenStore.record(this, done)
                github.releases() to runCatching { github.recentBuilds() }.getOrDefault(emptyList())
            }
            runOnUiThread {
                busy = false
                result.fold(
                    { releases = it.first; builds = it.second; status = done },
                    { status = it.message ?: "Failed" },
                )
            }
        }
    }

    @Composable
    private fun Screen() {
        var token by remember { mutableStateOf(TokenStore.load(this)) }
        var confirm by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
        var editing by remember { mutableStateOf<Release?>(null) }
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("PSR Admin", fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Text(REPO, fontSize = 12.sp)
            if (token == null) {
                var typed by remember { mutableStateOf("") }
                Text(
                    "Paste a fine-grained GitHub token made only for this repository, with " +
                        "Contents: read and write, and Actions: read and write. It stays encrypted on this phone.",
                )
                OutlinedTextField(
                    typed, { typed = it.trim() }, Modifier.fillMaxWidth(), label = { Text("GitHub token") },
                    visualTransformation = PasswordVisualTransformation(), singleLine = true,
                )
                Button(onClick = { TokenStore.save(this@AdminActivity, typed); token = typed }, enabled = typed.length > 20) {
                    Text("Save token")
                }
                return@Column
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { run("") {} }, enabled = !busy) { Text("Refresh") }
                OutlinedButton(onClick = {
                    confirm = "Forget the token on this phone?" to {
                        TokenStore.forget(this@AdminActivity); releases = emptyList(); token = null
                    }
                }) { Text("Sign out") }
            }
            OutlinedButton(onClick = {
                confirm = "Build main, run all tests and publish a new experimental release? It takes a while and is published only if the tests pass." to
                    { run("Started a build") { it.buildAndPublish() } }
            }, enabled = !busy) { Text("Build & publish new version") }
            if (status.isNotEmpty()) Text(status, fontWeight = FontWeight.SemiBold)
            if (builds.isNotEmpty()) Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Text("Recent builds", fontWeight = FontWeight.Bold)
                    builds.forEach { Text(it, fontSize = 12.sp) }
                }
            }
            if (releases.isNotEmpty()) {
                val bytes = releases.sumOf { it.bytes } / 1_000_000
                Text("${releases.size} releases · ${releases.sumOf { it.downloads }} downloads · $bytes MB of files")
            }
            releases.forEach { release ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(release.tag, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        val state = when {
                            release.draft -> "Withdrawn (draft): phones are not offered this"
                            release.prerelease -> "Experimental"
                            else -> "Stable"
                        }
                        Text("$state · rollout ${rolloutOf(release.notes)}% · ${release.downloads} downloads", fontSize = 12.sp)
                        TextButton(onClick = { editing = release }) { Text("Edit notes and rollout") }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = {
                                val draft = !release.draft
                                val word = if (draft) "Withdraw" else "Publish"
                                confirm = "$word ${release.tag}?" to {
                                    run("$word ${release.tag}") { it.update(release.id, JSONObject().put("draft", draft)) }
                                }
                            }, enabled = !busy) { Text(if (release.draft) "Publish" else "Withdraw") }
                            OutlinedButton(onClick = {
                                val test = !release.prerelease
                                val word = if (test) "experimental" else "stable"
                                confirm = "Mark ${release.tag} as $word? Only mark a build stable after testing it on real phones." to {
                                    run("Marked ${release.tag} $word") {
                                        it.update(release.id, JSONObject().put("prerelease", test))
                                    }
                                }
                            }, enabled = !busy) { Text(if (release.prerelease) "Make stable" else "Make experimental") }
                        }
                    }
                }
            }
            val history = TokenStore.log(this@AdminActivity)
            if (history.isNotEmpty()) {
                Text("Actions from this phone", fontWeight = FontWeight.Bold)
                history.take(20).forEach { Text(it, fontSize = 11.sp) }
            }
        }
        confirm?.let { (question, yes) ->
            AlertDialog(
                onDismissRequest = { confirm = null },
                text = { Text(question) },
                confirmButton = { Button(onClick = { confirm = null; yes() }) { Text("Yes") } },
                dismissButton = { TextButton(onClick = { confirm = null }) { Text("No") } },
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
                        Text("Offer to ${percent.roundToInt()}% of phones", Modifier.padding(top = 8.dp))
                        Slider(percent, { percent = it }, valueRange = 0f..100f, steps = 19)
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        editing = null
                        val body = withRollout(notes, percent.roundToInt())
                        run("Edited ${release.tag}, rollout ${percent.roundToInt()}%") {
                            it.update(release.id, JSONObject().put("body", body))
                        }
                    }) { Text("Save") }
                },
                dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } },
            )
        }
    }
}
