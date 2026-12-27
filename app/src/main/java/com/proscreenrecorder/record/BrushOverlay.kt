package com.proscreenrecorder.record

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.Point
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import com.proscreenrecorder.R
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

private enum class Tool(val icon: Int, val label: String) {
    PEN(R.drawable.ic_pen, "Pen"),
    LASER(R.drawable.ic_laser, "Fading pen"),
    RECT(R.drawable.ic_rect, "Rectangle"),
    OVAL(R.drawable.ic_oval, "Circle"),
    ARROW(R.drawable.ic_arrow, "Arrow"),
    MOSAIC(R.drawable.ic_mosaic, "Mosaic"),
    ERASER(R.drawable.ic_eraser, "Eraser"),
}

private class Mark(val tool: Tool, val color: Int, val width: Float, val x: Float, val y: Float) {
    var endX = x
    var endY = y
    var finishedAt = 0L
    val path = Path().apply { moveTo(x, y) }
}

/** The see-through sheet that is drawn on. */
@SuppressLint("ViewConstructor")
private class Sheet(context: Context, private val changed: () -> Unit) : View(context) {
    val marks = mutableListOf<Mark>()
    var tool = Tool.PEN
    var color = Color.parseColor("#FFE05240")
    var width = 4f * resources.displayMetrics.density
    private var current: Mark? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    private val checker = BitmapShader(
        Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888).apply {
            setPixel(0, 0, Color.DKGRAY)
            setPixel(1, 1, Color.DKGRAY)
            setPixel(0, 1, Color.LTGRAY)
            setPixel(1, 0, Color.LTGRAY)
        },
        Shader.TileMode.REPEAT, Shader.TileMode.REPEAT,
    ).apply {
        val cell = 6f * resources.displayMetrics.density
        setLocalMatrix(android.graphics.Matrix().apply { setScale(cell, cell) })
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                current = Mark(tool, color, width, event.x, event.y).also { marks.add(it) }
                changed()
            }
            MotionEvent.ACTION_MOVE -> current?.let {
                it.path.quadTo(it.endX, it.endY, (it.endX + event.x) / 2, (it.endY + event.y) / 2)
                it.endX = event.x
                it.endY = event.y
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                current?.let {
                    it.path.lineTo(event.x, event.y)
                    it.endX = event.x
                    it.endY = event.y
                    it.finishedAt = SystemClock.uptimeMillis()
                }
                current = null
            }
        }
        invalidate()
        return true
    }

    override fun onDraw(canvas: Canvas) {
        // Its own layer, so the eraser removes drawings and not the screen behind them.
        val layer = canvas.saveLayer(null, null)
        val now = SystemClock.uptimeMillis()
        val gone = marks.removeAll { it.tool == Tool.LASER && it.finishedAt != 0L && now - it.finishedAt > FADE_MS }
        marks.forEach { draw(canvas, it, now) }
        canvas.restoreToCount(layer)
        if (gone) changed()
        if (marks.any { it.tool == Tool.LASER }) postInvalidateOnAnimation()
    }

    private fun draw(canvas: Canvas, m: Mark, now: Long) {
        paint.reset()
        paint.isAntiAlias = true
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND
        paint.strokeWidth = m.width
        paint.color = m.color
        when (m.tool) {
            Tool.PEN -> canvas.drawPath(m.path, paint)
            Tool.LASER -> {
                if (m.finishedAt != 0L) paint.alpha = (255 * (1f - (now - m.finishedAt) / FADE_MS.toFloat())).toInt().coerceIn(0, 255)
                canvas.drawPath(m.path, paint)
            }
            Tool.MOSAIC -> {
                paint.shader = checker
                paint.color = Color.BLACK
                paint.strokeWidth = m.width * 5
                paint.strokeCap = Paint.Cap.SQUARE
                canvas.drawPath(m.path, paint)
            }
            Tool.ERASER -> {
                paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
                paint.strokeWidth = m.width * 6
                canvas.drawPath(m.path, paint)
            }
            Tool.RECT -> canvas.drawRect(box(m), paint)
            Tool.OVAL -> canvas.drawOval(box(m), paint)
            Tool.ARROW -> {
                canvas.drawLine(m.x, m.y, m.endX, m.endY, paint)
                val angle = atan2(m.endY - m.y, m.endX - m.x)
                val head = m.width * 4
                val tip = Path().apply {
                    moveTo(m.endX, m.endY)
                    lineTo(m.endX - head * cos(angle - 0.45f), m.endY - head * sin(angle - 0.45f))
                    lineTo(m.endX - head * cos(angle + 0.45f), m.endY - head * sin(angle + 0.45f))
                    close()
                }
                paint.style = Paint.Style.FILL_AND_STROKE
                canvas.drawPath(tip, paint)
            }
        }
    }

    private fun box(m: Mark) = RectF(minOf(m.x, m.endX), minOf(m.y, m.endY), maxOf(m.x, m.endX), maxOf(m.y, m.endY))

    private companion object {
        const val FADE_MS = 1500L
    }
}

