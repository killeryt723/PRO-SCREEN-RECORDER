package com.proscreenrecorder.admin

import kotlinx.coroutines.delay
import androidx.compose.runtime.LaunchedEffect
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.proscreenrecorder.record.RecordConfig
import com.proscreenrecorder.shared.AppConfig
import com.proscreenrecorder.ui.AppTheme
import com.proscreenrecorder.ui.BottomBar
import com.proscreenrecorder.ui.HomeScreen
import com.proscreenrecorder.ui.LibraryScreen
import com.proscreenrecorder.ui.LocalTextEdit
import com.proscreenrecorder.ui.LocalThemeSwitch
import com.proscreenrecorder.ui.Preset
import com.proscreenrecorder.ui.Presets
import com.proscreenrecorder.ui.RecordScreen
import com.proscreenrecorder.ui.SettingsScreen
import com.proscreenrecorder.ui.ThemeMode
import com.proscreenrecorder.ui.ThemedBackground
import com.proscreenrecorder.ui.ToolsScreen
import com.proscreenrecorder.ui.Translations
import com.proscreenrecorder.ui.UpdatePopup
import com.proscreenrecorder.ui.Welcome
import com.proscreenrecorder.ui.Words
import com.proscreenrecorder.ui.allThemes
import com.proscreenrecorder.ui.lookFor
import com.proscreenrecorder.update.Updater
import kotlin.math.roundToInt

/** The public app's screens must not start anything when they are only being looked at. */
private class Harmless(base: Context) : ContextWrapper(base) {
    override fun startActivity(intent: Intent?) = Unit
    override fun startActivity(intent: Intent?, options: Bundle?) = Unit
    override fun startService(service: Intent?): ComponentName? = null
    override fun startForegroundService(service: Intent?): ComponentName? = null
}

