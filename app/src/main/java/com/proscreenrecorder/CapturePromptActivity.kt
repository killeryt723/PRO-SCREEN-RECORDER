package com.proscreenrecorder

import android.Manifest
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.proscreenrecorder.record.RecordConfig
import com.proscreenrecorder.record.RecorderService

/**
 * Invisible prompt activity launched from the floating bubble so Android can grant
 * MediaProjection in the current app's orientation and start recording immediately.
 */
class CapturePromptActivity : ComponentActivity() {
    private var config = RecordConfig()

    private val capture = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        if (result.resultCode == RESULT_OK && data != null) {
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
                if (config.singleApp) MediaProjectionConfig.createConfigForUserChoice()
                else MediaProjectionConfig.createConfigForDefaultDisplay(),
            )
        } else {
            manager.createScreenCaptureIntent()
        }
        capture.launch(request)
    }
}
