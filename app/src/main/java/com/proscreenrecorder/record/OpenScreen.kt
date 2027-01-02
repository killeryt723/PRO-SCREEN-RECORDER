package com.proscreenrecorder.record

import com.proscreenrecorder.ui.tr
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.Toast

/**
 * Opens one of the app's screens from a floating window. Some phones silently refuse this unless
 * the owner allows it, so when no screen appears, say what to switch on.
 */
internal fun Context.openScreen(intent: Intent, refused: () -> Unit = {}) {
    val asked = SystemClock.elapsedRealtime()
    val app = applicationContext
    runCatching { startActivity(intent) }
    Handler(Looper.getMainLooper()).postDelayed({
        if (FloatingState.screenOpenedAt < asked) {
            refused()
            Toast.makeText(
                app,
                tr("Your phone blocked this. In App info, allow pop-up windows from the background."),
                Toast.LENGTH_LONG,
            ).show()
        }
    }, 4000)
}
