package com.proscreenrecorder.record

import com.proscreenrecorder.ui.tr
import android.Manifest
import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.text.format.DateUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.proscreenrecorder.CapturePromptActivity
import com.proscreenrecorder.MainActivity
import com.proscreenrecorder.R
import kotlin.math.abs
import kotlin.math.hypot

/** Steps of a screenshot taken without a recording: what of this app may be on screen. */
enum class ShotStage { ASKING, CAPTURING, DONE }

object FloatingState {
    /** Set while the floating button runs, so a screenshot can hide its windows. */
    var shot: ((ShotStage) -> Unit)? = null

    /** When one of the app's screens last came to the front. */
    var screenOpenedAt = 0L

    var active by mutableStateOf(false)

    /** Goes up when the tools sheet changes a setting, so the app reads it again. */
    var configVersion by mutableStateOf(0)
        private set

    fun configChanged() {
        configVersion++
    }

    /** Lets the bubble get out of the way just before the first frame is captured. */
    var beforeCapture: (() -> Unit)? = null

    /** Set while recording: grabs the current picture of the session. */
    var screenshot: (((Bitmap?) -> Unit) -> Unit)? = null

    private fun prefs(context: Context) = context.getSharedPreferences("bubble", Context.MODE_PRIVATE)

    fun hideWhileRecording(context: Context) = prefs(context).getBoolean("hide", false)

    fun setHideWhileRecording(context: Context, value: Boolean) =
        prefs(context).edit().putBoolean("hide", value).apply()
}

/** An overlay window placed in whole-screen coordinates. */
internal fun overlayParams(width: Int, height: Int, x: Int = 0, y: Int = 0) = WindowManager.LayoutParams(
    width, height, x, y,
    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
    PixelFormat.TRANSLUCENT,
).apply {
    gravity = Gravity.TOP or Gravity.START
    if (Build.VERSION.SDK_INT >= 28) {
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
    }
}

internal fun circle(color: Int) = GradientDrawable().apply {
    shape = GradientDrawable.OVAL
    setColor(color)
}

/**
 * The floating button. A tap opens a small round menu: before recording it offers record, tools,
 * home and settings; while recording it offers pause, stop, brush and tools. It rests half
 * hidden at the screen edge, and dragging it onto the cross closes it.
 */
class FloatingControlsService : Service() {
    private lateinit var wm: WindowManager
    private val main = Handler(Looper.getMainLooper())
    private var bubble: FrameLayout? = null
    private lateinit var face: ImageView
    private lateinit var time: TextView
    private lateinit var params: WindowManager.LayoutParams
    private var menu: FrameLayout? = null
    private var menuFor = ""
    private var closer: View? = null
    private var brush: BrushOverlay? = null
    private var tools: ToolsOverlay? = null
    private var toolsFor = ""
    private var screenshots: Screenshots? = null
    private var wasRecording = false
    private var onRight = true
    private var resting = false
    private var dragging = false
    private var starting = false
    private var shooting = false

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private val screenWidth get() = resources.displayMetrics.widthPixels
    private val screenHeight get() = resources.displayMetrics.heightPixels
    private val accent = Color.parseColor("#FF1677F0")

