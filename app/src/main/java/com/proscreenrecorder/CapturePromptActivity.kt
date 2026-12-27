package com.proscreenrecorder

import android.Manifest
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.proscreenrecorder.record.FloatingState
import com.proscreenrecorder.record.RecordConfig
import com.proscreenrecorder.record.RecorderService
import com.proscreenrecorder.record.ScreenshotService
import com.proscreenrecorder.record.ShotStage

/**
 * Invisible prompt activity launched from the floating bubble so Android can grant
 * MediaProjection in the current app's orientation and start recording immediately.
 */
class CapturePromptActivity : ComponentActivity() {
    private var config = RecordConfig()
    private val screenshot get() = intent.getBooleanExtra(EXTRA_SCREENSHOT, false)
    private var handedOver = false

    private val capture = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        if (result.resultCode == RESULT_OK && data != null && screenshot) {
            handedOver = true
            startForegroundService(ScreenshotService.intent(this, result.resultCode, data))
        } else if (result.resultCode == RESULT_OK && data != null) {
            startForegroundService(
                RecorderService.intent(this, RecorderService.START)
                    .putExtra(RecorderService.EXTRA_CODE, result.resultCode)
                    .putExtra(RecorderService.EXTRA_DATA, data)
                    .putExtra(RecorderService.EXTRA_IMMEDIATE, true),
            )
        }
        finish()
    }

    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        requestCapture()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        config = RecordConfig.load(this)
        // A rebuilt screen already has its request open; asking again would stack a second one.
        if (savedInstanceState != null) return
        if (screenshot) return requestCapture()
        val wanted = buildList {
            if (config.audio.usesMic || config.audio.usesSystem) add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (wanted.isEmpty()) requestCapture() else permissions.launch(wanted.toTypedArray())
    }

    private fun requestCapture() {
        val manager = getSystemService(MediaProjectionManager::class.java)
        val request = if (Build.VERSION.SDK_INT >= 34) {
            manager.createScreenCaptureIntent(
                if (config.singleApp && !screenshot) MediaProjectionConfig.createConfigForUserChoice()
                else MediaProjectionConfig.createConfigForDefaultDisplay(),
            )
        } else {
            manager.createScreenCaptureIntent()
        }
        capture.launch(request)
    }

    override fun onResume() {
        super.onResume()
        FloatingState.screenOpenedAt = SystemClock.elapsedRealtime()
    }

    override fun onDestroy() {
        // Refused or dismissed: bring the floating windows back.
        if (screenshot && !handedOver && isFinishing) FloatingState.shot?.invoke(ShotStage.DONE)
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_SCREENSHOT = "screenshot"

        /** A fresh prompt each time: one left behind unanswered must not swallow the next tap. */
        fun intent(context: Context, screenshot: Boolean): Intent =
            Intent(context, CapturePromptActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                .putExtra(EXTRA_SCREENSHOT, screenshot)
    }
}