/**
 * Drawing on top of whatever is on screen, with a small movable tool panel. In a full-screen
 * recording the drawings and the panel are part of the video.
 */
class BrushOverlay(
    private val context: Context,
    private val wm: WindowManager,
    private val bubbleVisible: (Boolean) -> Unit,
    private val closed: () -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())
    private val density = context.resources.displayMetrics.density
    private fun dp(v: Int) = (v * density).toInt()
    private val screenWidth get() = fullScreen(context, wm).width
    private val screenHeight get() = fullScreen(context, wm).height
    private val dark = Color.parseColor("#F21C1E1F")

    private val sheet = Sheet(context) { main.post { mark() } }
    private val toolButtons = mutableMapOf<Tool, View>()
    private lateinit var undo: View
    private lateinit var palette: ImageView
    private val panel: DragFrame
    private val panelParams: WindowManager.LayoutParams
    private var colors: View? = null
    private val screenshots = Screenshots(context, wm)
    private var open = true

    init {
        wm.addView(sheet, overlayParams(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT))
        panel = buildPanel()
        val width = dp(PANEL_WIDTH)
        val at = panelAt ?: Point((screenWidth - width) / 2, screenHeight * 18 / 100)
        panelParams = overlayParams(
            width, WindowManager.LayoutParams.WRAP_CONTENT,
            at.x.coerceIn(0, maxOf(0, screenWidth - width)), at.y.coerceIn(0, maxOf(0, screenHeight - dp(130))),
        )
        wm.addView(panel, panelParams)
        mark()
    }

    private fun round(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    private fun button(icon: Int, label: String, size: Int = 44, action: () -> Unit) = ImageView(context).apply {
        setImageResource(icon)
        setColorFilter(Color.WHITE)
        setPadding(dp(10), dp(10), dp(10), dp(10))
        contentDescription = label
        layoutParams = LinearLayout.LayoutParams(dp(size), dp(size))
        setOnClickListener { action() }
    }

    private fun buildPanel(): DragFrame {
        val rows = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = round(dark, 18)
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        fun row(vararg views: View) = rows.addView(LinearLayout(context).apply { views.forEach { addView(it) } })
        fun tool(t: Tool) = button(t.icon, t.label) {
            sheet.tool = t
            mark()
        }.also { toolButtons[t] = it }
        undo = button(R.drawable.ic_undo, "Undo") {
            sheet.marks.removeLastOrNull()
            sheet.invalidate()
            mark()
        }
        row(tool(Tool.PEN), tool(Tool.LASER), tool(Tool.RECT), tool(Tool.OVAL), tool(Tool.ARROW))
        row(
            tool(Tool.MOSAIC),
            button(R.drawable.ic_shot, "Screenshot") { screenshot() },
            button(R.drawable.ic_palette, "Colour") { toggleColors() }.also { palette = it },
            tool(Tool.ERASER),
            undo,
        )
        val close = TextView(context).apply {
            text = "\u2715"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            textSize = 12f
            background = circle(Color.parseColor("#FF666666"))
            contentDescription = "Close brush"
            setOnClickListener { close() }
        }
        // Dragging anywhere on the panel moves it; it stays where it is dropped.
        val whole = DragFrame(context, wm) { x, y -> panelAt = Point(x, y) }
        whole.addView(rows, FrameLayout.LayoutParams(dp(236), FrameLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(14) })
        whole.addView(close, FrameLayout.LayoutParams(dp(26), dp(26), Gravity.TOP or Gravity.END))
        return whole
    }

    /** Highlights the chosen tool and greys out Undo when there is nothing to undo. */
    private fun mark() {
        toolButtons.forEach { (tool, view) ->
            view.background = if (tool == sheet.tool) circle(Color.parseColor("#33FFFFFF")) else null
        }
        undo.alpha = if (sheet.marks.isEmpty()) 0.35f else 1f
        // The colour button shows the colour in use.
        palette.clearColorFilter()
        palette.setImageDrawable(circle(sheet.color).apply {
            setStroke(dp(2), Color.WHITE)
            setSize(dp(24), dp(24))
        })
    }

    private fun toggleColors() {
        if (colors != null) {
            closeColors()
            return
        }
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = round(dark, 18)
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        val grid = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        val swatches = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        fun choose(color: Int, view: View) {
            sheet.color = color
            mark()
            for (i in 0 until swatches.childCount) swatches.getChildAt(i).scaleX = 1f
            for (i in 0 until swatches.childCount) swatches.getChildAt(i).scaleY = 1f
            view.scaleX = 1.2f
            view.scaleY = 1.2f
        }
        listOf("#FFFFFF", "#000000", "#E05240", "#F5C542", "#6AAE5C", "#4AA8F0", "#8B6BF5").forEach { hex ->
            val color = Color.parseColor(hex)
            val dot = View(context).apply {
                background = circle(color).apply { setStroke(dp(1), Color.GRAY) }
                contentDescription = "Colour $hex"
                setOnClickListener { choose(color, this) }
            }
            swatches.addView(dot, LinearLayout.LayoutParams(dp(20), dp(20)).apply { marginEnd = dp(5) })
            if (color == sheet.color) {
                dot.scaleX = 1.2f
                dot.scaleY = 1.2f
            }
        }
        val wheel = View(context).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.RED, Color.YELLOW, Color.GREEN, Color.CYAN, Color.BLUE, Color.MAGENTA),
            ).apply { shape = GradientDrawable.OVAL }
            contentDescription = "More colours"
            setOnClickListener { grid.visibility = if (grid.visibility == View.GONE) View.VISIBLE else View.GONE }
        }
        swatches.addView(wheel, LinearLayout.LayoutParams(dp(20), dp(20)).apply { marginEnd = dp(5) })
        swatches.addView(button(R.drawable.ic_check, "Done", 28) { closeColors() }.apply { setPadding(dp(4), dp(4), dp(4), dp(4)) })

        // Greys on the left, then nine hues from dark to pale.
        val hues = floatArrayOf(350f, 15f, 45f, 95f, 175f, 210f, 240f, 265f, 325f)
        val shades = listOf(1f to 0.35f, 1f to 0.6f, 0.9f to 0.9f, 0.7f to 1f, 0.45f to 1f, 0.2f to 1f)
        shades.forEachIndexed { row, (saturation, value) ->
            val line = LinearLayout(context)
            val grey = Color.HSVToColor(floatArrayOf(0f, 0f, row / 5f))
            (listOf(grey) + hues.map { Color.HSVToColor(floatArrayOf(it, saturation, value)) }).forEach { color ->
                val cell = View(context).apply {
                    setBackgroundColor(color)
                    setOnClickListener {
                        sheet.color = color
                        mark()
                    }
                }
                line.addView(cell, LinearLayout.LayoutParams(0, dp(22), 1f))
            }
            grid.addView(line)
        }

        val thickness = SeekBar(context).apply {
            max = 100
            progress = (((sheet.width / density) - 2) / 14 * 100).toInt().coerceIn(0, 100)
            contentDescription = "Thickness"
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                    sheet.width = (2 + value * 14 / 100f) * density
                }
                override fun onStartTrackingTouch(bar: SeekBar) = Unit
                override fun onStopTrackingTouch(bar: SeekBar) = Unit
            })
        }
        box.addView(swatches)
        box.addView(grid, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) })
        box.addView(thickness, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(40)))
        val width = minOf(dp(330), screenWidth - dp(16))
        val frame = DragFrame(
            context, wm,
            exempt = { event -> Rect().also { thickness.getHitRect(it) }.contains(event.x.toInt(), event.y.toInt()) },
        ) { x, y -> colorsAt = Point(x, y) }
        frame.addView(box)
        box.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        val at = colorsAt ?: Point((screenWidth - width) / 2, screenHeight - box.measuredHeight - dp(56))
        wm.addView(
            frame,
            overlayParams(
                width, WindowManager.LayoutParams.WRAP_CONTENT,
                at.x.coerceIn(0, maxOf(0, screenWidth - width)),
                at.y.coerceIn(0, maxOf(0, screenHeight - box.measuredHeight)),
            ),
        )
        // Opening the full palette makes the box taller; keep all of it on screen.
        frame.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            val params = frame.layoutParams as WindowManager.LayoutParams
            if (params.y + frame.height > screenHeight) frame.post { if (frame.isAttachedToWindow) frame.move(params.x, params.y) }
        }
        colors = frame
    }

    private fun closeColors() {
        colors?.let { runCatching { wm.removeView(it) } }
        colors = null
    }

    /** Saves what the recording currently sees, without the tool panel. */
    private fun screenshot() {
        closeColors()
        screenshots.take { show ->
            if (open) panel.visibility = if (show) View.VISIBLE else View.INVISIBLE
            bubbleVisible(show)
        }
    }

    /** Gets out of the way of Android's permission window, then shows only the drawing. */
    fun stage(stage: ShotStage) {
        if (!open) return
        if (stage == ShotStage.ASKING) closeColors()
        sheet.visibility = if (stage == ShotStage.ASKING) View.INVISIBLE else View.VISIBLE
        panel.visibility = if (stage == ShotStage.DONE) View.VISIBLE else View.INVISIBLE
    }

    fun rotated() {
        closeColors()
        panelAt = null
        colorsAt = null
        panelParams.x = maxOf(0, (screenWidth - dp(PANEL_WIDTH)) / 2)
        panelParams.y = screenHeight * 18 / 100
        if (open) wm.updateViewLayout(panel, panelParams)
    }

    fun close() {
        if (!open) return
        open = false
        closeColors()
        screenshots.close()
        runCatching { wm.removeView(panel) }
        runCatching { wm.removeView(sheet) }
        closed()
    }

    private companion object {
        const val PANEL_WIDTH = 248

        // Where the owner left the panels, remembered while the floating button runs.
        private var panelAt: Point? = null
        private var colorsAt: Point? = null
    }
}
