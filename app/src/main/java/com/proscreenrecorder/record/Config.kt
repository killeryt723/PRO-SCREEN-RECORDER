package com.proscreenrecorder.record

import android.content.Context

enum class AudioMode(val label: String, val usesSystem: Boolean, val usesMic: Boolean) {
    BOTH("System + Mic", true, true),
    SYSTEM("System only", true, false),
    MIC("Mic only", false, true),
    NONE("No audio", false, false),
}

/** Shape of the video, fixed for a whole session. The phone itself can rotate freely. */
enum class Orientation(val label: String) {
    AUTO("Auto"),
    LANDSCAPE("Landscape (games)"),
    PORTRAIT("Portrait"),
    SQUARE("Sharp gaming (square)"),
}

data class RecordConfig(
    val shortSide: Int = 1080,
    val fps: Int = 30,
    val mbps: Int = 8,
    val audio: AudioMode = AudioMode.SYSTEM,
    val micGain: Float = 1f,
    val systemGain: Float = 1f,
    val singleApp: Boolean = false,
    val orientation: Orientation = Orientation.AUTO,
) {
    fun save(context: Context) {
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit()
            .putInt("shortSide", shortSide).putInt("fps", fps).putInt("mbps", mbps)
            .putString("audio", audio.name)
            .putFloat("micGain", micGain).putFloat("systemGain", systemGain)
            .putBoolean("singleApp", singleApp)
            .putString("orientation", orientation.name)
            .apply()
    }

    companion object {
        fun load(context: Context): RecordConfig {
            val p = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
            val d = RecordConfig()
            return RecordConfig(
                p.getInt("shortSide", d.shortSide),
                p.getInt("fps", d.fps),
                p.getInt("mbps", d.mbps),
                AudioMode.entries.firstOrNull { it.name == p.getString("audio", null) } ?: d.audio,
                p.getFloat("micGain", d.micGain),
                p.getFloat("systemGain", d.systemGain),
                p.getBoolean("singleApp", d.singleApp),
                Orientation.entries.firstOrNull { it.name == p.getString("orientation", null) } ?: d.orientation,
            )
        }
    }
}
