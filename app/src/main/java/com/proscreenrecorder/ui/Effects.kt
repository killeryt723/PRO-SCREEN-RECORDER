package com.proscreenrecorder.ui

import android.graphics.Matrix
import android.graphics.SweepGradient
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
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

/** Two soft shadows, light from the top left, that make a surface look raised from the page. */
fun Modifier.raised(p: Preset, shape: Shape, depth: Float = 6f): Modifier = drawWithCache {
    val outline = shape.createOutline(size, layoutDirection, this)
    val d = depth.dp.toPx()
    val below = if (p.dark) Color.Black.copy(alpha = 0.75f) else Color(0xFF8C8A82).copy(alpha = 0.45f)
    val above = if (p.dark) Color.White.copy(alpha = 0.07f) else Color.White
    onDrawBehind {
        softShadow(outline, p.surface, below, d * 2, d, d)
        softShadow(outline, p.surface, above, d * 2, -d * 0.8f, -d * 0.8f)
        drawOutline(outline, p.surface)
    }
}

/** Raised card with a short cyan-to-blue light travelling round its edge. */
@Composable
private fun SoftCard(modifier: Modifier, p: Preset, content: @Composable ColumnScope.() -> Unit) {
    val clock = LocalMotionClock.current
    Column(
        modifier
            .fillMaxWidth()
            .raised(p, p.shape)
            .drawWithCache {
                val outline = p.shape.createOutline(size, layoutDirection, this)
                val clear = p.secondary.copy(alpha = 0f).toArgb()
                val sweep = SweepGradient(
                    size.width / 2, size.height / 2,
                    intArrayOf(clear, p.secondary.toArgb(), Color(0xFF4A6CF7).toArgb(), clear, clear),
                    floatArrayOf(0f, 0.1f, 0.22f, 0.36f, 1f),
                )
                val matrix = Matrix()
                val border = Paint().apply {
                    style = PaintingStyle.Stroke
                    strokeWidth = 2.dp.toPx()
                    asFrameworkPaint().shader = sweep
                }
                onDrawBehind {
                    matrix.setRotate(clock.value * 60f, size.width / 2, size.height / 2)
                    sweep.setLocalMatrix(matrix)
                    drawBorder(outline, border)
                }
            }
            .padding(18.dp),
        content = content,
    )
}

private fun DrawScope.drawBorder(outline: Outline, paint: Paint) = drawIntoCanvas { canvas ->
    when (outline) {
        is Outline.Rounded -> {
            val r = outline.roundRect
            canvas.drawRoundRect(r.left, r.top, r.right, r.bottom, r.topLeftCornerRadius.x, r.topLeftCornerRadius.y, paint)
        }
        is Outline.Rectangle -> canvas.drawRect(outline.rect, paint)
        is Outline.Generic -> canvas.drawPath(outline.path, paint)
    }
}

/** Soft card with a slowly breathing glow and a light that travels round its border. */
@Composable
fun NeonCard(modifier: Modifier, p: Preset, content: @Composable ColumnScope.() -> Unit) {
    if (p.effect == Effect.SOFT_BW) {
        SoftCard(modifier, p, content)
        return
    }
    val clock = LocalMotionClock.current
    Column(
        modifier
            .fillMaxWidth()
            .drawWithCache {
                val outline = p.shape.createOutline(size, layoutDirection, this)
                val neon = p.secondary
                val faint = neon.copy(alpha = 0.22f)
                val sweep = SweepGradient(
                    size.width / 2, size.height / 2,
                    intArrayOf(faint.toArgb(), neon.toArgb(), faint.toArgb(), faint.toArgb(), neon.toArgb(), faint.toArgb(), faint.toArgb()),
                    floatArrayOf(0f, 0.12f, 0.28f, 0.5f, 0.62f, 0.78f, 1f),
                )
                val matrix = Matrix()
                val border = Paint().apply {
                    style = PaintingStyle.Stroke
                    strokeWidth = 2.dp.toPx()
                    asFrameworkPaint().shader = sweep
                }
                onDrawBehind {
                    val t = clock.value
                    val pulse = 0.5f + 0.5f * sin(t * 2 * PI.toFloat() / 6f)
                    softShadow(outline, p.surface, neon.copy(alpha = 0.14f + 0.28f * pulse), (6 + 10 * pulse).dp.toPx(), 0f, 0f)
                    drawOutline(outline, p.surface)
                    matrix.setRotate(t * 60f, size.width / 2, size.height / 2)
                    sweep.setLocalMatrix(matrix)
                    drawBorder(outline, border)
                }
            }
            .padding(18.dp),
        content = content,
    )
}
