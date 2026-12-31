package com.proscreenrecorder.admin

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.proscreenrecorder.shared.AppConfig
import com.proscreenrecorder.shared.CONFIG_MAX_BYTES
import com.proscreenrecorder.shared.CONFIG_PATH
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

const val REPO = "killeryt723/PRO-SCREEN-RECORDER"

/** The owner's GitHub token, typed in by the owner and kept encrypted with a key in Android Keystore. */
object TokenStore {
    private const val ALIAS = "psr-admin-token"

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as SecretKey?)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build(),
            )
            generateKey()
        }
    }

    private fun prefs(context: Context) = context.getSharedPreferences("admin", Context.MODE_PRIVATE)

    /** [slot] "" is the GitHub token; other secrets the owner types in get their own slot. */
    fun save(context: Context, token: String, slot: String = "") {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        val data = cipher.doFinal(token.toByteArray())
        prefs(context).edit()
            .putString("iv$slot", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString("token$slot", Base64.encodeToString(data, Base64.NO_WRAP))
            .apply()
    }

    fun load(context: Context, slot: String = ""): String? = runCatching {
        val p = prefs(context)
        val iv = Base64.decode(p.getString("iv$slot", null)!!, Base64.NO_WRAP)
        val data = Base64.decode(p.getString("token$slot", null)!!, Base64.NO_WRAP)
        Cipher.getInstance("AES/GCM/NoPadding")
            .apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv)) }
            .doFinal(data).decodeToString()
    }.getOrNull()

    fun forget(context: Context, slot: String = "") = prefs(context).edit().remove("iv$slot").remove("token$slot").apply()

    /** What this phone's admin app changed, newest first. GitHub keeps its own history too. */
    fun log(context: Context): List<String> =
        prefs(context).getString("log", "")!!.lines().filter { it.isNotBlank() }

    fun record(context: Context, line: String) {
        val stamp = java.text.DateFormat.getDateTimeInstance().format(java.util.Date())
        val lines = (listOf("$stamp  $line") + log(context)).take(100)
        prefs(context).edit().putString("log", lines.joinToString("\n")).apply()
    }
}

data class Release(
    val id: Long,
    val tag: String,
    val title: String,
    val notes: String,
    val draft: Boolean,
    val prerelease: Boolean,
    val downloads: Int,
    val bytes: Long,
)

private val ROLLOUT = Regex("""\n*<!--\s*psr:rollout=(\d+)\s*-->""")

fun rolloutOf(notes: String) = ROLLOUT.find(notes)?.groupValues?.get(1)?.toIntOrNull() ?: 100

fun withRollout(notes: String, percent: Int): String {
    val clean = notes.replace(ROLLOUT, "").trimEnd()
    return if (percent >= 100) clean else "$clean\n\n<!-- psr:rollout=$percent -->"
}

/** The few GitHub calls the admin needs. The token is only ever sent to api.github.com. */
class GitHub(private val token: String) {
    private fun call(method: String, path: String, body: JSONObject? = null): String {
        val connection = URL("https://api.github.com/repos/$REPO$path").openConnection() as HttpURLConnection
        connection.instanceFollowRedirects = false
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        // HttpURLConnection has no PATCH; GitHub accepts it as a POST override.
        connection.requestMethod = if (method == "PATCH") "POST" else method
        if (method == "PATCH") connection.setRequestProperty("X-HTTP-Method-Override", "PATCH")
        connection.setRequestProperty("Authorization", "Bearer $token")
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        connection.setRequestProperty("User-Agent", "PSRAdmin")
        if (body != null) {
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { it.write(body.toString().toByteArray()) }
        }
        val code = connection.responseCode
        if (code == 409 && path == "/merges") throw IOException("App mein beech mein badlav ho chuka hai. Ye kaam hatao aur AI se dobara banwao.")
        if (code == 409 || code == 422) throw IOException("GitHub par beech mein badlav hua hai. Dobara try karo.")
        if (code == 404 && method == "GET" && path.startsWith("/contents/")) return ""
        if (code !in 200..299) {
            throw IOException(
                when (code) {
                    401 -> "GitHub rejected the token"
                    403, 404 -> "The token is not allowed to do this ($code)"
                    else -> "GitHub answered $code"
                },
            )
        }
        return connection.inputStream.bufferedReader().use { it.readText() }
    }

