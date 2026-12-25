package com.proscreenrecorder.data

/** Rules for the name a person types when renaming a recording. */
object Names {
    private const val MAX = 80
    private val forbidden = Regex("""[\\/:*?"<>|\u0000-\u001f\u007f]""")

    /** The file name (with .mp4) for what was typed, or null if nothing usable remains. */
    fun fileName(typed: String): String? {
        val base = typed.trim().removeSuffix(".mp4").replace(forbidden, "")
            .trim().trimStart('.').take(MAX).trim()
        // Cutting at the limit must not leave half of an emoji behind.
        val whole = if (base.lastOrNull()?.isHighSurrogate() == true) base.dropLast(1) else base
        return if (whole.isEmpty()) null else "$whole.mp4"
    }
}
