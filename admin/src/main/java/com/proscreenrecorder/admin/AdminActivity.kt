package com.proscreenrecorder.admin

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.proscreenrecorder.shared.AppConfig
import com.proscreenrecorder.shared.CONFIG_PATH
import com.proscreenrecorder.shared.Notice
import com.proscreenrecorder.ui.Preset
import com.proscreenrecorder.ui.SoftWhite
import com.proscreenrecorder.ui.ThemeMode
import com.proscreenrecorder.ui.edgeLight
import com.proscreenrecorder.ui.lookFor
import com.proscreenrecorder.ui.raised
import com.proscreenrecorder.ui.themedBackground
import java.net.URL
import kotlin.concurrent.thread

enum class Page(val title: String) {
    HOME("PSR Admin"), CUSTOMIZE("Screen Recorder customize"), THEMES("Theme Studio"), LINKS("Links"),
    MESSAGE("Message"), RELEASES("App update / versions"), ACCOUNT("GitHub token"),
    BRAND("App ka naam aur logo"), AI("AI Helper"),
}

class AdminActivity : ComponentActivity() {
    private var unlocked by mutableStateOf(false)
    var page by mutableStateOf(Page.HOME)

    /** What users have now, as far as this phone knows. */
    var live by mutableStateOf(AppConfig())
        private set

    /** What is being edited here; nothing reaches users until Publish. */
    var draft by mutableStateOf(AppConfig())
        private set
    var releases by mutableStateOf(listOf<Release>())
    private var builds by mutableStateOf(listOf<String>())
    var status by mutableStateOf("")
    var busy by mutableStateOf(false)