/** The public app drawn with [look], exactly as users get it. */
@Composable
private fun AppScreens(
    look: Preset,
    tab: Int,
    onTab: (Int) -> Unit,
    mode: ThemeMode,
    onMode: (ThemeMode) -> Unit,
    onPreset: (Preset?) -> Unit,
    preset: Preset,
) {
    val base = LocalContext.current
    val context = remember(base) { Harmless(base) }
    var config by remember { mutableStateOf(RecordConfig()) }
    AppTheme(look) {
        CompositionLocalProvider(
            LocalContext provides context,
            LocalOverscrollFactory provides null,
            LocalThemeSwitch provides { _ -> onMode(if (look.dark) ThemeMode.LIGHT else ThemeMode.DARK) },
        ) {
            ThemedBackground {
                Scaffold(
                    containerColor = Color.Transparent,
                    contentColor = look.text,
                    bottomBar = { BottomBar(tab, onTab) },
                ) { padding ->
                    Box(Modifier.padding(padding).clipToBounds()) {
                        when (tab) {
                            0 -> HomeScreen(config, { onTab(2) }, { onTab(2) }, { onTab(1) })
                            1 -> LibraryScreen(0) {}
                            2 -> RecordScreen(config, { config = it }, {}) {}
                            3 -> ToolsScreen()
                            else -> SettingsScreen(
                                config, preset,
                                onConfig = { config = it },
                                onPreset = onPreset,
                                mode = mode,
                                dark = look.dark,
                                onMode = onMode,
                                onDevice = { onTab(3) },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Home of the public app in one theme, for trying a theme before saving it. */
@Composable
fun AppPreview(look: Preset) {
    var tab by remember { mutableStateOf(0) }
    Box(Modifier.fillMaxWidth().height(640.dp)) {
        AppScreens(look, tab, { tab = it }, ThemeMode.SYSTEM, {}, {}, look)
    }
}

/** The whole admin app: the public app as the canvas, the other pages over it, and the movable bar. */
@Composable
fun AdminActivity.Root() {
    var editing by rememberSaveable { mutableStateOf(true) }
    var tab by rememberSaveable { mutableStateOf(0) }
    var mode by remember { mutableStateOf(ThemeMode.SYSTEM) }
    var picked by remember { mutableStateOf<String?>(null) }
    var key by remember { mutableStateOf<String?>(null) }
    var welcome by remember { mutableStateOf(false) }
    var popups by remember { mutableStateOf(0) }
    var publishing by remember { mutableStateOf(false) }
    var conflict by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    val look = LocalLook.current
    val themes = allThemes(draft.themes)
    val preset = themes.firstOrNull { it.id == picked }
        ?: themes.firstOrNull { it.id == draft.defaultTheme } ?: Presets[0]
    val shown = preset.lookFor(mode, isSystemInDarkTheme())

    BackHandler(page != Page.STUDIO) { page = Page.STUDIO }
    BackHandler(welcome && page == Page.STUDIO) { welcome = false }
    Box(Modifier.fillMaxSize()) {
        if (page == Page.STUDIO) {
            CompositionLocalProvider(LocalTextEdit provides if (editing) { text: String -> key = text } else null) {
                AppScreens(shown, tab, { tab = it }, mode, { mode = it }, { picked = it?.id }, preset)
                if (welcome) AppTheme(shown) { Welcome { welcome = false } }
                if (popups > 0) AppTheme(shown) { UpdatePopup() }
            }
        } else {
            PageFrame()
        }
        FloatingBar(
            editing = editing,
            onEditing = { editing = it },
            onPublish = { publishing = true },
            onWelcome = { page = Page.STUDIO; welcome = !welcome },
            onUpdatePopup = {
                page = Page.STUDIO
                popups++
                // A new number each time, so that a closed popup opens again.
                Updater.pretend("9.9.$popups")
            },
        )
        // A note goes away by itself, so that it never stays over a button.
        LaunchedEffect(status, busy) {
            if (!busy && status.isNotEmpty()) {
                delay(5_000)
                status = ""
            }
        }
        if (status.isNotEmpty()) {
            Surface(
                Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(12.dp, 12.dp, 12.dp, 96.dp).clickable { status = "" },
                shape = RoundedCornerShape(12.dp), color = look.surface, shadowElevation = 6.dp,
            ) { Text(status, Modifier.padding(12.dp), fontSize = 13.sp, color = look.text) }
        }
    }

    key?.let { original -> TextDialog(original) { key = null } }
    if (problem.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { problem = "" },
            title = { Text("Nahi ho paya") },
            text = { Text(problem) },
            confirmButton = { Button(onClick = { problem = "" }) { Text("Theek hai") } },
            dismissButton = { TextButton(onClick = { problem = ""; page = Page.ACCOUNT }) { Text("Token badlo") } },
        )
    }
    if (publishing) {
        val found = remember { AppConfig.changes(live, draft) }
        var text by remember { mutableStateOf(found.joinToString("\n") { "• $it" }) }
        var popup by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { publishing = false },
            title = { Text("Publish karein?") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Ye badlav mile hain:", fontSize = 13.sp)
                    OutlinedTextField(text, { text = it.take(1500) }, Modifier.fillMaxWidth(), maxLines = 8)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Users ko upar wala text popup mein dikhao", Modifier.weight(1f), fontSize = 13.sp)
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
                TextButton(onClick = { conflict = null; discard(); loadAgain(); status = "GitHub wali settings le li gayi" }) {
                    Text("GitHub wali rakho")
                }
            },
        )
    }
}

/** Change the wording of one text of the app. */
@Composable
fun AdminActivity.TextDialog(original: String, onClose: () -> Unit) {
    val current = draft.texts[original] ?: Translations.of(Words.language)[original] ?: original
    var typed by remember(original) { mutableStateOf(current) }
    fun places(text: String) = text.split("%s").size
    val fits = places(typed) == places(original)
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Text badlo") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Asli text: $original", fontSize = 12.sp)
                OutlinedTextField(typed, { typed = it.take(600) }, Modifier.fillMaxWidth(), maxLines = 6)
                if (!fits) Text("%s ko utni hi baar rehne do; wahan number ya naam aata hai.", fontSize = 12.sp)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    edit(draft.copy(texts = draft.texts + (original to typed.trim())))
                    onClose()
                },
                enabled = fits && typed.isNotBlank(),
            ) { Text("Lagao") }
        },
        dismissButton = {
            Row {
                if (original in draft.texts) {
                    TextButton(onClick = { edit(draft.copy(texts = draft.texts - original)); onClose() }) { Text("Original") }
                }
                TextButton(onClick = onClose) { Text("Cancel") }
            }
        },
    )
}

/** Every text of the app, including the ones in popups and notifications. */
@Composable
private fun AdminActivity.TextsPage() {
    var search by remember { mutableStateOf("") }
    var key by remember { mutableStateOf<String?>(null) }
    OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth(), label = { Text("Text dhoondho") }, singleLine = true)
    val found = Translations.keys.filter { it.contains(search.trim(), true) || draft.texts[it]?.contains(search.trim(), true) == true }
        .sortedByDescending { it in draft.texts }
    found.take(50).forEach { original ->
        SoftPanel(Modifier.clickable { key = original }) {
            Text(draft.texts[original] ?: original, fontSize = 14.sp)
            if (original in draft.texts) Text("Badla hua. Asli: $original", fontSize = 11.sp)
        }
    }
    if (found.size > 50) Text("Aur ${found.size - 50} text hain; upar dhoondho.", fontSize = 12.sp)
    key?.let { original -> TextDialog(original) { key = null } }
}

