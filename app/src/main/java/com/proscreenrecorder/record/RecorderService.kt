package com.proscreenrecorder.record

import android.Manifest
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Point
import android.hardware.display.DisplayManager
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.view.Display
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.proscreenrecorder.data.Library
import kotlin.concurrent.thread

/** UI-visible recording state. */
object RecorderState {
    var recording by mutableStateOf(false)
    var paused by mutableStateOf(false)
    var saving by mutableStateOf(false)
    var message by mutableStateOf<String?>(null)
    private var startedAt = 0L
    private var pausedAt = 0L

    fun begin() { startedAt = SystemClock.elapsedRealtime(); recording = true; paused = false }
    fun pause() { pausedAt = SystemClock.elapsedRealtime(); paused = true }
    fun resume() { startedAt += SystemClock.elapsedRealtime() - pausedAt; paused = false }
    fun elapsedMs(): Long = when {
        !recording -> 0
        paused -> pausedAt - startedAt
        else -> SystemClock.elapsedRealtime() - startedAt
    }
}

class RecorderService : Service() {
    private var recorder: ScreenRecorder? = null
    private var projection: MediaProjection? = null
    private val main = Handler(Looper.getMainLooper())
    private var follow = false
    private var pending: Size? = null
    private val applyResize = Runnable {
        val size = pending ?: return@Runnable
        val r = recorder ?: return@Runnable
        thread(name = "resize") {
            runCatching { r.resize(size.width, size.height) }.onFailure {
                main.post {
                    RecorderState.message = "Stopped: could not follow the new screen size (${it.message})"
                    finish()
                }
            }
        }
    }
    // Android 13 and older have no captured-size callback, so watch the display.
    private val rotation = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayRemoved(displayId: Int) = Unit
        override fun onDisplayChanged(displayId: Int) {
            if (displayId == Display.DEFAULT_DISPLAY) contentResized(screenSize())
        }
    }

    private fun screenSize(): Size {
        val display = getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        val point = Point()
        @Suppress("DEPRECATION")
        display.getRealSize(point)
        return Size(point.x, point.y)
    }

    private fun contentResized(size: Size) {
        if (!follow) return
        pending = size
        main.removeCallbacks(applyResize)
        main.postDelayed(applyResize, 600)
    }

    private fun stopWatching() {
        follow = false
        main.removeCallbacks(applyResize)
        getSystemService(DisplayManager::class.java).unregisterDisplayListener(rotation)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            START -> start(intent)
            PAUSE -> recorder?.let { it.pause(); RecorderState.pause(); notifyState() }
            RESUME -> recorder?.let { it.resume(); RecorderState.resume(); notifyState() }
            STOP -> finish()
        }
        if (recorder == null && !RecorderState.saving) stopSelf()
        return START_NOT_STICKY
    }

    private fun start(intent: Intent) {
        if (recorder != null || RecorderState.saving) return
        RecorderState.message = null
        var config = RecordConfig.load(this)
        val micAllowed = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        var note: String? = null
        if (config.audio != AudioMode.NONE && !micAllowed) {
            config = config.copy(audio = AudioMode.NONE)
            note = "Audio permission denied: recording without audio"
        }
        try {
            var type = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            if (config.audio != AudioMode.NONE && android.os.Build.VERSION.SDK_INT >= 30) {
                type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            }
            startForeground(ID, notification(), type)

            @Suppress("DEPRECATION")
            val data = intent.getParcelableExtra<Intent>(EXTRA_DATA)!!
            val p = getSystemService(MediaProjectionManager::class.java)
                .getMediaProjection(intent.getIntExtra(EXTRA_CODE, Activity.RESULT_CANCELED), data)!!
            projection = p
            // Required before createVirtualDisplay on Android 14+.
            p.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() = finish()
                override fun onCapturedContentResize(width: Int, height: Int) = contentResized(Size(width, height))
            }, main)

            val library = Library(this)
            val r = ScreenRecorder(this, p, config) { library.newFile() }
            recorder = r
            val screen = screenSize()
            val long = maxOf(screen.width, screen.height)
            val short = minOf(screen.width, screen.height)
            val start = when (config.orientation) {
                Orientation.AUTO -> screen
                Orientation.LANDSCAPE -> Size(long, short)
                Orientation.PORTRAIT -> Size(short, long)
            }
            val adjusted = r.start(start.width, start.height)
            follow = config.orientation == Orientation.AUTO
            if (follow && android.os.Build.VERSION.SDK_INT < 34) {
                getSystemService(DisplayManager::class.java).registerDisplayListener(rotation, main)
            }
            RecorderState.message = listOfNotNull(note, adjusted).joinToString("\n").ifEmpty { null }
            RecorderState.begin()
            notifyState()
        } catch (e: Exception) {
            RecorderState.message = "Could not start recording: ${e.message}"
            recorder?.let { runCatching { it.stop() } }
            recorder = null
            stopWatching()
            projection?.stop()
            stopForeground(STOP_FOREGROUND_REMOVE)
        }
    }

    private fun finish() {
        val r = recorder ?: return
        recorder = null
        stopWatching()
        RecorderState.recording = false
        RecorderState.saving = true
        thread(name = "save") {
            val files = runCatching { r.stop() }.getOrDefault(emptyList())
            projection?.stop()
            var result = if (files.isEmpty()) {
                "Recording failed: no video was saved"
            } else {
                runCatching { files.forEach { Library(this).exportToGallery(it) } }.fold(
                    { "Saved to app library and Gallery" },
                    { "Saved in app. Gallery export failed: ${it.message}" },
                )
            }
            if (files.size > 1) result += "\n${files.size} files: the screen size changed while recording"
            if (files.isNotEmpty() && r.systemSilent) {
                result += "\nNo app sound was captured. The app may block audio capture, or nothing was playing."
            }
            main.post {
                RecorderState.saving = false
                RecorderState.message = result
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Recording", NotificationManager.IMPORTANCE_LOW),
        )
        fun action(name: String, label: String) = Notification.Action.Builder(
            null, label,
            PendingIntent.getService(this, name.hashCode(), intent(this, name), PendingIntent.FLAG_IMMUTABLE),
        ).build()

        val paused = RecorderState.paused
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.presence_video_online)
            .setContentTitle(if (paused) "Recording paused" else "Recording screen")
            .setOngoing(true)
            .addAction(if (paused) action(RESUME, "Resume") else action(PAUSE, "Pause"))
            .addAction(action(STOP, "Stop"))
            .build()
    }

    private fun notifyState() = getSystemService(NotificationManager::class.java).notify(ID, notification())

    companion object {
        const val START = "start"
        const val PAUSE = "pause"
        const val RESUME = "resume"
        const val STOP = "stop"
        const val EXTRA_CODE = "code"
        const val EXTRA_DATA = "data"
        private const val CHANNEL = "recording"
        private const val ID = 1

        fun intent(context: Context, action: String) =
            Intent(context, RecorderService::class.java).setAction(action)
    }
}
