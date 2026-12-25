package com.proscreenrecorder.data

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.concurrent.thread

/** One change to the library at a time, kept running when the Videos screen is left. */
object LibraryOps {
    var busy by mutableStateOf<String?>(null)
        private set
    var version by mutableStateOf(0)
        private set
    var message by mutableStateOf<String?>(null)

    fun run(recording: Recording, done: String, action: () -> Unit) {
        if (busy != null) return
        busy = recording.key
        message = null
        thread(name = "library") {
            val result = runCatching(action).fold({ done }, { it.message ?: "That did not work" })
            Handler(Looper.getMainLooper()).post {
                message = result
                busy = null
                version++
            }
        }
    }
}