    private val unlock = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == Activity.RESULT_OK) unlocked = true else finish()
    }

    private fun prefs() = getSharedPreferences("draft", Context.MODE_PRIVATE)

    /** Earlier and undone versions of the draft, for Undo and Redo. */
    private val past = mutableStateListOf<AppConfig>()
    private val future = mutableStateListOf<AppConfig>()

    private fun keep(value: AppConfig) {
        draft = value
        prefs().edit().putString("draft", value.toJson()).apply()
    }

    fun edit(change: AppConfig) {
        if (change == draft) return
        past.add(draft)
        if (past.size > 50) past.removeAt(0)
        future.clear()
        keep(change)
    }

    private fun undo() {
        val before = past.removeLastOrNull() ?: return
        future.add(draft)
        keep(before)
    }

    private fun redo() {
        val after = future.removeLastOrNull() ?: return
        past.add(draft)
        keep(after)
    }

    private fun save() {
        prefs().edit().putString("draft", draft.toJson()).apply()
        status = if (draft == live) "Save hai. Users ke paas bhi yahi settings hain."
        else "Is phone mein save ho gaya. Users tak bhejne ke liye \"Publish to app\" dabao."
    }

    private fun takeLive(value: AppConfig) {
        // Untouched drafts follow what is live; edited ones are kept.
        val untouched = draft == live
        live = value
        prefs().edit().putString("live", value.toJson()).apply()
        if (untouched) keep(value)
    }

    fun discard() = edit(live)

    /** Reads the settings file. No token is needed to look, but with one the answer is never a cached copy. */
    private fun loadLive() {
        val token = TokenStore.load(this)
        thread {
            val value = token?.let { runCatching { GitHub(it).readConfig().first }.getOrNull() } ?: runCatching {
                AppConfig.parse(URL("https://raw.githubusercontent.com/$REPO/main/$CONFIG_PATH").readText())
            }.getOrNull()
            if (value != null) runOnUiThread { takeLive(value) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        live = prefs().getString("live", null)?.let(AppConfig::parse) ?: AppConfig()
        draft = prefs().getString("draft", null)?.let(AppConfig::parse) ?: live
        loadLive()
        val keyguard = getSystemService(KeyguardManager::class.java)
        @Suppress("DEPRECATION")
        val ask = keyguard.createConfirmDeviceCredentialIntent("PSR Admin", "Unlock to manage the app")
        if (ask == null) unlocked = true else unlock.launch(ask)
        setContent {
            AdminTheme {
                if (unlocked) Screen() else Text("Locked", Modifier.safeDrawingPadding().padding(24.dp))
            }
        }
    }

    /** Runs GitHub work off the main thread. [after] gets the result back on the main thread. */
    fun <T> github(working: String, action: (GitHub) -> T, after: (T) -> Unit) {
        val token = TokenStore.load(this)
        if (token == null) {
            page = Page.ACCOUNT
            status = "Pehle GitHub token daalo"
            return
        }
        if (busy) return
        busy = true
        status = working
        thread {
            val result = runCatching { action(GitHub(token)) }
            runOnUiThread {
                busy = false
                result.fold({ status = ""; after(it) }, { status = it.message ?: "Nahi ho paya" })
            }
        }
    }

    fun loadReleases(done: String = "", action: (GitHub) -> Unit = {}) {
        github("Ruko…", {
            action(it)
            if (done.isNotEmpty()) TokenStore.record(this, done)
            it.releases() to runCatching { it.recentBuilds() }.getOrDefault(emptyList())
        }) { (list, runs) ->
            releases = list
            builds = runs
            status = done
        }
    }

    private fun publish(text: String, popup: Boolean, force: Boolean, conflict: () -> Unit) {
        val notice = if (popup && text.isNotBlank()) Notice(System.currentTimeMillis(), "Naya update", text) else draft.notice
        val next = draft.copy(notice = notice)
        val seen = live
        github("Publish ho raha hai…", { api ->
            val (now, sha) = api.readConfig()
            // Somebody changed the file on GitHub since this draft was started.
            if (!force && now.copy(notice = null) != seen.copy(notice = null)) return@github false
            api.writeConfig(next, sha, "Settings from the admin app")
            TokenStore.record(this, "Published: " + text.lines().joinToString("; ").take(160))
            true
        }) { done ->
            if (!done) {
                conflict()
            } else {
                keep(next)
                takeLive(next)
                status = "Publish ho gaya. App kholne par kuch minute mein dikhega."
            }
        }
    }

    @Composable
    private fun Screen() {
        var publishing by remember { mutableStateOf(false) }
        var conflict by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
        val look = LocalLook.current
        BackHandler(page != Page.HOME) { page = Page.HOME }
        Column(Modifier.fillMaxSize().themedBackground(look).safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (page != Page.HOME) TextButton(onClick = { page = Page.HOME }) { Text("‹ Back") }
                Text(page.title, Modifier.weight(1f), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
            }
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (status.isNotEmpty()) Text(status, fontWeight = FontWeight.SemiBold, color = look.primary)
                when (page) {
                    Page.HOME -> Dashboard()
                    Page.CUSTOMIZE -> Customize()
                    Page.THEMES -> ThemeStudio()
                    Page.LINKS -> LinksPage()
                    Page.MESSAGE -> MessagePage()
                    Page.RELEASES -> ReleasesPage(builds)
                    Page.ACCOUNT -> AccountPage()
                    Page.BRAND -> BrandPage()
                    Page.AI -> AiPage()
                }
            }
            val editor = page == Page.CUSTOMIZE || page == Page.THEMES || page == Page.LINKS || page == Page.MESSAGE
            if (editor || draft != live) {
                SoftPanel(Modifier.padding(12.dp)) {
                    if (draft != live) Text("Badlav abhi sirf is phone mein hain.", fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { undo() }, enabled = past.isNotEmpty()) { Text("↶ Undo") }
                        TextButton(onClick = { redo() }, enabled = future.isNotEmpty()) { Text("↷ Redo") }
                        TextButton(onClick = { save() }) { Text("Save") }
                    }
                    if (draft != live) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { publishing = true }, enabled = !busy) { Text("Publish to app") }
                        TextButton(onClick = { discard() }) { Text("Hatao") }
                    }
                }
            }
        }
        if (publishing) {
            val found = remember { AppConfig.changes(live, draft) }
            var text by remember { mutableStateOf(found.joinToString("\n") { "• $it" }) }
            var popup by remember { mutableStateOf(draft.notice == live.notice) }
            AlertDialog(
                onDismissRequest = { publishing = false },
                title = { Text("Publish karein?") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Ye badlav mile hain. Text badal sakte ho:", fontSize = 13.sp)
                        OutlinedTextField(text, { text = it.take(1500) }, Modifier.fillMaxWidth(), maxLines = 8)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Users ko ye popup dikhao", Modifier.weight(1f), fontSize = 13.sp)
                            Switch(popup, { popup = it })
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        publishing = false
                        publish(text, popup, false) { conflict = text to popup }
                    }) { Text("Publish") }
                },
                dismissButton = { TextButton(onClick = { publishing = false }) { Text("Cancel") } },
            )
        }
        conflict?.let { (text, popup) ->
            AlertDialog(
                onDismissRequest = { conflict = null },
                text = { Text("GitHub par settings pehle se badli hui hain. Apne badlav se unhe replace karein?") },
                confirmButton = { Button(onClick = { conflict = null; publish(text, popup, true) {} }) { Text("Replace") } },
                dismissButton = {
                    TextButton(onClick = { conflict = null; discard(); loadLive(); status = "GitHub wali settings le li gayi" }) {
                        Text("GitHub wali rakho")
                    }
                },
            )
        }
    }

    @Composable
    private fun Dashboard() {
        Tile("Screen Recorder customize", "App jaisa preview; kisi bhi cheez par tap karke badlo") { page = Page.CUSTOMIZE }
        Tile("Theme Studio", "Bina coding naye theme: colours, animation, light (${draft.themes.size} theme)") { page = Page.THEMES }
        Tile("Links", "Instagram, YouTube jaise links app mein jodo (${draft.links.size})") { page = Page.LINKS }
        Tile("Message", "Users ko message aur \"Naya kya hai\" text") { page = Page.MESSAGE }
        Tile("App ka naam aur logo", "Naya naam ya logo; naye version ke saath lagta hai") { page = Page.BRAND }
        Tile("AI Helper", "Hindi mein batao; AI code badlega, tests ke baad aap release karoge") { page = Page.AI }
        Tile("App update / versions", "Naya version banao, rollout, wapas lo") {
            page = Page.RELEASES
            loadReleases()
        }
        Tile("GitHub token", if (TokenStore.load(this) == null) "Publish karne ke liye zaroori" else "Saved, is phone mein encrypted") {
            page = Page.ACCOUNT
        }
        val history = TokenStore.log(this)
        if (history.isNotEmpty()) SoftPanel {
            Text("Is phone se kiye gaye kaam", fontWeight = FontWeight.Bold)
            history.take(8).forEach { Text(it, fontSize = 11.sp) }
        }
    }

    @Composable
    private fun Tile(title: String, subtitle: String, open: () -> Unit) {
        SoftPanel(Modifier.clickable(onClick = open)) {
            Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
            Text(subtitle, fontSize = 12.sp, color = LocalLook.current.muted)
        }
    }

    @Composable
    private fun AccountPage() {
        var saved by remember { mutableStateOf(TokenStore.load(this) != null) }
        if (saved) {
            Text("Token saved hai.")
            Button(onClick = { TokenStore.forget(this); saved = false; releases = emptyList() }) { Text("Sign out") }
            return
        }
        var typed by remember { mutableStateOf("") }
        Text(
            "Sirf is project ke liye bana fine-grained GitHub token daalo, jisme Contents aur Actions " +
                "\"Read and write\" ho. Token is phone mein encrypted rehta hai. Screenshot ya recording mein " +
                "token kabhi mat dikhana.",
            fontSize = 13.sp,
        )
        OutlinedTextField(
            typed, { typed = it.trim() }, Modifier.fillMaxWidth(), label = { Text("GitHub token") },
            visualTransformation = PasswordVisualTransformation(), singleLine = true,
        )
        Button(onClick = { TokenStore.save(this, typed); saved = true; status = "Token save ho gaya" }, enabled = typed.length > 20) {
            Text("Save token")
        }
    }
}

