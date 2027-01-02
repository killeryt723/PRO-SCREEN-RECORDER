package com.proscreenrecorder.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The name shown on Home. It stays on this phone; there is no account. */
object Profile {
    var name by mutableStateOf("")
        private set

    /** True once the name was given or skipped. */
    var asked by mutableStateOf(false)
        private set

    private fun prefs(context: Context) = context.getSharedPreferences("profile", Context.MODE_PRIVATE)

    fun load(context: Context) {
        name = prefs(context).getString("name", "").orEmpty()
        asked = prefs(context).contains("name")
    }

    fun save(context: Context, value: String) {
        name = value.trim()
        asked = true
        prefs(context).edit().putString("name", name).apply()
    }
}

@Composable
fun NameField(value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value, { onChange(it.take(24)) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Your name") },
    )
}

@Composable
fun Welcome(onDone: () -> Unit) {
    val context = LocalContext.current
    var typed by rememberSaveable { mutableStateOf("") }
    var languages by rememberSaveable { mutableStateOf(false) }
    ThemedBackground {
        Box(
            Modifier.fillMaxSize().background(LocalPreset.current.backgroundTop)
                .pointerInput(Unit) { detectTapGestures { } }
                .safeDrawingPadding().imePadding(),
        ) {
            ThemeToggle(Modifier.align(Alignment.TopEnd).padding(16.dp))
            TextButton(onClick = { languages = true }, Modifier.align(Alignment.TopStart).padding(16.dp)) {
                androidx.compose.material3.Text("🌐 " + Words.language.label)
            }
            androidx.compose.foundation.layout.Column(
                Modifier.align(Alignment.Center).verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GlowCard {
                    Text("Welcome", fontWeight = FontWeight.ExtraBold, fontSize = 28.sp)
                    Text("What should we call you? No account or password is needed.")
                    Spacer(Modifier.height(12.dp))
                    NameField(typed) { typed = it }
                    Spacer(Modifier.height(16.dp))
                    GradientButton("Continue", LocalPreset.current.primary, { Profile.save(context, typed); onDone() }, typed.isNotBlank())
                    TextButton(onClick = { Profile.save(context, ""); onDone() }, Modifier.align(Alignment.CenterHorizontally)) {
                        Text("Skip")
                    }
                }
            }
        }
    }
    if (languages) {
        AlertDialog(
            onDismissRequest = { languages = false },
            title = { Text("Language") },
            text = { LanguageList { languages = false } },
            confirmButton = { TextButton(onClick = { languages = false }) { Text("OK") } },
        )
    }
}
