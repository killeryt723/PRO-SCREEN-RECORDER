package com.proscreenrecorder.record

import com.proscreenrecorder.ui.tr
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.WindowManager
import com.proscreenrecorder.R

/**
 * One picture of the screen while nothing is being recorded. Android requires a foreground
 * service for screen capture; it takes a single frame and stops.
 */
class ScreenshotService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var done = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NOTIFICATION, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        val code = intent?.getIntExtra(EXTRA_CODE, 0) ?: 0
        @Suppress("DEPRECATION")
        val data: Intent? = if (Build.VERSION.SDK_INT >= 33) {
            intent?.getParcelableExtra(EXTRA_DATA, Intent::class.java)
        } else {
            intent?.getParcelableExtra(EXTRA_DATA)
        }
        if (data == null || projection != null) {
            if (projection == null) finish(null)
            return START_NOT_STICKY
        }
        // Wait for Android's permission window to leave the screen, then show the drawing again.
        main.postDelayed({ FloatingState.shot?.invoke(ShotStage.CAPTURING) }, 400)
        main.postDelayed({ runCatching { capture(code, data) }.onFailure { finish(null) } }, 700)
        return START_NOT_STICKY
    }

    private fun capture(code: Int, data: Intent) {
        val session = getSystemService(MediaProjectionManager::class.java).getMediaProjection(code, data)!!
        projection = session
        session.registerCallback(object : MediaProjection.Callback() {}, main)
        val screen = fullScreen(this, getSystemService(WindowManager::class.java))
        val images = ImageReader.newInstance(screen.width, screen.height, PixelFormat.RGBA_8888, 2)
        reader = images
        images.setOnImageAvailableListener({ source ->
            if (done) return@setOnImageAvailableListener
            val image = source.acquireLatestImage() ?: return@setOnImageAvailableListener
            val bitmap = runCatching { bitmapOf(image) }.getOrNull()
            image.close()
            finish(bitmap)
        }, main)
        display = session.createVirtualDisplay(
            "psr-screenshot", screen.width, screen.height, resources.configuration.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, images.surface, null, main,
        )
        main.postDelayed({ finish(null) }, 3000)
    }

    private fun bitmapOf(image: Image): Bitmap {
        val plane = image.planes[0]
        val padded = Bitmap.createBitmap(plane.rowStride / plane.pixelStride, image.height, Bitmap.Config.ARGB_8888)
        padded.copyPixelsFromBuffer(plane.buffer)
        return Bitmap.createBitmap(padded, 0, 0, image.width, image.height)
    }

    private fun finish(bitmap: Bitmap?) {
        if (done) return
        done = true
        release()
        FloatingState.shot?.invoke(ShotStage.DONE)
        Screenshots(this, getSystemService(WindowManager::class.java)).deliver(bitmap)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun release() {
        reader?.setOnImageAvailableListener(null, null)
        display?.release()
        display = null
        projection?.stop()
        projection = null
        reader?.close()
        reader = null
    }

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        release()
        super.onDestroy()
    }

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Screenshot", NotificationManager.IMPORTANCE_LOW),
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_shot)
            .setContentTitle(tr("Taking a screenshot"))
            .build()
    }

    companion object {
        private const val CHANNEL = "screenshot"
        private const val NOTIFICATION = 3
        private const val EXTRA_CODE = "code"
        private const val EXTRA_DATA = "data"

        fun intent(context: Context, code: Int, data: Intent): Intent =
            Intent(context, ScreenshotService::class.java).putExtra(EXTRA_CODE, code).putExtra(EXTRA_DATA, data)
    }
}
