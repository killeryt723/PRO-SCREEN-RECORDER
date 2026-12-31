package com.proscreenrecorder.update

/** The rules of the update feed, kept free of Android classes so unit tests can check them. */
object ReleaseRules {
    /** "v0.4.0-test.7" to [0, 4, 0, 7]; a stable version sorts above every test of the same number. */
    fun parse(version: String): List<Int>? {
        val m = Regex("""v?(\d+)\.(\d+)\.(\d+)(?:-test\.(\d+))?""").matchEntire(version) ?: return null
        val (major, minor, patch, test) = m.destructured
        return listOf(major.toInt(), minor.toInt(), patch.toInt(), if (test.isEmpty()) Int.MAX_VALUE else test.toInt())
    }

    fun isNewer(candidate: String, installed: String): Boolean {
        val a = parse(candidate) ?: return false
        val b = parse(installed) ?: return false
        val i = a.indices.firstOrNull { a[it] != b[it] } ?: return false
        return a[i] > b[i]
    }

    /** The part of the release notes written for users, without test reports or hidden lines. */
    fun whatsNew(notes: String, hinglish: Boolean = false): String {
        val own = if (hinglish) notes.substringAfter("<!--new-hi-->", "").substringBefore("<!--/new-hi-->") else ""
        val marked = own.ifBlank { notes.substringAfter("<!--new-->", "").substringBefore("<!--/new-->") }
        return marked.ifBlank { notes.substringBefore("**Automated") }.replace(Regex("<!--.*?-->"), "").trim()
    }

    /** Share of phones that should be offered this release, from a hidden line in its notes. */
    fun rollout(notes: String): Int =
        Regex("""<!--\s*psr:rollout=(\d+)\s*-->""").find(notes)?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(0, 100) ?: 100
}