@Composable
private fun AdminActivity.PageFrame() {
    val look = LocalLook.current
    Surface(Modifier.fillMaxSize(), color = look.backgroundTop, contentColor = look.text) {
        Column(Modifier.safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { page = Page.STUDIO }) { Text("‹ Back") }
                Text(page.title, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
            }
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                when (page) {
                    Page.STUDIO -> Unit
                    Page.THEMES -> ThemeStudio()
                    Page.LINKS -> LinksPage()
                    Page.TEXTS -> TextsPage()
                    Page.MESSAGE -> MessagePage()
                    Page.RELEASES -> ReleasesPage(builds)
                    Page.ACCOUNT -> AccountPage()
                    Page.BRAND -> BrandPage()
                    Page.CODE -> CodePage()
                }
            }
        }
    }
}

@Composable
private fun AdminActivity.AccountPage() {
    var saved by remember { mutableStateOf(TokenStore.load(this) != null) }
    if (saved) {
        Text("Token saved hai, is phone mein encrypted.")
        Button(onClick = { github("Token jaanch raha hoon…", { it.check() }) { if (it.isEmpty()) status = "Token sahi hai ✓" else problem = it } }) {
            Text("Token jaancho")
        }
        TextButton(onClick = { TokenStore.forget(this@AccountPage); saved = false; releases = emptyList() }) { Text("Sign out") }
        val history = TokenStore.log(this)
        if (history.isNotEmpty()) SoftPanel {
            Text("Is phone se kiye gaye kaam", fontWeight = FontWeight.Bold)
            history.take(20).forEach { Text(it, fontSize = 11.sp) }
        }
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
        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(), singleLine = true,
    )
    Button(
        onClick = {
            TokenStore.save(this@AccountPage, typed)
            saved = true
            github("Token jaanch raha hoon…", { it.check() }) { if (it.isEmpty()) status = "Token sahi hai ✓" else problem = it }
        },
        enabled = typed.length > 20,
    ) { Text("Save token") }
}

