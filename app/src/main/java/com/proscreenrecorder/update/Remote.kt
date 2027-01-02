package com.proscreenrecorder.update

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.proscreenrecorder.shared.AppConfig
import com.proscreenrecorder.shared.CONFIG_MAX_BYTES
import com.proscreenrecorder.shared.CONFIG_PATH
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

/**
 * The owner's settings from the admin app: themes, texts and links. A plain file in the public
 * repository; nothing about the phone or the user is sent to read it. The last copy is kept, so
 * the app looks the same without internet.
 */
object Remote {
    private const val URL_TEXT = "https://raw.githubusercontent.com/killeryt723/PRO-SCREEN-RECORDER/main/$CONFIG_PATH"

    var config by mutableStateOf(AppConfig())
        private set

    /** The admin app shows the settings being edited. */
    fun show(value: AppConfig) {
        config = value
    }

    private var fetched = 0L
    private var offline = false

    private fun prefs(context: Context) = context.getSharedPreferences("remote", Context.MODE_PRIVATE)

    /** [offline] is for debug builds in CI, which place their own copy on the phone. */
    fun load(context: Context, offline: Boolean) {
        this.offline = offline
        config = prefs(context).getString("json", null)?.let(AppConfig::parse) ?: AppConfig()
    }

    fun refresh(context: Context) {
        val now = System.currentTimeMillis()
        if (offline || now - fetched < 60_000L) return
        fetched = now
        val app = context.applicationContext
        thread(name = "settings-fetch") {
            runCatching {
                val connection = URL(URL_TEXT).openConnection() as HttpURLConnection
                connection.connectTimeout = 10_000
                connection.readTimeout = 15_000
                check(connection.responseCode == 200)
                val bytes = connection.inputStream.use { input ->
                    val out = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    while (out.size() <= CONFIG_MAX_BYTES) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                    }
                    out.toByteArray()
                }
                val text = bytes.decodeToString()
                val parsed = checkNotNull(AppConfig.parse(text))
                prefs(app).edit().putString("json", text).apply()
                config = parsed
            }
        }
    }
}
