package com.proscreenrecorder.ui

import android.graphics.Matrix
import android.graphics.SweepGradient
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

// Shared by the app and the admin app, so the admin's preview draws exactly what users will see.

/** Moving decoration of a theme. */
enum class Effect { NONE, SOFT_NEON, SOFT_BW }

enum class Pattern { HEX, RINGS, GRID, WAVES, TRIANGLES, DOTS, NONE }

/** How the light on the edge of a raised card moves. */
enum class LightMotion(val label: String) {
    NONE("Koi nahi"), TRAVEL("Ghoomti light"), DOUBLE("Do lights"), BREATHE("Saans (glow)"), RAINBOW("Rainbow")
}

/** A complete visual identity: background, pattern, surfaces, shape and glow. */
data class Preset(
    val id: String,
    val label: String,
    val dark: Boolean,
    val backgroundTop: Color,
    val backgroundBottom: Color,
    val surface: Color,
    val primary: Color,
    val secondary: Color,
    val text: Color,
    val muted: Color,
    val onPrimary: Color,
    val pattern: Pattern,
    val shape: Shape,
    val glow: Int,
    val effect: Effect = Effect.NONE,
    /** No gradients, glows, patterns or outlines at all. */
    val plain: Boolean = false,
    val motion: LightMotion = LightMotion.TRAVEL,
    val speed: Float = 1f,
    /** How far raised cards stand out from the page. */
    val depth: Float = 6f,
    val light2: Color = Color(0xFF4A6CF7),
    /** The theme's own dark colours; without them dark mode is the plain dark look. */
    val night: Preset? = null,
)

enum class ThemeMode(val label: String) { SYSTEM("System"), DARK("Dark"), LIGHT("Light") }

/** The one dark look of themes that have no dark colours of their own. */
val PlainDark = Preset(
    "dark", "Dark", true, Color(0xFF121212), Color(0xFF121212), Color(0xFF1E1E1E),
    Color(0xFF8AB4F8), Color(0xFF8AB4F8), Color(0xFFE8EAED), Color(0xFF9AA0A6), Color(0xFF10151F),
    Pattern.NONE, RoundedCornerShape(16.dp), 0, plain = true,
)

private val SoftBlack = Preset(
    "softbw", "Soft Black & White", true, Color(0xFF161618), Color(0xFF161618), Color(0xFF1C1C1F),
    Color(0xFF0A84FF), Color(0xFF00C8FF), Color(0xFFF2F2F2), Color(0xFF9A9AA0), Color.White,
    Pattern.NONE, RoundedCornerShape(24.dp), 0, Effect.SOFT_BW, plain = true,
)

/** Soft black and white: raised keys on a flat page, a blue light running round the cards. */
val SoftWhite = SoftBlack.copy(
    dark = false, backgroundTop = Color(0xFFEDECE8), backgroundBottom = Color(0xFFEDECE8),
    surface = Color(0xFFF1F0EC), primary = Color(0xFF0A6FE0), text = Color(0xFF151515),
    muted = Color(0xFF5E5D59), night = SoftBlack,
)

/** The theme in light colours: its own if it is light, otherwise derived from them. */
fun Preset.lightLook(): Preset = if (!dark) this else copy(
    dark = false, backgroundTop = lerp(Color(0xFFF7F8FC), primary, 0.05f),
    backgroundBottom = lerp(Color(0xFFE9ECF5), primary, 0.10f), surface = Color(0xF2FFFFFF),
    primary = lerp(primary, Color.Black, 0.45f), text = Color(0xFF151A2B), muted = Color(0xFF555D74),
    onPrimary = Color.White,
)

/** What is on screen for this theme and mode. */
fun Preset.lookFor(mode: ThemeMode, systemDark: Boolean): Preset =
    if (mode == ThemeMode.DARK || (mode == ThemeMode.SYSTEM && systemDark)) night ?: PlainDark else lightLook()

fun DrawScope.softShadow(outline: Outline, fill: Color, shadow: Color, radius: Float, dx: Float, dy: Float) {
    drawIntoCanvas { canvas ->
        val paint = Paint()
        paint.color = fill
        paint.asFrameworkPaint().setShadowLayer(radius, dx, dy, shadow.toArgb())
        canvas.draw(outline, paint)
    }
}

private fun androidx.compose.ui.graphics.Canvas.draw(outline: Outline, paint: Paint) {
    when (outline) {
        is Outline.Rectangle -> drawRect(outline.rect, paint)
        is Outline.Rounded -> {
            val r = outline.roundRect
            drawRoundRect(r.left, r.top, r.right, r.bottom, r.topLeftCornerRadius.x, r.topLeftCornerRadius.y, paint)
        }
        is Outline.Generic -> drawPath(outline.path, paint)
    }
}

fun DrawScope.drawBorder(outline: Outline, paint: Paint) = drawIntoCanvas { it.draw(outline, paint) }

/** Two soft shadows, light from the top left, that make a surface look raised from the page. */
fun Modifier.raised(p: Preset, shape: Shape, depth: Float = p.depth): Modifier = drawWithCache {
    val outline = shape.createOutline(size, layoutDirection, this)
    val d = depth.dp.toPx()
    val below = if (p.dark) Color.Black.copy(alpha = 0.75f) else Color(0xFF8C8A82).copy(alpha = 0.45f)
    val above = if (p.dark) Color.White.copy(alpha = 0.07f) else Color.White
    onDrawBehind {
        if (d > 0f) {
            softShadow(outline, p.surface, below, d * 2, d, d)
            softShadow(outline, p.surface, above, d * 2, -d * 0.8f, -d * 0.8f)
        }
        drawOutline(outline, p.surface)
    }
}

