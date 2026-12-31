package com.proscreenrecorder

import android.content.Intent
import android.Manifest
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.draw.clipToBounds
import com.proscreenrecorder.record.RecorderState
import com.proscreenrecorder.ui.Splash
import com.proscreenrecorder.ui.bounce
import com.proscreenrecorder.ui.motionAllowed
import android.net.Uri
import kotlin.math.PI
import kotlinx.coroutines.delay
import kotlin.math.sin
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import com.proscreenrecorder.record.BigFileCheck
import com.proscreenrecorder.record.FloatingState
import kotlin.concurrent.thread
import com.proscreenrecorder.record.RecordConfig
import com.proscreenrecorder.record.RecorderService
import com.proscreenrecorder.ui.AppTheme
import com.proscreenrecorder.ui.BottomBar
import com.proscreenrecorder.ui.RecordScreen
import com.proscreenrecorder.ui.ToolsScreen
import com.proscreenrecorder.ui.HomeScreen
import com.proscreenrecorder.ui.LibraryScreen
import com.proscreenrecorder.ui.PlayerScreen
import com.proscreenrecorder.ui.Presets
import com.proscreenrecorder.ui.SettingsScreen
import com.proscreenrecorder.ui.ThemedBackground
import com.proscreenrecorder.ui.ThemeMode
import com.proscreenrecorder.ui.LocalThemeSwitch
import com.proscreenrecorder.ui.Profile
import com.proscreenrecorder.ui.Reveal
import com.proscreenrecorder.ui.UpdatePopup
import com.proscreenrecorder.ui.Welcome
import com.proscreenrecorder.ui.News
import com.proscreenrecorder.ui.NewsPopups
import com.proscreenrecorder.ui.allThemes
import com.proscreenrecorder.update.Remote
import com.proscreenrecorder.ui.lookFor
import com.proscreenrecorder.update.Updater

class MainActivity : ComponentActivity() {
    private var testTone: AudioTrack? = null // held so it is not garbage collected

    /** A tab the floating button asked for. */
    private var requestedTab by mutableStateOf<Int?>(null)

    /** Counts returns to the app, to read again what may have changed outside it. */
    private var resumes by mutableStateOf(0)

