package com.proscreenrecorder.record

import com.proscreenrecorder.ui.tr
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
import android.os.Build
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.widget.Toast
import android.util.Log
import android.view.Display
import java.io.File
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.proscreenrecorder.BuildConfig
import com.proscreenrecorder.data.Library
import kotlin.concurrent.thread

/** UI-visible recording state. */
object RecorderState {
    var recording by mutableStateOf(false)
    var paused by mutableStateOf(false)
    var saving by mutableStateOf(false)
    /** Auto shape: capture is permitted and recording will begin once the shape is known. */
    var waiting by mutableStateOf(false)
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
    private var file: File? = null
    private var stopReason: String? = null
    /** The Auto shape waits a moment before starting; this is that waiting start. */
    private var pending: Runnable? = null
    private var poll: Runnable? = null

    /** Ends the recording safely before the file or the storage limit is reached. */
    private val watchdog = object : Runnable {
        override fun run() {
            val r = recorder ?: return
            // Debug builds let the emulator test use a tiny limit.
            val real = Limits.maxFile(Build.VERSION.SDK_INT)
            val max = if (BuildConfig.DEBUG) getSharedPreferences("debug", MODE_PRIVATE).getLong("maxFile", real) else real
            stopReason = Limits.stopReason(r.bytesWritten, Library(this@RecorderService).freeBytes(), max)
            if (stopReason != null) finish() else main.postDelayed(this, 2_000)
        }
    }

    private fun screenSize(): Size {
        val display = getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        val point = Point()
        @Suppress("DEPRECATION")
        display.getRealSize(point)
        return Size(point.x, point.y)
    }

