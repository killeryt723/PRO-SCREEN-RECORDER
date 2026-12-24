package com.proscreenrecorder

import android.Manifest
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import com.proscreenrecorder.record.RecordConfig
import com.proscreenrecorder.record.RecorderService
import com.proscreenrecorder.ui.AppTheme
import com.proscreenrecorder.ui.HomeScreen
import com.proscreenrecorder.ui.LibraryScreen
import com.proscreenrecorder.ui.PlayerScreen
import com.proscreenrecorder.ui.Presets
import com.proscreenrecorder.ui.SettingsScreen
import com.proscreenrecorder.ui.ThemedBackground
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { App() }
    }

    @Composable
    private fun App() {
        val context = LocalContext.current
        val prefs = remember { context.getSharedPreferences("theme", MODE_PRIVATE) }
        var preset by remember {
            mutableStateOf(Presets.firstOrNull { it.id == prefs.getString("id", null) } ?: Presets[0])
        }
        var config by remember { mutableStateOf(RecordConfig.load(context)) }
        var tab by rememberSaveable { mutableStateOf(0) }
        var playing by remember { mutableStateOf<File?>(null) }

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
        fun requestCapture() =
            capture.launch(getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent())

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
                isAppearanceLightStatusBars = !preset.dark
                isAppearanceLightNavigationBars = !preset.dark
            }
        }

        AppTheme(preset) {
            ThemedBackground {
                Scaffold(
                    containerColor = Color.Transparent,
                    contentColor = preset.text,
                    bottomBar = {
                        NavigationBar {
                            listOf("Home" to "◉", "Library" to "▤", "Settings" to "⚙").forEachIndexed { i, (name, icon) ->
                                NavigationBarItem(
                                    selected = tab == i,
                                    onClick = { tab = i; playing = null },
                                    icon = { Text(icon) },
                                    label = { Text(name) },
                                )
                            }
                        }
                    },
                ) { padding ->
                    Box(Modifier.padding(padding)) {
                        val file = playing
                        when {
                            file != null -> {
                                BackHandler { playing = null }
                                PlayerScreen(file) { playing = null }
                            }
                            tab == 0 -> HomeScreen(config, ::start) { action ->
                                startService(RecorderService.intent(context, action))
                            }
                            tab == 1 -> LibraryScreen { playing = it }
                            else -> SettingsScreen(
                                config, preset,
                                onConfig = { config = it; it.save(context) },
                                onPreset = { preset = it; prefs.edit().putString("id", it.id).apply() },
                            )
                        }
                    }
                }
            }
        }
    }
}