    override fun onResume() {
        super.onResume()
        FloatingState.screenOpenedAt = SystemClock.elapsedRealtime()
        resumes++
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.hasExtra(EXTRA_OPEN)) requestedTab = intent.getIntExtra(EXTRA_OPEN, 0)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null && intent.hasExtra(EXTRA_OPEN)) requestedTab = intent.getIntExtra(EXTRA_OPEN, 0)
        if (BuildConfig.DEBUG && intent.getBooleanExtra("tone", false)) playTestTone()
        // The flag can only be set through adb, so no other app can start this.
        val frames = getSharedPreferences("debug", MODE_PRIVATE).getInt("bigFile", 0)
        if (BuildConfig.DEBUG && frames > 0 && savedInstanceState == null) {
            thread { BigFileCheck.run(applicationContext, frames) }
        }
        Profile.load(this)
        News.load(this, Profile.asked)
        Remote.load(this, BuildConfig.DEBUG && intent.getBooleanExtra("offline", false))
        Updater.load(this)
        if (BuildConfig.DEBUG) intent.getStringExtra("fakeUpdate")?.let { Updater.pretend(it) }
        setContent { App() }
    }

    /** Debug builds only: a known sound for the CI emulator to check audio capture against. */
    private fun playTestTone() {
        val samples = ShortArray(96_000) { (sin(2 * PI * 440 * it / 48_000) * if (it % 96_000 < 9_600) 16_000 else 2_000).toInt().toShort() }
        val track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
            .setAudioFormat(
                AudioFormat.Builder().setSampleRate(48_000).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build(),
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(samples.size * 2)
            .build()
        track.write(samples, 0, samples.size)
        track.setLoopPoints(0, samples.size, -1)
        track.play()
        testTone = track
    }

    @Composable
    private fun App() {
        val context = LocalContext.current
        val prefs = remember { context.getSharedPreferences("theme", MODE_PRIVATE) }
        var picked by remember { mutableStateOf(prefs.getString("theme2", null)) }
        val themes = allThemes(Remote.config.themes)
        // The user's own choice, else the owner's default, else the built-in one.
        val preset = themes.firstOrNull { it.id == picked }
            ?: themes.firstOrNull { it.id == Remote.config.defaultTheme } ?: Presets[0]
        var config by remember { mutableStateOf(RecordConfig.load(context)) }
        var mode by remember {
            // Earlier builds stored other choices; all of them now mean following the phone.
            mutableStateOf(ThemeMode.entries.firstOrNull { it.name == prefs.getString("mode", null) } ?: ThemeMode.SYSTEM)
        }
        LaunchedEffect(resumes, FloatingState.configVersion) { config = RecordConfig.load(context) }
        val systemDark = isSystemInDarkTheme()
        val shown = preset.lookFor(mode, systemDark)
        LaunchedEffect(resumes) {
            Remote.refresh(context)
            Updater.checkOnOpen(context)
        }
        // Debug builds accept a start tab so CI can screenshot each screen.
        val first = if (BuildConfig.DEBUG) intent.getIntExtra("tab", 0) else 0
        var tab by rememberSaveable { mutableStateOf(first) }
        var playing by remember { mutableStateOf<Uri?>(null) }
        LaunchedEffect(requestedTab) {
            requestedTab?.let {
                tab = it
                playing = null
                requestedTab = null
            }
        }
        // Opening animation on a fresh start only; CI's direct-to-tab starts skip it.
        val motion = motionAllowed()
        var splash by rememberSaveable {
            // A first start asks the name before anything else, and a waiting update comes before the film.
            mutableStateOf(
                motion && Profile.asked && Updater.available == null && !RecorderState.recording &&
                    !(BuildConfig.DEBUG && intent.hasExtra("tab")) && !intent.hasExtra(EXTRA_OPEN),
            )
        }

        fun update(value: RecordConfig) {
            config = value
            value.save(context)
        }

        val capture = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val data = result.data
            if (result.resultCode == RESULT_OK && data != null) {
                startForegroundService(
                    RecorderService.intent(context, RecorderService.START)
                        .putExtra(RecorderService.EXTRA_CODE, result.resultCode)
                        .putExtra(RecorderService.EXTRA_DATA, data),
                )
            }
        }
        fun requestCapture() {
            val manager = getSystemService(MediaProjectionManager::class.java)
            val request = if (Build.VERSION.SDK_INT >= 34) {
                // Android shows the "single app" choice only for the user-choice configuration.
                manager.createScreenCaptureIntent(
                    if (config.singleApp) MediaProjectionConfig.createConfigForUserChoice()
                    else MediaProjectionConfig.createConfigForDefaultDisplay(),
                )
            } else {
                manager.createScreenCaptureIntent()
            }
            capture.launch(request)
        }

        // Whatever the user answers, continue; the service records without audio if denied.
        val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            requestCapture()
        }
        fun start() {
            val wanted = buildList {
                if (config.audio.usesMic || config.audio.usesSystem) add(Manifest.permission.RECORD_AUDIO)
                if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
            }
            if (wanted.isEmpty()) requestCapture() else permissions.launch(wanted.toTypedArray())
        }

        SideEffect {
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = !shown.dark && !splash
                isAppearanceLightNavigationBars = !shown.dark && !splash
            }
        }

        var flash by remember { mutableStateOf(false) }
        LaunchedEffect(testTone) {
            val tone = testTone ?: return@LaunchedEffect
            while (true) {
                flash = tone.playbackHeadPosition % 96_000 < 9_600
                delay(10)
            }
        }

        val reveal = remember { Reveal() }
        val scope = rememberCoroutineScope()
        fun pick(value: ThemeMode) {
            mode = value
            prefs.edit().putString("mode", value.name).apply()
        }
        val switch: (Offset) -> Unit = { at ->
            reveal.run(window, scope, at, motion) { pick(if (shown.dark) ThemeMode.LIGHT else ThemeMode.DARK) }
        }
        // The first screen CI and the floating button ask for directly is never covered by the name question.
        val direct = (BuildConfig.DEBUG && intent.hasExtra("tab")) || intent.hasExtra(EXTRA_OPEN)
        val welcome = !direct && !Profile.asked && !RecorderState.recording

        AppTheme(shown) {
            CompositionLocalProvider(LocalOverscrollFactory provides null, LocalThemeSwitch provides switch) { ThemedBackground {
                Scaffold(
                    containerColor = Color.Transparent,
                    contentColor = shown.text,
                    bottomBar = { BottomBar(tab) { tab = it; playing = null } },
                ) { padding ->
                    Box(Modifier.padding(padding).clipToBounds().bounce()) {
                        AnimatedContent<Any>(
                            targetState = playing ?: tab,
                            transitionSpec = {
                                (fadeIn(tween(220)) + slideInVertically(tween(220)) { it / 24 }) togetherWith
                                    fadeOut(tween(90))
                            },
                            label = "screen",
                        ) { target ->
                            when (target) {
                                is Uri -> {
                                    BackHandler { playing = null }
                                    PlayerScreen(target) { playing = null }
                                }
                                0 -> HomeScreen(config, { tab = 2 }, { tab = 2 }, { tab = 1 })
                                1 -> LibraryScreen(resumes) { playing = it }
                                2 -> RecordScreen(config, ::update, ::start) { action ->
                                    startService(RecorderService.intent(context, action))
                                }
                                3 -> ToolsScreen()
                                else -> SettingsScreen(
                                    config, preset,
                                    onConfig = ::update,
                                    onPreset = { picked = it?.id; prefs.edit().putString("theme2", it?.id).apply() },
                                    mode = mode,
                                    dark = shown.dark,
                                    onMode = ::pick,
                                    onDevice = { tab = 3 },
                                )
                            }
                        }
                    }
                }
            }
                if (welcome) {
                    Welcome { splash = motion }
                } else if (!splash) {
                    val update = Updater.available
                    if (update != null && Updater.dismissed != update.version) UpdatePopup() else if (!direct) NewsPopups()
                }
            }
        }
        if (splash) Splash { splash = false }
        reveal.Overlay()
        if (flash) Box(Modifier.fillMaxSize().background(Color.Magenta))
    }

    companion object {
        const val EXTRA_OPEN = "open"
    }
}
