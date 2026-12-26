package com.proscreenrecorder.record

import android.Manifest
import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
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
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.proscreenrecorder.CapturePromptActivity
import com.proscreenrecorder.R
import kotlin.math.abs

object FloatingState {
    var active by mutableStateOf(false)

    /** Lets the bubble get out of the picture just before the first frame is captured. */
    var beforeCapture: (() -> Unit)? = null

    fun faintWhileRecording(context: Context) =
        context.getSharedPreferences("bubble", Context.MODE_PRIVATE).getBoolean("faint", false)

    fun setFaintWhileRecording(context: Context, value: Boolean) =
        context.getSharedPreferences("bubble", Context.MODE_PRIVATE).edit().putBoolean("faint", value).apply()
}

/**
 * Draggable overlay pill so the user can start, pause, or stop recording directly inside a game
 * or vertical app, locking the video to that screen's exact orientation.
 */
class FloatingControlsService : Service() {
    private lateinit var wm: WindowManager
    private lateinit var params: WindowManager.LayoutParams
    private var root: LinearLayout? = null
    private lateinit var primaryBtn: TextView
    private lateinit var secondaryBtn: TextView
    private var iconPx = 0
    private val main = Handler(Looper.getMainLooper())

    private val ticker = object : Runnable {
        override fun run() {
            refresh()
            main.postDelayed(this, 400)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        wm = getSystemService(WindowManager::class.java)
        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()
        iconPx = dp(18)

        val pillBg = GradientDrawable().apply {
            setColor(Color.parseColor("#E60B1222"))
            cornerRadius = dp(24).toFloat()
            setStroke(dp(1), Color.parseColor("#FF22D3EE"))
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = pillBg
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }

        primaryBtn = TextView(this).apply {
            textSize = 13f
            setTextColor(Color.WHITE)
            setPadding(dp(8), dp(4), dp(8), dp(4))
            setOnClickListener { onPrimaryClick() }
        }
        secondaryBtn = TextView(this).apply {
            textSize = 13f
            setTextColor(Color.parseColor("#FF94A3B8"))
            setPadding(dp(8), dp(4), dp(6), dp(4))
            setOnClickListener { onSecondaryClick() }
        }
        container.addView(primaryBtn)
        container.addView(secondaryBtn)

        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(16)
            y = dp(140)
        }

        attachDrag(container)
        wm.addView(container, params)
        root = container
        FloatingState.beforeCapture = { applyVisibility(starting = true) }
        FloatingState.active = true
        main.post(ticker)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDrag(view: View) {
        val slop = (8 * resources.displayMetrics.density).toInt()
        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        var dragging = false
        val listener = View.OnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    dragging = false
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > slop || abs(dy) > slop) dragging = true
                    if (dragging) {
                        params.x = startX + dx
                        params.y = startY + dy
                        root?.let { wm.updateViewLayout(it, params) }
                    }
                    dragging
                }
                MotionEvent.ACTION_UP -> dragging
                else -> false
            }
        }
        view.setOnTouchListener(listener)
        primaryBtn.setOnTouchListener { v, e -> if (listener.onTouch(v, e)) true else false }
        secondaryBtn.setOnTouchListener { v, e -> if (listener.onTouch(v, e)) true else false }
    }

    private fun TextView.show(icon: Int, tint: Int, label: String, description: String) {
        text = label
        setTextColor(tint)
        contentDescription = description
        val drawable = getDrawable(icon)?.mutate()?.apply {
            setTint(tint)
            setBounds(0, 0, iconPx, iconPx)
        }
        setCompoundDrawables(drawable, null, null, null)
        compoundDrawablePadding = if (label.isEmpty()) 0 else iconPx / 3
    }

    /**
     * Anything drawn on the screen is part of a full-screen recording, so the bubble goes away
     * while recording. The owner can instead keep it faint; the notification always has controls,
     * and without permission to show it the bubble stays faint so there is still a way to stop.
     */
    private fun applyVisibility(starting: Boolean = false) {
        val view = root ?: return
        val capturing = starting || RecorderState.recording
        val noNotification = Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        val faint = FloatingState.faintWhileRecording(this) || noNotification
        view.visibility = if (capturing && !faint) View.GONE else View.VISIBLE
        view.alpha = if (capturing) 0.35f else 1f
    }

    private fun refresh() {
        applyVisibility()
        val cyan = Color.parseColor("#FF22D3EE")
        val red = Color.parseColor("#FFE5484D")
        val grey = Color.parseColor("#FF94A3B8")
        when {
            RecorderState.saving -> {
                primaryBtn.show(R.drawable.ic_check, cyan, "Saving", "Saving")
                secondaryBtn.visibility = View.GONE
            }
            RecorderState.recording -> {
                val time = DateUtils.formatElapsedTime(RecorderState.elapsedMs() / 1000)
                if (RecorderState.paused) {
                    primaryBtn.show(R.drawable.ic_play, cyan, time, "Resume recording")
                } else {
                    primaryBtn.show(R.drawable.ic_pause, cyan, time, "Pause recording")
                }
                secondaryBtn.show(R.drawable.ic_stop, red, "", "Stop recording")
                secondaryBtn.visibility = View.VISIBLE
            }
            else -> {
                val waiting = RecorderState.waiting
                primaryBtn.show(R.drawable.ic_record, if (waiting) cyan else red, if (waiting) "Start" else "REC", "Start recording")
                secondaryBtn.show(R.drawable.ic_close, grey, "", "Close bubble")
                secondaryBtn.visibility = View.VISIBLE
            }
        }
    }

    private fun onPrimaryClick() {
        when {
            RecorderState.saving -> Unit
            RecorderState.recording -> {
                val action = if (RecorderState.paused) RecorderService.RESUME else RecorderService.PAUSE
                startService(RecorderService.intent(this, action))
            }
            RecorderState.waiting -> startService(RecorderService.intent(this, RecorderService.NOW))
            else -> startActivity(
                Intent(this, CapturePromptActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    private fun onSecondaryClick() {
        when {
            RecorderState.recording || RecorderState.waiting ->
                startService(RecorderService.intent(this, RecorderService.STOP))
            else -> stopSelf()
        }
    }

    override fun onDestroy() {
        main.removeCallbacks(ticker)
        FloatingState.beforeCapture = null
        root?.let { runCatching { wm.removeView(it) } }
        root = null
        FloatingState.active = false
        super.onDestroy()
    }

    companion object {
        fun start(context: Context) {
            context.startService(Intent(context, FloatingControlsService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FloatingControlsService::class.java))
        }
    }
}