/** A round button that can be left anywhere; it opens into the editing tools. */
@Composable
private fun AdminActivity.FloatingBar(
    editing: Boolean,
    onEditing: (Boolean) -> Unit,
    onPublish: () -> Unit,
    onWelcome: () -> Unit,
    onUpdatePopup: () -> Unit,
) {
    val prefs = remember { getSharedPreferences("toolbar", Context.MODE_PRIVATE) }
    var open by rememberSaveable { mutableStateOf(false) }
    // Where it was left, as a share of the free space, so it stays on screen after a rotation.
    var x by remember { mutableFloatStateOf(prefs.getFloat("x", 1f)) }
    var y by remember { mutableFloatStateOf(prefs.getFloat("y", 0.55f)) }
    var see by remember { mutableFloatStateOf(prefs.getFloat("alpha", 1f)) }
    val look = LocalLook.current

    fun go(target: Page) {
        page = target
        open = false
        if (target == Page.RELEASES) loadReleases()
    }

    // Kept in from the sides: a drag that starts at the very edge is Android's "back" gesture.
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 28.dp)) {
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        var size by remember { mutableStateOf(IntSize.Zero) }
        val drag = Modifier.pointerInput(width, height, size) {
            detectDragGestures(onDragEnd = { prefs.edit().putFloat("x", x).putFloat("y", y).apply() }) { change, by ->
                change.consume()
                x = (x + by.x / maxOf(1, width - size.width)).coerceIn(0f, 1f)
                y = (y + by.y / maxOf(1, height - size.height)).coerceIn(0f, 1f)
            }
        }
        Surface(
            Modifier.offset { IntOffset((x * maxOf(0, width - size.width)).roundToInt(), (y * maxOf(0, height - size.height)).roundToInt()) }
                .onSizeChanged { size = it }.alpha(see),
            shape = if (open) RoundedCornerShape(18.dp) else CircleShape,
            color = look.surface, contentColor = look.text, shadowElevation = 10.dp,
        ) {
            if (!open) {
                Box(Modifier.size(56.dp).then(drag).clickable { open = true }, contentAlignment = Alignment.Center) {
                    Text("✎", fontSize = 26.sp, color = look.primary)
                }
                return@Surface
            }
            Column(Modifier.width(250.dp).padding(8.dp)) {
                Row(Modifier.fillMaxWidth().then(drag), verticalAlignment = Alignment.CenterVertically) {
                    Text("☰  Studio", Modifier.weight(1f).padding(8.dp), fontWeight = FontWeight.ExtraBold)
                    TextButton(onClick = { open = false }) { Text("✕") }
                }
                Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(editing, { onEditing(true); page = Page.STUDIO }, { Text("Edit") })
                        FilterChip(!editing, { onEditing(false); page = Page.STUDIO }, { Text("Chalao") })
                    }
                    if (editing) Text("Kisi bhi text par tap karke badlo. Page badalne ke liye neeche ke icon dabao.", fontSize = 11.sp)
                    Row {
                        TextButton(onClick = { undo() }, enabled = canUndo) { Text("↶ Undo") }
                        TextButton(onClick = { redo() }, enabled = canRedo) { Text("↷ Redo") }
                    }
                    Row {
                        TextButton(onClick = { save() }) { Text("Save") }
                        Button(onClick = { open = false; onPublish() }, enabled = !busy && draft != live) { Text("Publish") }
                    }
                    if (draft != live) TextButton(onClick = { discard() }) { Text("Sab badlav hatao") }
                    @Composable
                    fun item(label: String, action: () -> Unit) =
                        TextButton(onClick = action, modifier = Modifier.fillMaxWidth()) { Text(label, Modifier.fillMaxWidth()) }
                    item("🎨 Themes") { go(Page.THEMES) }
                    item("🔤 All texts") { go(Page.TEXTS) }
                    item("🖼 App naam aur logo") { go(Page.BRAND) }
                    item("🔗 Links") { go(Page.LINKS) }
                    item("💬 Message") { go(Page.MESSAGE) }
                    item("⌨ AI / Coding") { go(Page.CODE) }
                    item("🚀 Versions") { go(Page.RELEASES) }
                    item("🔑 GitHub token") { go(Page.ACCOUNT) }
                    item("👋 Welcome screen dekho") { open = false; onWelcome() }
                    item("⬇ Update popup dekho") { open = false; onUpdatePopup() }
                    Text("Is bar ki transparency: ${(see * 100).toInt()}%", fontSize = 12.sp)
                    Slider(
                        see, { see = it }, valueRange = 0.3f..1f,
                        onValueChangeFinished = { prefs.edit().putFloat("alpha", see).apply() },
                    )
                }
            }
        }
    }
}
