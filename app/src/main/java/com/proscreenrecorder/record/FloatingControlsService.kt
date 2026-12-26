package com.proscreenrecorder.record

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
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
import kotlin.math.abs

object FloatingState {
    var active by mutableStateOf(false)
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

    private fun refresh() {
        when {
            RecorderState.saving -> {
                primaryBtn.text = "Saving…"
                primaryBtn.setTextColor(Color.parseColor("#FF22D3EE"))
                secondaryBtn.visibility = View.GONE
            }
            RecorderState.recording -> {
                val time = DateUtils.formatElapsedTime(RecorderState.elapsedMs() / 1000)
                primaryBtn.text = if (RecorderState.paused) "▶ $time" else "⏸ $time"
                primaryBtn.setTextColor(Color.parseColor("#FF22D3EE"))
                secondaryBtn.text = "⏹ Stop"
                secondaryBtn.setTextColor(Color.parseColor("#FFE5484D"))
                secondaryBtn.visibility = View.VISIBLE
            }
            RecorderState.waiting -> {
                primaryBtn.text = "● Start"
                primaryBtn.setTextColor(Color.parseColor("#FF22D3EE"))
                secondaryBtn.text = "✕"
                secondaryBtn.setTextColor(Color.parseColor("#FF94A3B8"))
                secondaryBtn.visibility = View.VISIBLE
            }
            else -> {
                primaryBtn.text = "● REC"
                primaryBtn.setTextColor(Color.parseColor("#FFE5484D"))
                secondaryBtn.text = "✕"
                secondaryBtn.setTextColor(Color.parseColor("#FF94A3B8"))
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