    private fun status(path: String, body: JSONObject): Int {
        val connection = URL("https://api.github.com/repos/$REPO$path").openConnection() as HttpURLConnection
        connection.instanceFollowRedirects = false
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        connection.requestMethod = "POST"
        connection.setRequestProperty("Authorization", "Bearer $token")
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        connection.setRequestProperty("User-Agent", "PSRAdmin")
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "application/json")
        connection.outputStream.use { it.write(body.toString().toByteArray()) }
        return connection.responseCode
    }

    /**
     * What is wrong with the token, or "" when it can do both jobs. Nothing is changed: an unused
     * blob is created, and a build is asked for on a branch that does not exist.
     */
    fun check(): String {
        val contents = status("/git/blobs", JSONObject().put("content", "check").put("encoding", "utf-8"))
        if (contents == 401) return "Ye token galat hai ya expire ho gaya. GitHub par naya banao."
        val actions = status(
            "/actions/workflows/android.yml/dispatches",
            JSONObject().put("ref", "psr-permission-check-no-such-branch"),
        )
        val missing = listOfNotNull(
            "Contents: Read and write".takeIf { contents != 201 },
            "Actions: Read and write".takeIf { actions != 422 },
        )
        if (missing.isEmpty()) return ""
        return "Token mein ye permission nahi hai:\n• " + missing.joinToString("\n• ") +
            "\n\nGitHub > Settings > Developer settings > Fine-grained tokens mein token kholo, " +
            "Repository access mein $REPO chuno, ye permission do aur token yahan dobara daalo. " +
            "(codes $contents, $actions)"
    }

    fun releases(): List<Release> {
        val list = JSONArray(call("GET", "/releases?per_page=30"))
        return (0 until list.length()).map { i ->
            val r = list.getJSONObject(i)
            val assets = r.getJSONArray("assets")
            val all = (0 until assets.length()).map { assets.getJSONObject(it) }
            Release(
                r.getLong("id"), r.getString("tag_name"), r.optString("name"), r.optString("body"),
                r.getBoolean("draft"), r.getBoolean("prerelease"),
                all.sumOf { it.getInt("download_count") }, all.sumOf { it.getLong("size") },
            )
        }
    }

    fun update(id: Long, change: JSONObject) {
        call("PATCH", "/releases/$id", change)
    }

    /** The settings file as it is on GitHub now, with the id GitHub needs to replace it. */
    fun readConfig(): Pair<AppConfig, String?> {
        val answer = call("GET", "/contents/$CONFIG_PATH?ref=main")
        if (answer.isEmpty()) return AppConfig() to null
        val o = JSONObject(answer)
        val text = Base64.decode(o.getString("content"), Base64.DEFAULT).decodeToString()
        return (AppConfig.parse(text) ?: AppConfig()) to o.getString("sha")
    }

    fun writeConfig(config: AppConfig, sha: String?, message: String) {
        val text = config.toJson()
        require(text.length <= CONFIG_MAX_BYTES) { "Settings bahut badi ho gayi hain" }
        val body = JSONObject().put("message", message).put("branch", "main")
            .put("content", Base64.encodeToString(text.toByteArray(), Base64.NO_WRAP))
        if (sha != null) body.put("sha", sha)
        call("PUT", "/contents/$CONFIG_PATH", body)
    }

    /** Asks GitHub Actions to build, test and publish a new experimental release from main. */
    fun buildAndPublish() {
        call("POST", "/actions/workflows/android.yml/dispatches", JSONObject().put("ref", "main"))
    }

    /** Every file on main, as path to size. */
    fun files(): List<Pair<String, Int>> {
        val tree = JSONObject(call("GET", "/git/trees/main?recursive=1")).getJSONArray("tree")
        return (0 until tree.length()).map { tree.getJSONObject(it) }.filter { it.getString("type") == "blob" }
            .map { it.getString("path") to it.optInt("size") }
    }

    private fun entry(path: String, ref: String): JSONObject? =
        call("GET", "/contents/$path?ref=$ref").takeIf { it.isNotEmpty() }?.let(::JSONObject)

    /** A text file's content, or null when there is no such file. */
    fun readFile(path: String, ref: String = "main"): String? =
        entry(path, ref)?.let { Base64.decode(it.getString("content"), Base64.DEFAULT).decodeToString() }

    fun writeFile(path: String, content: ByteArray, message: String, branch: String = "main") {
        val body = JSONObject().put("message", message).put("branch", branch)
            .put("content", Base64.encodeToString(content, Base64.NO_WRAP))
        entry(path, branch)?.let { body.put("sha", it.getString("sha")) }
        call("PUT", "/contents/$path", body)
    }

    fun head(branch: String): String =
        JSONObject(call("GET", "/git/ref/heads/$branch")).getJSONObject("object").getString("sha")

    fun createBranch(branch: String) {
        call("POST", "/git/refs", JSONObject().put("ref", "refs/heads/$branch").put("sha", head("main")))
    }

    fun deleteBranch(branch: String) {
        call("DELETE", "/git/refs/heads/$branch")
    }

    /** Runs all tests on a branch. Nothing is published from a branch other than main. */
    fun testBranch(branch: String) {
        call("POST", "/actions/workflows/android.yml/dispatches", JSONObject().put("ref", branch))
    }

    /** "success", "failure"… for the newest test run of exactly what the branch holds now; "" when none yet. */
    fun testResult(branch: String): String {
        val sha = head(branch)
        val runs = JSONObject(call("GET", "/actions/runs?per_page=10&branch=$branch")).getJSONArray("workflow_runs")
        val run = (0 until runs.length()).map { runs.getJSONObject(it) }.firstOrNull { it.getString("head_sha") == sha }
            ?: return ""
        return if (run.getString("status") == "completed") run.getString("conclusion") else "running"
    }

    fun merge(branch: String, message: String) {
        call("POST", "/merges", JSONObject().put("base", "main").put("head", branch).put("commit_message", message))
    }

    /** Puts "what is new" where the next release and the app's popup read it from, in both wordings. */
    fun writeWhatsNew(hinglish: String, branch: String, english: String = hinglish) {
        val assets = "app/src/main/assets"
        writeFile("$assets/whatsnew.txt", (english.trim() + "\n").toByteArray(), "What is new [skip ci]", branch)
        writeFile("$assets/whatsnew-hi.txt", (hinglish.trim() + "\n").toByteArray(), "What is new [skip ci]", branch)
        var notes = readFile("docs/EXPERIMENTAL_NOTES.md", branch) ?: return
        fun put(tag: String, text: String) {
            val open = "<!--$tag-->"
            val start = notes.indexOf(open)
            val end = notes.indexOf("<!--/$tag-->")
            if (start < 0 || end < start) return
            notes = notes.substring(0, start + open.length) + "\n" + text.trim() + "\n" + notes.substring(end)
        }
        put("new", english)
        put("new-hi", hinglish)
        writeFile("docs/EXPERIMENTAL_NOTES.md", notes.toByteArray(), "Release notes [skip ci]", branch)
    }

    fun recentBuilds(): List<String> {
        val runs = JSONObject(call("GET", "/actions/runs?per_page=5")).getJSONArray("workflow_runs")
        return (0 until runs.length()).map {
            val r = runs.getJSONObject(it)
            val state = r.optString("conclusion").takeIf { c -> c.isNotEmpty() && c != "null" } ?: r.getString("status")
            "#${r.getInt("run_number")}  $state  ${r.getString("display_title").take(48)}"
        }
    }
}
