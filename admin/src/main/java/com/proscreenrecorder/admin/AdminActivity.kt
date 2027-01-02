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
import com.proscreenrecorder.update.Remote
import com.proscreenrecorder.ui.Profile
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
    STUDIO("Studio"), THEMES("Theme Studio"), LINKS("Links"), TEXTS("All texts"),
    MESSAGE("Message"), RELEASES("App update / versions"), ACCOUNT("GitHub token"),
    BRAND("App ka naam aur logo"), CODE("AI / Coding"),
}

class AdminActivity : ComponentActivity() {
    private var unlocked by mutableStateOf(false)
    var page by mutableStateOf(Page.STUDIO)

    /** Something went wrong: shown in a dialog so that it cannot be missed. */
    var problem by mutableStateOf("")

    /** What users have now, as far as this phone knows. */
    var live by mutableStateOf(AppConfig())
        private set

    /** What is being edited here; nothing reaches users until Publish. */
    var draft by mutableStateOf(AppConfig())
        private set
    var releases by mutableStateOf(listOf<Release>())
    var builds by mutableStateOf(listOf<String>())
    var status by mutableStateOf("")
    var busy by mutableStateOf(false)

    /** A code change that is being tested, and how the test ended. */
    var testBranchName by mutableStateOf("")
    var testState by mutableStateOf("")

    private val unlock = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == Activity.RESULT_OK) unlocked = true else finish()
    }

    private fun prefs() = getSharedPreferences("draft", Context.MODE_PRIVATE)

    /** Earlier and undone versions of the draft, for Undo and Redo. */
    private val past = mutableStateListOf<AppConfig>()
    private val future = mutableStateListOf<AppConfig>()

    private fun keep(value: AppConfig) {
        draft = value
        Remote.show(value)
        prefs().edit().putString("draft", value.toJson()).apply()
    }

    fun edit(change: AppConfig) {
        if (change == draft) return
        past.add(draft)
        if (past.size > 50) past.removeAt(0)
        future.clear()
        keep(change)
    }

    fun undo() {
        val before = past.removeLastOrNull() ?: return
        future.add(draft)
        keep(before)
    }

    fun redo() {
        val after = future.removeLastOrNull() ?: return
        past.add(draft)
        keep(after)
    }

    fun save() {
        prefs().edit().putString("draft", draft.toJson()).apply()
        status = if (draft == live) "Save hai. Users ke paas bhi yahi settings hain."
        else "Is phone mein save ho gaya. Users tak bhejne ke liye ✎ menu mein \"Publish\" dabao."
    }

    fun loadAgain() = loadLive()

    val canUndo get() = past.isNotEmpty()
    val canRedo get() = future.isNotEmpty()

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
        Remote.show(draft)
        Profile.load(this)
        testBranchName = getSharedPreferences("ai", Context.MODE_PRIVATE).getString("branch", "")!!
        loadLive()
        val keyguard = getSystemService(KeyguardManager::class.java)
        @Suppress("DEPRECATION")
        val ask = keyguard.createConfirmDeviceCredentialIntent("PSR Admin", "Unlock to manage the app")
        if (ask == null) unlocked = true else unlock.launch(ask)
        setContent {
            AdminTheme {
                if (unlocked) Root() else Text("Locked", Modifier.safeDrawingPadding().padding(24.dp))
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
                result.fold({ status = ""; after(it) }, {
                    status = ""
                    problem = it.message ?: "Nahi ho paya"
                })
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

    fun publish(text: String, popup: Boolean, force: Boolean, conflict: () -> Unit) {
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
