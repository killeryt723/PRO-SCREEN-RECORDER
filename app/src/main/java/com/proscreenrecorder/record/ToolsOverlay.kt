package com.proscreenrecorder.record

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.proscreenrecorder.R

/**
 * The tools sheet shown over whatever is on screen: quick actions and the recording settings,
 * without opening the app. In a full-screen recording it is part of the video while open.
 */
@SuppressLint("ViewConstructor")
internal class ToolsOverlay(
    private val context: Context,
    private val wm: WindowManager,
    private val dark: Boolean,
    private val onScreenshot: () -> Unit,
    private val onBrush: () -> Unit,
    private val onOpenApp: (Int) -> Unit,
    private val closed: () -> Unit,
) {
    private fun dp(v: Int) = context.dpi(v)
    private val back = Color.parseColor(if (dark) "#FF1B1B1D" else "#FFF1F2F5")
    private val card = Color.parseColor(if (dark) "#FF2A2B2E" else "#FFFFFFFF")
    private val ink = Color.parseColor(if (dark) "#FFF1F2F4" else "#FF17181C")
    private val soft = Color.parseColor(if (dark) "#FFA6A9B0" else "#FF6B7078")
    private val accent = Color.parseColor("#FF1677F0")

    private val settings = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private var expanded: String? = null
    private var open = true
    private val root = FrameLayout(context)

    init {
        root.setBackgroundColor(Color.parseColor("#80000000"))
        root.setOnClickListener { close() }
        val sheet = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(context, back, 24)
            setPadding(dp(16), dp(12), dp(16), dp(20))
            isClickable = true
        }
        val header = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        header.addView(label("Tools", 20f, ink, bold = true), LinearLayout.LayoutParams(0, dp(40), 1f))
        header.addView(
            label("\u2715", 18f, soft).apply {
                gravity = Gravity.CENTER
                contentDescription = "Close tools"
                setOnClickListener { close() }
            },
            LinearLayout.LayoutParams(dp(40), dp(40)),
        )
        sheet.addView(header)
        val grid = LinearLayout(context)
        action(grid, R.drawable.ic_shot, "Screenshot", RecorderState.recording) { close(); onScreenshot() }
        action(grid, R.drawable.ic_brush, "Brush") { close(); onBrush() }
        action(grid, R.drawable.ic_videos, "Videos") { close(); onOpenApp(1) }
        action(grid, R.drawable.ic_phone, "Device") { close(); onOpenApp(3) }
        sheet.addView(grid, spaced())
        settings.background = rounded(context, card, 16)
        settings.setPadding(dp(14), dp(8), dp(14), dp(8))
        sheet.addView(settings, spaced())
        fill()
        val scroll = ScrollView(context).apply { addView(sheet) }
        val width = minOf(dp(460), fullScreen(context, wm).width - dp(12))
        root.addView(
            scroll,
            FrameLayout.LayoutParams(width, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL),
        )
        // Stays between the system bars, so nothing hides under the navigation buttons.
        wm.addView(
            root,
            WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT,
            ),
        )
    }

    private fun spaced() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT,
    ).apply { topMargin = dp(10) }

    private fun label(value: String, size: Float, color: Int, bold: Boolean = false) = TextView(context).apply {
        text = value
        textSize = size
        setTextColor(color)
        gravity = Gravity.CENTER_VERTICAL
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    /** [usable] false greys the button; tapping it then explains why it cannot act yet. */
    private fun action(grid: LinearLayout, icon: Int, name: String, usable: Boolean = true, run: () -> Unit) {
        val shade = if (usable) ink else Color.argb(90, Color.red(soft), Color.green(soft), Color.blue(soft))
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            contentDescription = name
            setOnClickListener { run() }
        }
        val image = ImageView(context).apply {
            setImageResource(icon)
            setColorFilter(shade)
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(card) }
        }
        column.addView(image, LinearLayout.LayoutParams(dp(54), dp(54)))
        column.addView(
            label(name, 11f, if (usable) soft else shade).apply {
                gravity = Gravity.CENTER
                maxLines = 1
                setPadding(0, dp(4), 0, 0)
            },
        )
        grid.addView(column, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
    }

    private fun save(config: RecordConfig) {
        config.save(context)
        FloatingState.configChanged()
        expanded = null
        fill()
    }

    private fun fill() {
        val config = RecordConfig.load(context)
        settings.removeAllViews()
        choice("Audio", config.audio.label, AudioMode.entries.map { mode -> mode.label to config.copy(audio = mode) })
        choice(
            "Video", "${config.shortSide}p \u00b7 ${config.fps} FPS",
            listOf(720, 1080, 1440).flatMap { side ->
                listOf(30, 60).map { fps -> "${side}p \u00b7 $fps FPS" to config.copy(shortSide = side, fps = fps) }
            },
        )
        choice("Video shape", config.orientation.label, Orientation.entries.map { shape -> shape.label to config.copy(orientation = shape) })
        val hide = FloatingState.hideWhileRecording(context)
        row("Hide button while recording", if (hide) "On" else "Off", if (hide) accent else soft) {
            FloatingState.setHideWhileRecording(context, !hide)
            FloatingState.configChanged()
            fill()
        }
        row("All settings", "\u203a", soft) { close(); onOpenApp(4) }
    }

    private fun row(name: String, value: String, valueColor: Int, run: () -> Unit) {
        val line = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            setOnClickListener { run() }
        }
        line.addView(label(name, 14f, ink), LinearLayout.LayoutParams(0, dp(44), 1f))
        line.addView(label(value, 13f, valueColor, bold = true))
        settings.addView(line)
    }

    /** A setting that opens its choices underneath. It cannot change in the middle of a recording. */
    private fun choice(name: String, value: String, options: List<Pair<String, RecordConfig>>) {
        row(name, "$value  ${if (expanded == name) "\u25b4" else "\u25be"}", soft) {
            if (RecorderState.recording) {
                Toast.makeText(context, "Stop recording to change this", Toast.LENGTH_SHORT).show()
            } else {
                expanded = if (expanded == name) null else name
                fill()
            }
        }
        if (expanded != name) return
        options.forEach { (text, config) ->
            settings.addView(
                label(text, 14f, if (text == value) accent else ink, bold = text == value).apply {
                    setPadding(dp(14), 0, 0, 0)
                    setOnClickListener { save(config) }
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(38)),
            )
        }
    }

    fun close() {
        if (!open) return
        open = false
        runCatching { wm.removeViewImmediate(root) }
        closed()
    }
}
