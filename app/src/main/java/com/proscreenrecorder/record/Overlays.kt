package com.proscreenrecorder.record

import com.proscreenrecorder.ui.tr
import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Size
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.proscreenrecorder.CapturePromptActivity
import com.proscreenrecorder.R
import kotlin.math.hypot

internal fun Context.dpi(value: Int) = (value * resources.displayMetrics.density).toInt()

/** The whole screen, including the parts under the system bars. */
internal fun fullScreen(context: Context, wm: WindowManager): Size =
    if (Build.VERSION.SDK_INT >= 30) {
        wm.maximumWindowMetrics.bounds.let { Size(it.width(), it.height()) }
    } else {
        context.resources.displayMetrics.let { Size(it.widthPixels, it.heightPixels) }
    }

internal fun rounded(context: Context, color: Int, radius: Int) = GradientDrawable().apply {
    setColor(color)
    cornerRadius = context.dpi(radius).toFloat()
}

/**
 * An overlay window's content that can be dragged from anywhere, buttons included, and stays
 * where it is dropped. A tap still reaches the button under the finger.
 */
@SuppressLint("ViewConstructor")
internal class DragFrame(
    context: Context,
    private val wm: WindowManager,
    /** Touches that start here (a slider) are left alone. */
    private val exempt: (MotionEvent) -> Boolean = { false },
    private val moved: (Int, Int) -> Unit,
) : FrameLayout(context) {
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var fromX = 0
    private var fromY = 0
    private var blocked = false
    private var dragging = false

    private val window get() = layoutParams as WindowManager.LayoutParams

    private fun begin(event: MotionEvent) {
        downX = event.rawX
        downY = event.rawY
        fromX = window.x
        fromY = window.y
        blocked = exempt(event)
        dragging = false
    }

    private fun far(event: MotionEvent) = !blocked && hypot(event.rawX - downX, event.rawY - downY) > slop

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) begin(event)
        return event.actionMasked == MotionEvent.ACTION_MOVE && far(event)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        // The lift-off point counts too, so the panel lands exactly where the finger left it.
        val following = event.actionMasked == MotionEvent.ACTION_MOVE && (dragging || far(event))
        if (following || (dragging && event.actionMasked == MotionEvent.ACTION_UP)) {
            dragging = true
            move(fromX + (event.rawX - downX).toInt(), fromY + (event.rawY - downY).toInt())
        }
        return true
    }

    /** Moves the window, keeping all of it on the screen. */
    fun move(x: Int, y: Int) {
        val screen = fullScreen(context, wm)
        val params = window
        params.x = x.coerceIn(0, maxOf(0, screen.width - width))
        params.y = y.coerceIn(0, maxOf(0, screen.height - height))
        wm.updateViewLayout(this, params)
        moved(params.x, params.y)
    }
}

/** Saves what the recording currently sees to Pictures, and shows a small card about it. */
internal class Screenshots(private val context: Context, private val wm: WindowManager) {
    private val main = Handler(Looper.getMainLooper())
    private var banner: LinearLayout? = null

    /** [visible] hides and restores this app's own panels around the capture. */
    fun take(visible: (Boolean) -> Unit) {
        val grab = FloatingState.screenshot
        if (grab == null) {
            if (RecorderState.waiting || RecorderState.saving) {
                Toast.makeText(context, tr("Try again in a moment"), Toast.LENGTH_SHORT).show()
                return
            }
            // No recording to take a picture from: Android asks for one-time permission first.
            // The request is started before anything is hidden, or Android would refuse it.
            close()
            context.openScreen(CapturePromptActivity.intent(context, screenshot = true)) {
                FloatingState.shot?.invoke(ShotStage.DONE)
            }
            FloatingState.shot?.invoke(ShotStage.ASKING)
            return
        }
        close()
        visible(false)
        main.postDelayed({
            grab { bitmap ->
                main.post {
                    visible(true)
                    deliver(bitmap)
                }
            }
        }, 250)
    }

    /** Saves the picture and shows the card, or says that it failed. */
    fun deliver(bitmap: Bitmap?) {
        val saved = bitmap?.let { runCatching { save(it) }.getOrNull() }
        if (saved != null) show(saved)
        else Toast.makeText(context, tr("Screenshot failed"), Toast.LENGTH_SHORT).show()
    }

    private fun save(bitmap: Bitmap): Uri {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "PSR_${System.currentTimeMillis()}.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/ProScreenRecorder")
        }
        val resolver = context.contentResolver
        val uri = checkNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))
        resolver.openOutputStream(uri)!!.use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        return uri
    }

    private fun show(uri: Uri) {
        fun dp(v: Int) = context.dpi(v)
        fun start(intent: Intent) {
            runCatching {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION))
            }.onFailure { Toast.makeText(context, tr("No app can open this"), Toast.LENGTH_SHORT).show() }
        }
        fun view() = start(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "image/png"))
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(context, Color.WHITE, 16)
            setPadding(dp(14), dp(10), dp(14), dp(6))
            elevation = dp(8).toFloat()
        }
        val title = TextView(context).apply {
            text = tr("Screenshot saved\nTap to view")
            setTextColor(Color.BLACK)
            textSize = 14f
            setOnClickListener { view() }
        }
        val actions = LinearLayout(context)
        fun action(icon: Int, label: String, run: () -> Unit) = actions.addView(
            ImageView(context).apply {
                setImageResource(icon)
                setColorFilter(Color.DKGRAY)
                setPadding(dp(10), dp(10), dp(10), dp(10))
                contentDescription = tr(label)
                setOnClickListener { run() }
            },
            LinearLayout.LayoutParams(0, dp(44), 1f),
        )
        action(R.drawable.ic_share, "Share") {
            val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            start(Intent.createChooser(send, tr("Share screenshot")))
        }
        action(R.drawable.ic_edit, "Edit") {
            start(Intent(Intent.ACTION_EDIT).setDataAndType(uri, "image/png").addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION))
        }
        action(R.drawable.ic_delete, "Delete") {
            context.contentResolver.delete(uri, null, null)
            close()
        }
        box.addView(title)
        box.addView(actions)
        val width = fullScreen(context, wm).width - dp(16)
        wm.addView(box, overlayParams(width, WindowManager.LayoutParams.WRAP_CONTENT, dp(8), dp(32)))
        banner = box
        main.postDelayed({ if (banner === box) close() }, 5000)
    }

    fun close() {
        banner?.let { runCatching { wm.removeView(it) } }
        banner = null
    }
}
