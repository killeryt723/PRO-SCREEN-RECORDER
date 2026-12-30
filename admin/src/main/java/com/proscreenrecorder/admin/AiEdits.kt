package com.proscreenrecorder.admin

import org.json.JSONObject

/**
 * The limits on what an AI may change. Only the public app's own source: never the build,
 * test or release files, the permissions list, the updater that checks signatures, or this admin app.
 */
object AiEdits {
    fun allowed(path: String): Boolean =
        (path.startsWith("app/src/main/java/") && path.endsWith(".kt") ||
            path.startsWith("app/src/main/res/") && path.endsWith(".xml")) &&
            ".." !in path && !path.startsWith("app/src/main/java/com/proscreenrecorder/update/")

    data class Change(val path: String, val old: String, val new: String)

    data class Plan(val summary: String, val changes: List<Change>)

    /** Reads the model's answer. An empty [Change.old] means a new file. */
    fun parse(answer: String): Plan {
        val o = JSONObject(answer.substring(answer.indexOf('{'), answer.lastIndexOf('}') + 1))
        val changes = mutableListOf<Change>()
        o.optJSONArray("edits")?.let { list ->
            for (i in 0 until list.length()) list.getJSONObject(i).let {
                require(it.getString("old").isNotEmpty()) { "AI ka jawab adhoora hai" }
                changes += Change(it.getString("path"), it.getString("old"), it.getString("new"))
            }
        }
        o.optJSONArray("new_files")?.let { list ->
            for (i in 0 until list.length()) list.getJSONObject(i).let {
                changes += Change(it.getString("path"), "", it.getString("content"))
            }
        }
        changes.firstOrNull { !allowed(it.path) }?.let { throw IllegalArgumentException("AI ne band file badalni chahi: ${it.path}") }
        return Plan(o.optString("summary").take(800), changes)
    }

    /** The full new text of every touched file, or an error when an edit does not fit exactly once. */
    fun apply(plan: Plan, files: Map<String, String?>): Map<String, String> {
        val result = linkedMapOf<String, String>()
        for (change in plan.changes) {
            val now = result[change.path] ?: files[change.path]
            result[change.path] = if (change.old.isEmpty()) {
                require(now == null) { "File pehle se hai: ${change.path}" }
                change.new
            } else {
                requireNotNull(now) { "File nahi mili: ${change.path}" }
                val at = now.indexOf(change.old)
                require(at >= 0 && now.indexOf(change.old, at + 1) < 0) { "AI ka badlav file mein fit nahi hua: ${change.path}" }
                now.replaceRange(at, at + change.old.length, change.new)
            }
        }
        require(result.isNotEmpty()) { "AI ne koi badlav nahi diya" }
        return result
    }
}
