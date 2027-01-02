package com.proscreenrecorder.ui

import android.content.Context
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.RadioButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.proscreenrecorder.update.Remote
import java.util.concurrent.ConcurrentHashMap

/** The chosen language, and every text the app shows. The English text is the key. */
object Words {
    var language by mutableStateOf(Language.ENGLISH)
        private set

    /** What was shown, back to its key: the admin app edits a text by tapping it. */
    private val keys = ConcurrentHashMap<String, String>()

    private fun prefs(context: Context) = context.getSharedPreferences("language", Context.MODE_PRIVATE)

    fun load(context: Context) {
        val code = prefs(context).getString("code", null)
        language = Language.entries.firstOrNull { it.code == code } ?: Language.ENGLISH
    }

    fun choose(context: Context, value: Language) {
        language = value
        prefs(context).edit().putString("code", value.code).apply()
    }

    fun keyOf(shown: String) = keys[shown] ?: shown

    /** The owner's own wording first, then the chosen language, then English. */
    fun translate(english: String, args: Array<out Any?>): String {
        val template = Remote.config.texts[english] ?: Translations.of(language)[english] ?: english
        val result = fill(template, args)
        if (result != english) keys[result] = english
        return result
    }
}

fun tr(english: String, vararg args: Any?): String = Words.translate(english, args)

/** Set by the admin app while texts are being edited. */
val LocalTextEdit = staticCompositionLocalOf<((String) -> Unit)?> { null }

/** Material's Text, translated, and editable inside the admin app. */
@Composable
fun Text(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textAlign: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    val shown = tr(text)
    val edit = LocalTextEdit.current
    val marked = if (edit == null) {
        modifier
    } else {
        modifier.border(1.dp, Color(0x99FF9800)).clickable { edit(Words.keyOf(shown)) }
    }
    androidx.compose.material3.Text(
        shown, marked, color = color, fontSize = fontSize, fontWeight = fontWeight,
        letterSpacing = letterSpacing, textAlign = textAlign, maxLines = maxLines, overflow = overflow,
    )
}

/** One row per language. */
@Composable
fun LanguageList(modifier: Modifier = Modifier, onPicked: () -> Unit = {}) {
    val context = LocalContext.current
    Column(modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
        Language.entries.forEach { option ->
            Row(
                Modifier.fillMaxWidth()
                    .clickable { Words.choose(context, option); onPicked() }
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(Words.language == option, onClick = null)
                androidx.compose.material3.Text(option.label, Modifier.padding(start = 10.dp))
            }
        }
    }
}
