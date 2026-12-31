package com.proscreenrecorder.update

import com.proscreenrecorder.ui.tr
import com.proscreenrecorder.ui.Words
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import com.proscreenrecorder.BuildConfig
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.concurrent.thread
import kotlin.random.Random

data class Update(val version: String, val notes: String, val url: String, val size: Long, val sha256: String)

/**
 * Looks for new builds in the project's public GitHub releases. Nothing about the phone or the
 * user is sent. A download is installed only if its checksum, package name and signing
 * certificate all match, and Android then asks the user to confirm.
 */
object Updater {
    private const val FEED = "https://api.github.com/repos/killeryt723/PRO-SCREEN-RECORDER/releases?per_page=30"

    var available by mutableStateOf<Update?>(null)
        private set
    var status by mutableStateOf("")
        private set
    var busy by mutableStateOf(false)
        private set

    private fun prefs(context: Context) = context.getSharedPreferences("updates", Context.MODE_PRIVATE)

    fun automatic(context: Context) = prefs(context).getBoolean("auto", true)
    fun setAutomatic(context: Context, on: Boolean) = prefs(context).edit().putBoolean("auto", on).apply()

    /** Shows an update found earlier straight away, before the network has answered. */
    fun load(context: Context) {
        val saved = runCatching {
            val o = JSONObject(prefs(context).getString("found", null)!!)
            Update(o.getString("version"), o.getString("notes"), o.getString("url"), o.getLong("size"), o.getString("sha256"))
        }.getOrNull()
        if (saved != null && ReleaseRules.isNewer(saved.version, BuildConfig.VERSION_NAME)) available = saved
    }

    private fun remember(context: Context, update: Update?) {
        val text = update?.let {
            JSONObject().put("version", it.version).put("notes", it.notes).put("url", it.url)
                .put("size", it.size).put("sha256", it.sha256).toString()
        }
        prefs(context).edit().putString("found", text).apply()
    }

    private var openedCheck = 0L

    /** The version whose popup was closed; it is asked about again the next time the app starts. */
    var dismissed by mutableStateOf("")
        private set

    fun dismiss() {
        dismissed = available?.version.orEmpty()
    }

    /** Looks whenever the app is opened, but not again within ten minutes. */
    fun checkOnOpen(context: Context) {
        val now = System.currentTimeMillis()
        if (!automatic(context) || now - openedCheck < 600_000L) return
        openedCheck = now
        check(context)
    }

    /** Debug builds only: lets CI look at the popup. */
    fun pretend(version: String) {
        openedCheck = System.currentTimeMillis()
        available = Update(version, "Test notes", "https://invalid.example/x.apk", 1, "0")
    }

    /** True once, shortly after an update started from inside the app has been installed. */
    fun takeReopen(context: Context): Boolean {
        val started = prefs(context).getLong("reopen", 0)
        prefs(context).edit().remove("reopen").apply()
        return System.currentTimeMillis() - started in 0..1_800_000L
    }

    fun check(context: Context) {
        if (busy) return
        busy = true
        status = tr("Checking…")
        val app = context.applicationContext
        thread(name = "update-check") {
            runCatching { newest(app) }.fold(
                {
                    remember(app, it)
                    available = it
                    status = ""
                },
                { status = tr("Could not check. Look at the internet connection and try again.") },
            )
            busy = false
        }
    }

    /** A random number from 0 to 99 kept on this phone, used only for staged rollout. */
    private fun bucket(context: Context): Int {
        val p = prefs(context)
        val saved = p.getInt("bucket", -1)
        if (saved >= 0) return saved
        return Random.nextInt(100).also { p.edit().putInt("bucket", it).apply() }
    }

    private fun newest(context: Context): Update? {
        val list = JSONArray(open(FEED).inputStream.bufferedReader().use { it.readText() })
        var best: Update? = null
        for (i in 0 until list.length()) {
            val release = list.getJSONObject(i)
            val version = release.getString("tag_name").removePrefix("v")
            val notes = release.optString("body")
            if (release.getBoolean("draft")) continue
            if (release.getBoolean("prerelease") && !Remote.config.includeTest) continue
            if (bucket(context) >= ReleaseRules.rollout(notes)) continue
            if (!ReleaseRules.isNewer(version, best?.version ?: BuildConfig.VERSION_NAME)) continue
            val assets = release.getJSONArray("assets")
            for (j in 0 until assets.length()) {
                val asset = assets.getJSONObject(j)
                val name = asset.getString("name")
                val digest = asset.optString("digest")
                if (name.startsWith("ProScreenRecorder-") && name.endsWith(".apk") && digest.startsWith("sha256:")) {
                    best = Update(
                        version, ReleaseRules.whatsNew(notes, Words.language.hinglish),
                        asset.getString("browser_download_url"), asset.getLong("size"), digest.removePrefix("sha256:"),
                    )
                }
            }
        }
        return best
    }

    private fun open(url: String): HttpURLConnection {
        require(url.startsWith("https://")) { "not a secure address" }
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        connection.setRequestProperty("User-Agent", "ProScreenRecorder/${BuildConfig.VERSION_NAME}")
        check(connection.responseCode == 200) { "server answered ${connection.responseCode}" }
        return connection
    }

    /** Downloads, verifies and hands the APK to Android's installer. */
    fun install(context: Context) {
        val update = available ?: return
        if (busy) return
        if (!context.packageManager.canRequestPackageInstalls()) {
            status = tr("Allow this app to install updates, then tap \"Update now\" again.")
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            return
        }
        busy = true
        val app = context.applicationContext
        thread(name = "update-download") {
            runCatching {
                val folder = File(app.cacheDir, "updates").apply { deleteRecursively(); mkdirs() }
                val file = File(folder, "update.apk")
                val hash = MessageDigest.getInstance("SHA-256")
                var done = 0L
                open(update.url).inputStream.use { input ->
                    file.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            output.write(buffer, 0, n)
                            hash.update(buffer, 0, n)
                            done += n
                            status = tr("Downloading %s", "${done * 100 / maxOf(1, update.size)}%")
                        }
                    }
                }
                val got = hash.digest().joinToString("") { "%02x".format(it) }
                check(got.equals(update.sha256, true)) { "the download is damaged (checksum differs)" }
                verify(app, file)
                status = tr("Downloaded. Now tap Install on Android's screen.")
                prefs(app).edit().putLong("reopen", System.currentTimeMillis()).commit()
                val uri = FileProvider.getUriForFile(app, "${app.packageName}.files", file)
                app.startActivity(
                    Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION),
                )
            }.onFailure { status = tr("Update stopped: %s", it.message) }
            busy = false
        }
    }

    /** Refuses anything that is not a newer build of this app signed with the same key. */
    private fun verify(context: Context, file: File) {
        val flags = PackageManager.GET_SIGNING_CERTIFICATES
        val pm = context.packageManager
        val new = checkNotNull(pm.getPackageArchiveInfo(file.path, flags)) { "not a valid app file" }
        val old = pm.getPackageInfo(context.packageName, flags)
        check(new.packageName == context.packageName) { "it is a different app" }
        check(new.longVersionCode > old.longVersionCode) { "it is not newer than this version" }
        fun signers(info: PackageInfo) = info.signingInfo?.apkContentsSigners?.map { it.toCharsString() }?.toSet()
        val mine = signers(old)
        check(!mine.isNullOrEmpty() && signers(new) == mine) { "it is signed with a different key" }
    }
}