    override fun onDestroy() {
        stopWaiting()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            START -> start(intent)
            PAUSE -> recorder?.let { it.pause(); RecorderState.pause(); notifyState() }
            RESUME -> recorder?.let { it.resume(); RecorderState.resume(); notifyState() }
            STOP -> if (pending != null) cancelCountdown() else finish()
            NOW -> pending?.let { main.removeCallbacks(it); it.run() }
        }
        if (recorder == null && pending == null && !RecorderState.saving) stopSelf()
        return START_NOT_STICKY
    }

    private fun start(intent: Intent) {
        if (recorder != null || pending != null || RecorderState.saving) return
        RecorderState.message = null
        var config = RecordConfig.load(this)
        val micAllowed = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        var note: String? = null
        if (config.audio != AudioMode.NONE && !micAllowed) {
            config = config.copy(audio = AudioMode.NONE)
            note = tr("Audio permission denied: recording without audio")
        }
        try {
            var type = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            if (config.audio != AudioMode.NONE && Build.VERSION.SDK_INT >= 30) {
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
                override fun onStop() = if (pending != null) cancelCountdown() else finish()
            }, main)

            val immediate = intent.getBooleanExtra(EXTRA_IMMEDIATE, false)
            if (config.orientation == Orientation.AUTO && !immediate) {
                waitForShape(p, config, note)
            } else {
                record(p, config, note)
            }
        } catch (e: Exception) {
            fail(e)
        }
    }

    private fun record(p: MediaProjection, config: RecordConfig, note: String?) {
        Log.i("PSR", "screen ${screenSize()} shape ${config.orientation}")
        stopReason = null
        check(Library(this).freeBytes() > Limits.MIN_FREE + 100_000_000) { "not enough free storage" }
        val target = Library(this).newFile()
        file = target
        val r = ScreenRecorder(this, p, config, target)
        recorder = r
        val (canvas, shortSide) = VideoSize.canvas(screenSize(), config.orientation, config.shortSide)
        FloatingState.beforeCapture?.invoke()
        val adjusted = r.start(canvas, shortSide)
        RecorderState.message = listOfNotNull(note, adjusted).joinToString("\n").ifEmpty { null }
        RecorderState.begin()
        FloatingState.screenshot = { done -> r.screenshot(screenSize(), main, done) }
        notifyState()
        main.postDelayed(watchdog, 2_000)
    }

    private fun fail(e: Exception) {
        RecorderState.message = tr("Could not start recording: %s", e.message)
        recorder?.let { runCatching { it.stop() } }
        recorder = null
        file?.delete()
        file = null
        projection?.stop()
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    /**
     * A video has one frame size for its whole length, and Start is pressed in a portrait app.
     * So Auto waits for the screen to turn landscape (a game opening) before it fixes the shape,
     * and records portrait if the user asks for that or nothing turns within [WAIT_MS].
     */
    private fun waitForShape(p: MediaProjection, config: RecordConfig, note: String?) {
        val begin = Runnable {
            stopWaiting()
            try {
                record(p, config, note)
            } catch (e: Exception) {
                fail(e)
                stopSelf()
            }
        }
        pending = begin
        RecorderState.waiting = true
        notifyState() // replaces the recording notification with the waiting one
        // Asks for the screen size instead of waiting for display callbacks: on the Android 14
        // emulator a DisplayListener here did not report the rotation in time.
        val deadline = SystemClock.uptimeMillis() + WAIT_MS
        var landscapeSince = 0L
        val look = object : Runnable {
            override fun run() {
                val now = SystemClock.uptimeMillis()
                val screen = screenSize()
                if (screen.width <= screen.height) {
                    landscapeSince = 0
                } else if (landscapeSince == 0L) {
                    landscapeSince = now
                }
                // Landscape must hold for a moment, so a passing rotation does not decide the shape.
                val settled = landscapeSince != 0L && now - landscapeSince >= SETTLE_MS
                if (settled || (landscapeSince == 0L && now >= deadline)) begin.run() else main.postDelayed(this, POLL_MS)
            }
        }
        poll = look
        look.run()
        RecorderState.message =
            tr("Waiting: recording starts when your game turns the screen landscape. For portrait, tap Record now in the notification, or wait 30 seconds.")
        Toast.makeText(this, RecorderState.message, Toast.LENGTH_LONG).show()
    }

    private fun stopWaiting() {
        pending?.let { main.removeCallbacks(it) }
        pending = null
        RecorderState.waiting = false
        poll?.let { main.removeCallbacks(it) }
        poll = null
    }

    private fun cancelCountdown() {
        stopWaiting()
        RecorderState.message = tr("Recording cancelled")
        projection?.stop()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun finish() {
        val r = recorder ?: return
        val target = file ?: return
        recorder = null
        FloatingState.screenshot = null
        main.removeCallbacks(watchdog)
        RecorderState.recording = false
        RecorderState.saving = true
        thread(name = "save") {
            val ok = runCatching { r.stop() }.getOrDefault(false)
            projection?.stop()
            var result = if (!ok) {
                target.delete()
                tr("Recording failed: no video was saved")
            } else {
                runCatching { Library(this).moveToGallery(target) }
                    .fold({ tr("Saved to Gallery") }, { tr("Saved in app only. Could not move it to the Gallery: %s", it.message) })
            }
            if (ok && r.noAudio) {
                result += "\n" + tr("The phone delivered no audio, so this video has no sound.")
            } else if (ok && r.systemSilent) {
                result += "\n" + tr("No app sound was captured. The app may block audio capture, or nothing was playing.")
            }
            stopReason?.let { result = "${tr(it)}\n$result" }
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

        if (pending != null) {
            return Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.presence_video_online)
                .setContentTitle(tr("Waiting to record"))
                .setContentText(tr("Starts when the screen turns landscape"))
                .setOngoing(true)
                .addAction(action(NOW, "Record now"))
                .addAction(action(STOP, "Cancel"))
                .build()
        }

        val paused = RecorderState.paused
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.presence_video_online)
            .setContentTitle(tr(if (paused) "Recording paused" else "Recording screen"))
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
        const val NOW = "now"
        const val EXTRA_CODE = "code"
        const val EXTRA_DATA = "data"
        const val EXTRA_IMMEDIATE = "immediate"
        private const val CHANNEL = "recording"
        private const val ID = 1
        private const val WAIT_MS = 30_000L
        private const val SETTLE_MS = 2_000L
        private const val POLL_MS = 500L

        fun intent(context: Context, action: String) =
            Intent(context, RecorderService::class.java).setAction(action)
    }
}
