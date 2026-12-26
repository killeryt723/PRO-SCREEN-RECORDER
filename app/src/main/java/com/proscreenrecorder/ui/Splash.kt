package com.proscreenrecorder.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin

val SplashBackground = Color(0xFF0B1222)
private val Cyan = Color(0xFF42D9ED)
private val Blue = Color(0xFF168EE8)
private val Tile = Color(0xFF101C32)

/** Progress of one part of the timeline, 0 before [from] and 1 after [to]. */
private fun part(t: Float, from: Float, to: Float) = ((t - from) / (to - from)).coerceIn(0f, 1f)

private fun easeOut(x: Float) = 1 - (1 - x) * (1 - x) * (1 - x)

/** Goes a little past 1 and comes back. */
private fun overshoot(x: Float): Float {
    val c = 2.2f
    val y = x - 1
    return 1 + (c + 1) * y * y * y + c * y * y
}

/**
 * Opening motion graphic built from the app icon: rings draw themselves, the record dot drops in
 * and sends out waves, then the name rises letter by letter. A tap skips it.
 */
@Composable
fun Splash(onDone: () -> Unit) {
    val time = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        time.animateTo(1f, tween(2_200, easing = LinearEasing))
        onDone()
    }
    Box(
        Modifier.fillMaxSize()
            .graphicsLayer {
                val out = part(time.value, 0.87f, 1f)
                alpha = 1 - out
                scaleX = 1 + 0.12f * out
                scaleY = scaleX
            }
            .background(SplashBackground)
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onDone),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Canvas(Modifier.size(220.dp)) {
                val t = time.value
                val unit = size.minDimension / 220f
                fun arc(radius: Float, start: Float, sweep: Float, color: Color, width: Float) = drawArc(
                    color, start, sweep, false,
                    Offset(center.x - radius, center.y - radius), Size(radius * 2, radius * 2),
                    style = Stroke(width, cap = StrokeCap.Round),
                )
                // Waves from the record dot.
                for (i in 0..2) {
                    val wave = part(t, 0.3f + i * 0.13f, 0.72f + i * 0.13f)
                    if (wave > 0f && wave < 1f) {
                        drawCircle(Cyan.copy(alpha = (1 - wave) * 0.45f), (40 + 70 * wave) * unit, style = Stroke(2 * unit))
                    }
                }
                // Outer guide ring with two counter-moving arcs and a satellite dot.
                val ring = easeOut(part(t, 0f, 0.4f))
                arc(94 * unit, -90f, 360 * ring, Cyan.copy(alpha = 0.18f), 1.5f * unit)
                arc(94 * unit, -90 + 420 * t, 70 * ring, Cyan, 3 * unit)
                arc(80 * unit, 90 - 300 * t, 110 * ring, Blue.copy(alpha = 0.7f), 2 * unit)
                val angle = Math.toRadians((-90 + 420.0 * t + 70))
                drawCircle(
                    Color.White, 3.5f * unit * ring,
                    center + Offset((cos(angle) * 94 * unit).toFloat(), (sin(angle) * 94 * unit).toFloat()),
                )
                // The app icon itself.
                val tile = overshoot(part(t, 0.06f, 0.36f))
                scale(tile) {
                    val side = 108 * unit
                    drawRoundRect(Tile, center - Offset(side / 2, side / 2), Size(side, side), CornerRadius(26 * unit))
                }
                arc(32 * unit, -90f, 360 * easeOut(part(t, 0.2f, 0.5f)), Cyan, 6 * unit)
                drawCircle(Blue, 16 * unit * overshoot(part(t, 0.34f, 0.56f)).coerceAtLeast(0f))
            }
            Spacer(Modifier.height(22.dp))
            Row {
                "PRO SCREEN".forEachIndexed { i, letter ->
                    Text(
                        letter.toString(), color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.graphicsLayer {
                            val p = easeOut(part(time.value, 0.36f + i * 0.018f, 0.54f + i * 0.018f))
                            alpha = p
                            translationY = (1 - p) * 26.dp.toPx()
                        },
                    )
                }
            }
            Text(
                "RECORDER", color = Cyan, fontSize = 18.sp, fontWeight = FontWeight.Bold, letterSpacing = 9.sp,
                modifier = Modifier.graphicsLayer {
                    val p = easeOut(part(time.value, 0.52f, 0.7f))
                    alpha = p
                    scaleX = 1.5f - 0.5f * p
                },
            )
            Spacer(Modifier.height(30.dp))
            Canvas(Modifier.size(150.dp, 4.dp)) {
                val fill = part(time.value, 0.25f, 0.86f)
                val y = size.height / 2
                drawLine(Color.White.copy(alpha = 0.12f), Offset(0f, y), Offset(size.width, y), size.height, StrokeCap.Round)
                if (fill > 0f) drawLine(Cyan, Offset(0f, y), Offset(size.width * fill, y), size.height, StrokeCap.Round)
            }
        }
    }
}
