package com.proscreenrecorder.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.proscreenrecorder.BuildConfig
import com.proscreenrecorder.update.Remote

/** Opens a link the owner added. Only secure web addresses reach here. */
fun openLink(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}

/** The version as people read it: "0.4.0 build 12". */
fun versionLabel(version: String = BuildConfig.VERSION_NAME) =
    version.replace("-test.", " build ").removeSuffix("-experimental")

/** What has been shown already: the "what's new" of a version, and the owner's messages. */
object News {
    var updated by mutableStateOf(false)
        private set
    private var noticeSeen by mutableStateOf(0L)

    private fun prefs(context: Context) = context.getSharedPreferences("news", Context.MODE_PRIVATE)

    /** [usedBefore] tells an update apart from a first install, which has nothing to announce. */
    fun load(context: Context, usedBefore: Boolean) {
        noticeSeen = prefs(context).getLong("notice", 0)
        val last = prefs(context).getString("version", null)
        updated = last != BuildConfig.VERSION_NAME && (last != null || usedBefore)
        if (!updated && last == null) seenVersion(context)
    }

    fun seenVersion(context: Context) {
        updated = false
        prefs(context).edit().putString("version", BuildConfig.VERSION_NAME).apply()
    }

    fun seenNotice(context: Context, id: Long) {
        noticeSeen = id
        prefs(context).edit().putLong("notice", id).apply()
    }

    fun pendingNotice() = Remote.config.notice?.takeIf { it.id > noticeSeen }
}

@Composable
private fun Message(title: String, text: String, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = { Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) { Text(text) } },
        confirmButton = { Button(onClick = onClose) { Text("OK") } },
    )
}

@Composable
fun NewsPopups() {
    val context = LocalContext.current
    if (News.updated) {
        val config = Remote.config
        val own = config.whatsNew.takeIf { it.isNotBlank() && config.whatsNewVersion == BuildConfig.VERSION_NAME }
        val text = own ?: runCatching { context.assets.open(if (Words.language.hinglish) "whatsnew-hi.txt" else "whatsnew.txt").bufferedReader().use { it.readText() } }
            .getOrDefault("The app has been updated.")
        Message("What's new in this version", text.trim()) { News.seenVersion(context) }
        return
    }
    News.pendingNotice()?.let { notice ->
        Message(notice.title.ifBlank { "New message" }, notice.text) { News.seenNotice(context, notice.id) }
    }
}
