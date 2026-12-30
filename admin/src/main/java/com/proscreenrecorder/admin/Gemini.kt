package com.proscreenrecorder.admin

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Google's Gemini API with the owner's own free key. The key is only ever sent to Google. */
class Gemini(private val key: String) {
    private fun call(path: String, body: JSONObject? = null): JSONObject {
        val connection = URL("https://generativelanguage.googleapis.com/v1beta/$path").openConnection() as HttpURLConnection
        connection.instanceFollowRedirects = false
        connection.connectTimeout = 20_000
        connection.readTimeout = 300_000
        connection.setRequestProperty("x-goog-api-key", key)
        if (body != null) {
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { it.write(body.toString().toByteArray()) }
        }
        val code = connection.responseCode
        if (code !in 200..299) {
            throw IOException(
                when (code) {
                    400, 401, 403 -> "Google ne AI key ya request nahi maani ($code)"
                    404 -> "Ye model nahi mila. Doosra model chuno."
                    429 -> "Free limit khatam. Thodi der ya kal try karo, ya doosra model chuno."
                    else -> "AI abhi jawab nahi de raha ($code)"
                },
            )
        }
        return JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
    }

    /** Text models this key can use, "flash" ones (the free, fast kind) first. */
    fun models(): List<String> {
        val list = call("models?pageSize=200").getJSONArray("models")
        val names = (0 until list.length()).map { list.getJSONObject(it) }
            .filter { "generateContent" in it.optJSONArray("supportedGenerationMethods").toString() }
            .map { it.getString("name").removePrefix("models/") }
            .filter { name -> name.startsWith("gemini") && listOf("image", "tts", "audio", "live", "embedding", "robotics", "computer").none { it in name } }
        return names.sortedWith(compareBy<String> { "flash" !in it || "lite" in it }.thenByDescending { it }).take(8)
    }

    /** Asks for a JSON answer. */
    fun ask(model: String, prompt: String): String {
        val body = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))))
            .put("generationConfig", JSONObject().put("responseMimeType", "application/json"))
        val parts = call("models/$model:generateContent", body).optJSONArray("candidates")
            ?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
            ?: throw IOException("AI ne khaali jawab diya")
        return (0 until parts.length()).map { parts.getJSONObject(it) }
            .filterNot { it.optBoolean("thought") }.joinToString("") { it.optString("text") }
    }
}
