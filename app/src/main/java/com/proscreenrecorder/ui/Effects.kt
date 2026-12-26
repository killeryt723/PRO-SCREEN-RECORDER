package com.proscreenrecorder.ui

import android.graphics.Matrix
import android.graphics.SweepGradient
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.proscreenrecorder.record.RecorderState
import kotlin.math.PI
import kotlin.math.sin

/** Seconds of decorative animation. Read it only while drawing, so nothing recomposes. */
val LocalMotionClock = staticCompositionLocalOf<State<Float>> { mutableFloatStateOf(0f) }

/** False when the phone's "remove animations" setting is on. */
@Composable
fun motionAllowed(): Boolean {
    val context = LocalContext.current
    return remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
    }
}

/** About 30 updates a second; stands still while recording to leave the phone to the encoder. */
@Composable
fun rememberMotionClock(wanted: Boolean): State<Float> {
    val clock = remember { mutableFloatStateOf(0f) }
    val run = wanted && motionAllowed() && !RecorderState.recording
    LaunchedEffect(run) {
        if (!run) return@LaunchedEffect
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (last == 0L) last = now
                if (now - last >= 32_000_000L) {
                    clock.floatValue += (now - last) / 1e9f
                    last = now
                }
            }
        }
    }
    return clock
}

private fun DrawScope.softShadow(outline: Outline, fill: Color, shadow: Color, radius: Float, dx: Float, dy: Float) {
    drawIntoCanvas { canvas ->
        val paint = Paint()
        paint.color = fill
        paint.asFrameworkPaint().setShadowLayer(radius, dx, dy, shadow.toArgb())
        when (outline) {
            is Outline.Rectangle -> canvas.drawRect(outline.rect, paint)
            is Outline.Rounded -> {
                val r = outline.roundRect
                canvas.drawRoundRect(r.left, r.top, r.right, r.bottom, r.topLeftCornerRadius.x, r.topLeftCornerRadius.y, paint)
            }
            is Outline.Generic -> canvas.drawPath(outline.path, paint)
        }
    }
}

/** Soft raised card with a pulsing glow and a light that runs round its border. */
@Composable
fun NeonCard(modifier: Modifier, p: Preset, content: @Composable ColumnScope.() -> Unit) {
    val clock = LocalMotionClock.current
    Column(
        modifier
            .fillMaxWidth()
            .drawWithCache {
                val outline = p.shape.createOutline(size, layoutDirection, this)
                val neon = p.secondary
                val blue = Color(0xFF3D6BFF)
                val faint = neon.copy(alpha = 0.13f)
                val sweep = SweepGradient(
                    size.width / 2, size.height / 2,
                    intArrayOf(faint.toArgb(), neon.toArgb(), faint.toArgb(), faint.toArgb(), blue.toArgb(), faint.toArgb(), faint.toArgb()),
                    floatArrayOf(0f, 0.15f, 0.3f, 0.55f, 0.68f, 0.8f, 1f),
                )
                val matrix = Matrix()
                val border = Paint().apply {
                    style = androidx.compose.ui.graphics.PaintingStyle.Stroke
                    strokeWidth = 1.5.dp.toPx()
                    asFrameworkPaint().shader = sweep
                }
                onDrawBehind {
                    val t = clock.value
                    val pulse = 0.5f + 0.5f * sin(t * 2 * PI.toFloat() / 5.6f)
                    val d = 5.dp.toPx()
                    if (p.effect == Effect.NEON_EDGE) {
                        softShadow(outline, p.surface, if (p.dark) Color(0xFF26282F) else Color.White, 12.dp.toPx(), -d, -d)
                        softShadow(outline, p.surface, if (p.dark) Color(0xFF0C0D10) else Color(0xFFC0C5D0), 14.dp.toPx(), d, d)
                    }
                    softShadow(outline, p.surface, neon.copy(alpha = 0.15f + 0.3f * pulse), (6 + 12 * pulse).dp.toPx(), 0f, 0f)
                    drawOutline(outline, p.surface)
                    matrix.setRotate(t * 90f, size.width / 2, size.height / 2)
                    sweep.setLocalMatrix(matrix)
                    drawIntoCanvas { canvas ->
                        when (outline) {
                            is Outline.Rounded -> {
                                val r = outline.roundRect
                                canvas.drawRoundRect(r.left, r.top, r.right, r.bottom, r.topLeftCornerRadius.x, r.topLeftCornerRadius.y, border)
                            }
                            is Outline.Rectangle -> canvas.drawRect(outline.rect, border)
                            is Outline.Generic -> canvas.drawPath(outline.path, border)
                        }
                    }
                }
            }
            .padding(18.dp),
        content = content,
    )
}

/** The hexagon wallpaper, sliding slowly. The path is built once and only moved. */
@Composable
fun DriftingHexagons(color: Color) {
    val clock = LocalMotionClock.current
    Spacer(
        Modifier.fillMaxSize().drawWithCache {
            val step = 48.dp.toPx()
            val h = step / 2
            val path = Path()
            var row = 0
            var y = -2 * step
            while (y < size.height + step) {
                var x = -2 * step + if (row % 2 == 0) 0f else h
                while (x < size.width + step) {
                    path.moveTo(x, y - h * 0.65f)
                    path.lineTo(x + h * 0.56f, y - h * 0.32f)
                    path.lineTo(x + h * 0.56f, y + h * 0.32f)
                    path.lineTo(x, y + h * 0.65f)
                    path.lineTo(x - h * 0.56f, y + h * 0.32f)
                    path.lineTo(x - h * 0.56f, y - h * 0.32f)
                    path.close()
                    x += step
                }
                y += step
                row++
            }
            val line = Stroke(1.dp.toPx())
            onDrawBehind {
                // One full repeat is one step across and two rows down.
                val f = (clock.value / 14f) % 1f
                translate(f * step, f * 2 * step) { drawPath(path, color, style = line) }
            }
        },
    )
}

/** Two thin lights travelling opposite ways up and down the screen sides. */
@Composable
fun EdgeLights(color: Color) {
    val clock = LocalMotionClock.current
    Spacer(
        Modifier.fillMaxSize().drawWithCache {
            val width = 3.dp.toPx()
            val length = size.height * 0.35f
            val inset = 4.dp.toPx()
            onDrawBehind {
                val phase = (clock.value / 4f) % 2f
                val f = if (phase < 1f) phase else 2f - phase
                listOf(Offset(inset, (size.height - length) * f), Offset(size.width - inset - width, (size.height - length) * (1 - f)))
                    .forEach { at ->
                        drawRect(
                            Brush.verticalGradient(listOf(Color.Transparent, color, Color.Transparent), at.y, at.y + length),
                            at, Size(width, length),
                        )
                    }
            }
        },
    )
}
