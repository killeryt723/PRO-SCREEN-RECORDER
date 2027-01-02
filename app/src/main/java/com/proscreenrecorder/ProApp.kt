package com.proscreenrecorder

import android.app.Application
import com.proscreenrecorder.ui.Words

/** Loads the language before any screen, notification or floating button shows a text. */
class ProApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Words.load(this)
    }
}