    private val rest = Runnable {
        if (menu == null && !dragging) {
            resting = true
            refresh()
        }
    }
    private val dismiss = Runnable { closeMenu() }
    private val ticker = object : Runnable {
        override fun run() {
            refresh()
            main.postDelayed(this, 400)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (bubble == null) {
            show()
            main.post(ticker)
            wake()
            FloatingState.active = true
        }
        return START_STICKY
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun show() {
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val size = dp(SIZE)
        params = overlayParams(size, size, screenWidth - size, screenHeight * 2 / 5)
        face = ImageView(this)
        time = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 11f
            gravity = Gravity.CENTER
        }
        val view = FrameLayout(this).apply {
            addView(face, FrameLayout.LayoutParams(size / 2, size / 2, Gravity.CENTER))
            addView(time, FrameLayout.LayoutParams(size, size))
        }
        val slop = ViewConfiguration.get(this).scaledTouchSlop
        var downX = 0f
        var downY = 0f
        var fromX = 0
        var fromY = 0
        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    fromX = params.x
                    fromY = params.y
                    dragging = false
                    main.removeCallbacks(rest)
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (!dragging && hypot(dx, dy) > slop) {
                        dragging = true
                        resting = false
                        closeMenu()
                        refresh()
                        if (!RecorderState.recording) showCloser()
                    }
                    if (dragging) {
                        params.x = fromX + dx.toInt()
                        params.y = (fromY + dy.toInt()).coerceIn(0, screenHeight - size)
                        wm.updateViewLayout(view, params)
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val drop = closer != null && abs(params.x + size / 2 - screenWidth / 2) < dp(56) &&
                        params.y + size / 2 > screenHeight - dp(170)
                    hideCloser()
                    if (drop) {
                        stopSelf()
                        return@setOnTouchListener true
                    }
                    if (dragging) {
                        onRight = params.x + size / 2 > screenWidth / 2
                        dragging = false
                        wake()
                    } else if (event.actionMasked == MotionEvent.ACTION_UP) {
                        openMenu()
                    }
                }
            }
            true
        }
        view.contentDescription = "Recorder button"
        wm.addView(view, params)
        bubble = view
        FloatingState.shot = { stage ->
            shooting = stage != ShotStage.DONE
            brush?.stage(stage)
            refresh()
        }
        FloatingState.beforeCapture = {
            starting = true
            closeMenu()
            resting = true
            refresh()
            main.postDelayed({ starting = false }, 1500)
        }
    }

    private fun wake() {
        resting = false
        main.removeCallbacks(rest)
        main.postDelayed(rest, 3000)
        refresh()
    }

    private fun refresh() {
        val view = bubble ?: return
        val recording = RecorderState.recording || starting
        // Drawings belong to the recording they were made in.
        if (wasRecording && !RecorderState.recording) closeBrush()
        wasRecording = RecorderState.recording
        if (menu != null && menuFor != menuKind()) closeMenu()
        if (tools != null && toolsFor != menuKind()) tools?.close()

        // Without permission for the notification the button is the only way to stop, so keep it.
        val noNotification = Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        val hidden = recording && FloatingState.hideWhileRecording(this) && !noNotification
        view.visibility = if (hidden || menu != null || tools != null) View.INVISIBLE else View.VISIBLE

        if (recording && !resting) {
            view.background = circle(Color.parseColor("#E6222426"))
            face.visibility = View.GONE
            time.visibility = View.VISIBLE
            time.text = DateUtils.formatElapsedTime(RecorderState.elapsedMs() / 1000)
        } else {
            view.background = circle(if (recording) Color.parseColor("#FF808489") else accent)
            face.visibility = View.VISIBLE
            time.visibility = View.GONE
            face.setImageResource(if (recording) R.drawable.ic_record else R.drawable.ic_video)
            face.setColorFilter(if (recording) Color.parseColor("#FFFF8A8A") else Color.WHITE)
        }
        // While recording the button is in the video, so it is mostly see-through: easy to find
        // by eye, faint in the footage.
        view.alpha = when {
            shooting -> 0f
            recording -> if (resting) RESTING_REC_ALPHA else REC_ALPHA
            resting -> 0.55f
            else -> 1f
        }
        if (!dragging) {
            val size = dp(SIZE)
            val tuck = if (resting) size / 2 else 0
            val x = if (onRight) screenWidth - size + tuck else -tuck
            val y = params.y.coerceIn(0, screenHeight - size)
            if (x != params.x || y != params.y) {
                params.x = x
                params.y = y
                wm.updateViewLayout(view, params)
            }
        }
    }

    private fun menuKind() = if (RecorderState.recording) "rec ${RecorderState.paused}" else "idle"

    private class Item(val icon: Int, val label: String, val tint: Int, val action: () -> Unit)

    private fun items(): List<Item> {
        val orange = Color.parseColor("#FF1677F0")
        val red = Color.parseColor("#FFE5343F")
        if (RecorderState.recording) {
            val paused = RecorderState.paused
            return listOf(
                Item(if (paused) R.drawable.ic_play else R.drawable.ic_pause, if (paused) "Resume" else "Pause", red) {
                    send(if (paused) RecorderService.RESUME else RecorderService.PAUSE)
                },
                Item(R.drawable.ic_stop, "Stop", red) { send(RecorderService.STOP) },
                Item(R.drawable.ic_brush, "Brush", orange) { openBrush() },
                Item(R.drawable.ic_menu_tools, "Tools", orange) { openTools() },
            )
        }
        return listOf(
            Item(R.drawable.ic_record, "Record", red) {
                if (RecorderState.waiting) {
                    send(RecorderService.NOW)
                } else if (RecorderState.saving) {
                    Toast.makeText(this, tr("Still saving the last recording, try again in a moment"), Toast.LENGTH_SHORT).show()
                } else {
                    openScreen(CapturePromptActivity.intent(this, screenshot = false))
                }
            },
            Item(R.drawable.ic_menu_tools, "Tools", orange) { openTools() },
            Item(R.drawable.ic_home, "Home", orange) { openApp(0) },
            Item(R.drawable.ic_settings, "Settings", orange) { openApp(4) },
        )
    }

    private fun send(action: String) {
        startService(RecorderService.intent(this, action))
    }

    private fun openApp(tab: Int) {
        openScreen(
            Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN, tab)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        )
    }

    /** Four round buttons on an arc around a cross, on the side away from the screen edge. */
    private fun openMenu() {
        closeMenu()
        val recording = RecorderState.recording
        val radius = dp(68)
        val item = dp(46)
        val cx = if (onRight) screenWidth - dp(34) else dp(34)
        val cy = (params.y + dp(SIZE) / 2).coerceIn(radius + item, screenHeight - radius - item)
        val side = if (onRight) -1 else 1
        val layer = FrameLayout(this)
        if (recording) layer.alpha = 0.7f
        if (!recording) layer.setBackgroundColor(Color.parseColor("#80000000"))
        layer.setOnClickListener { closeMenu() }

        fun place(view: View, x: Int, y: Int) = layer.addView(
            view,
            FrameLayout.LayoutParams(item, item).apply {
                leftMargin = x - item / 2
                topMargin = y - item / 2
            },
        )

        val centre = TextView(this).apply {
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            textSize = if (recording) 11f else 20f
            text = if (recording) DateUtils.formatElapsedTime(RecorderState.elapsedMs() / 1000) else "\u2715"
            if (recording) background = circle(Color.parseColor("#E6222426"))
            contentDescription = "Close menu"
            setOnClickListener { closeMenu() }
        }
        place(centre, cx, cy)
        val spots = listOf(0.0 to -1.0, 0.87 to -0.5, 0.87 to 0.5, 0.0 to 1.0)
        items().zip(spots).forEach { (entry, spot) ->
            val button = ImageView(this).apply {
                setImageResource(entry.icon)
                setColorFilter(entry.tint)
                setPadding(item / 4, item / 4, item / 4, item / 4)
                background = circle(Color.WHITE)
                elevation = dp(4).toFloat()
                contentDescription = tr(entry.label)
                setOnClickListener {
                    // Act first: Android 15 and later only let an app open a screen from the
                    // background while one of its windows is still showing.
                    entry.action()
                    closeMenu()
                }
            }
            place(button, cx + side * (spot.first * radius).toInt(), cy + (spot.second * radius).toInt())
        }
        menu = layer
        menuFor = menuKind()
        wm.addView(layer, overlayParams(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT))
        main.removeCallbacks(rest)
        main.postDelayed(dismiss, 5000)
        refresh()
    }

    private fun closeMenu() {
        val open = menu ?: return
        menu = null
        main.removeCallbacks(dismiss)
        runCatching { wm.removeViewImmediate(open) }
        wake()
    }

    private fun showCloser() {
        if (closer != null) return
        val size = dp(56)
        val view = TextView(this).apply {
            text = "\u2715"
            textSize = 22f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = circle(Color.parseColor("#CC222426"))
        }
        wm.addView(view, overlayParams(size, size, (screenWidth - size) / 2, screenHeight - dp(150)))
        closer = view
    }

    private fun hideCloser() {
        closer?.let { runCatching { wm.removeView(it) } }
        closer = null
    }

    private fun openBrush() {
        if (brush == null) {
            brush = BrushOverlay(this, wm, bubbleVisible = { show ->
                shooting = !show
                refresh()
            }) {
                brush = null
            }
        }
    }

    private fun closeBrush() {
        brush?.close()
    }

    private fun openTools() {
        tools?.close()
        toolsFor = menuKind()
        tools = ToolsOverlay(
            this, wm, darkLook(),
            onScreenshot = {
                val shots = screenshots ?: Screenshots(this, wm).also { screenshots = it }
                shots.take { show ->
                    shooting = !show
                    refresh()
                }
            },
            onBrush = { openBrush() },
            onOpenApp = { openApp(it) },
        ) {
            tools = null
            refresh()
        }
        refresh()
    }

    /** The same light or dark choice as the app. */
    private fun darkLook(): Boolean {
        val night = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        return when (getSharedPreferences("theme", MODE_PRIVATE).getString("mode", null)) {
            "DARK" -> true
            "LIGHT" -> false
            else -> night
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        closeMenu()
        tools?.close()
        brush?.rotated()
        refresh()
    }

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        FloatingState.beforeCapture = null
        FloatingState.shot = null
        closeBrush()
        tools?.close()
        screenshots?.close()
        closeMenu()
        hideCloser()
        bubble?.let { runCatching { wm.removeView(it) } }
        bubble = null
        FloatingState.active = false
        super.onDestroy()
    }

    companion object {
        private const val ACTION_STOP = "stop_floating"
        private const val SIZE = 52
        private const val REC_ALPHA = 0.35f
        private const val RESTING_REC_ALPHA = 0.3f

        fun start(context: Context) {
            context.startService(Intent(context, FloatingControlsService::class.java))
        }

        fun stop(context: Context) {
            context.startService(Intent(context, FloatingControlsService::class.java).setAction(ACTION_STOP))
        }
    }
}