/** The admin's own look: the app's soft black and white. */
val LocalLook = androidx.compose.runtime.staticCompositionLocalOf { SoftWhite }
val LocalClock = androidx.compose.runtime.staticCompositionLocalOf<State<Float>> { mutableFloatStateOf(0f) }

@Composable
private fun AdminTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val p: Preset = SoftWhite.lookFor(if (dark) ThemeMode.DARK else ThemeMode.LIGHT, dark)
    val clock = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) withFrameNanos { now ->
            if (last == 0L) last = now
            if (now - last >= 32_000_000L) {
                clock.floatValue += (now - last) / 1e9f
                last = now
            }
        }
    }
    val base = if (dark) darkColorScheme() else lightColorScheme()
    MaterialTheme(
        colorScheme = base.copy(
            primary = p.primary, onPrimary = p.onPrimary, background = p.backgroundTop, surface = p.surface,
            surfaceContainerHigh = p.surface, onSurface = p.text, onSurfaceVariant = p.muted,
        ),
    ) {
        CompositionLocalProvider(LocalLook provides p, LocalClock provides clock, LocalContentColor provides p.text, content = content)
    }
}

/** A raised card with the app's travelling light. */
@Composable
fun SoftPanel(modifier: Modifier = Modifier, look: Preset = LocalLook.current, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxWidth()) {
        Column(
            modifier.fillMaxWidth().raised(look, look.shape).edgeLight(look, LocalClock.current).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            content = content,
        )
    }
}