/** The moving light on the edge of a raised card. [clock] counts seconds and is read only while drawing. */
fun Modifier.edgeLight(p: Preset, clock: State<Float>): Modifier = drawWithCache {
    val outline = p.shape.createOutline(size, layoutDirection, this)
    val a = p.secondary.toArgb()
    val b = p.light2.toArgb()
    val none = p.secondary.copy(alpha = 0f).toArgb()
    val x = size.width / 2
    val y = size.height / 2
    val sweep = when (p.motion) {
        LightMotion.DOUBLE -> SweepGradient(
            x, y, intArrayOf(none, a, b, none, none, a, b, none, none),
            floatArrayOf(0f, 0.07f, 0.13f, 0.22f, 0.5f, 0.57f, 0.63f, 0.72f, 1f),
        )
        LightMotion.RAINBOW -> SweepGradient(
            x, y,
            intArrayOf(a, 0xFF7C4DFF.toInt(), 0xFFFF4081.toInt(), 0xFFFFB300.toInt(), 0xFF00E676.toInt(), a),
            null,
        )
        LightMotion.BREATHE -> SweepGradient(x, y, intArrayOf(a, b, a), null)
        else -> SweepGradient(x, y, intArrayOf(none, a, b, none, none), floatArrayOf(0f, 0.1f, 0.22f, 0.36f, 1f))
    }
    val matrix = Matrix()
    val border = Paint().apply {
        style = PaintingStyle.Stroke
        strokeWidth = 2.dp.toPx()
        asFrameworkPaint().shader = sweep
    }
    onDrawWithContent {
        drawContent()
        if (p.motion == LightMotion.NONE) return@onDrawWithContent
        val t = clock.value * p.speed
        if (p.motion == LightMotion.BREATHE) {
            border.alpha = 0.15f + 0.75f * (0.5f + 0.5f * sin(t * 2 * PI.toFloat() / 4f))
        } else {
            matrix.setRotate(t * 60f, x, y)
            sweep.setLocalMatrix(matrix)
        }
        drawBorder(outline, border)
    }
}

/** The page behind the cards: a gradient, and for some themes soft coloured light and a pattern. */
fun Modifier.themedBackground(p: Preset): Modifier = drawBehind {
    drawRect(Brush.verticalGradient(listOf(p.backgroundTop, p.backgroundBottom)))
    if (p.plain) return@drawBehind
    listOf(Offset(size.width, 0f) to p.secondary, Offset(0f, size.height * 0.62f) to p.primary).forEach { (at, c) ->
        drawCircle(
            Brush.radialGradient(listOf(c.copy(alpha = 0.35f), Color.Transparent), at, size.width * 0.9f),
            size.width * 0.9f, at,
        )
    }
    drawPattern(p.pattern, p.primary.copy(alpha = 0.14f))
}

private fun DrawScope.drawPattern(pattern: Pattern, color: Color) {
    val step = 48.dp.toPx()
    val line = Stroke(1.dp.toPx())
    fun polygon(points: List<Offset>) {
        val path = Path().apply {
            moveTo(points[0].x, points[0].y)
            points.drop(1).forEach { lineTo(it.x, it.y) }
            close()
        }
        drawPath(path, color, style = line)
    }
    fun cells(action: (Float, Float, Int) -> Unit) {
        var row = 0
        var y = 0f
        while (y < size.height + step) {
            var x = 0f
            while (x < size.width + step) {
                action(x, y, row)
                x += step
            }
            y += step
            row++
        }
    }
    val h = step / 2
    when (pattern) {
        Pattern.NONE -> Unit
        Pattern.HEX -> cells { x, y, row ->
            val cx = x + if (row % 2 == 0) 0f else h
            polygon(listOf(
                Offset(cx, y - h * 0.65f), Offset(cx + h * 0.56f, y - h * 0.32f),
                Offset(cx + h * 0.56f, y + h * 0.32f), Offset(cx, y + h * 0.65f),
                Offset(cx - h * 0.56f, y + h * 0.32f), Offset(cx - h * 0.56f, y - h * 0.32f),
            ))
        }
        Pattern.RINGS -> for (i in 1..14) {
            drawCircle(color, i * step, Offset(size.width, size.height * 0.15f), style = line)
        }
        Pattern.GRID -> cells { x, y, _ ->
            drawLine(color, Offset(x, y), Offset(x + step, y))
            drawLine(color, Offset(x, y), Offset(x, y + step))
        }
        Pattern.WAVES -> cells { x, y, _ ->
            val path = Path().apply {
                moveTo(x, y)
                quadraticTo(x + h / 2, y - h / 2, x + h, y)
                quadraticTo(x + h * 1.5f, y + h / 2, x + step, y)
            }
            drawPath(path, color, style = line)
        }
        Pattern.TRIANGLES -> cells { x, y, row ->
            val cx = x + if (row % 2 == 0) 0f else h
            polygon(listOf(Offset(cx, y), Offset(cx + h, y + h), Offset(cx - h, y + h)))
        }
        Pattern.DOTS -> cells { x, y, _ -> drawCircle(color, 2.5.dp.toPx(), Offset(x, y)) }
    }
}
