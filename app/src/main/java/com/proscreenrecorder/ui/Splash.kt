package com.proscreenrecorder.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.proscreenrecorder.BuildConfig
import com.proscreenrecorder.R

/** The logo's own dark, so the picture has no edge on it. The same as the window behind the app. */
val SplashBackground = Color(0xFF05060F)
private val Red = Color(0xFFFF2B2B)
private val Blue = Color(0xFF2F7BFF)

/** Progress of one part of the timeline, 0 before [from] and 1 after [to]. */
private fun part(t: Float, from: Float, to: Float) = ((t - from) / (to - from)).coerceIn(0f, 1f)

private fun easeOut(x: Float) = 1 - (1 - x) * (1 - x) * (1 - x)

/** Goes a little past 1 and comes back. */
private fun overshoot(x: Float): Float {
    val c = 1.7f
    val y = x - 1
    return 1 + (c + 1) * y * y * y + c * y * y
}

/** A streak of light running from [from] to [to], its tail following the head. */
private fun DrawScope.streak(from: Offset, to: Offset, progress: Float, color: Color) {
    if (progress <= 0f || progress >= 1f) return
    fun at(p: Float) = from + (to - from) * p.coerceIn(0f, 1f)
    val head = at(easeOut(progress) * 1.25f)
    val tail = at(easeOut(progress) * 1.25f - 0.45f)
    val fade = 1 - part(progress, 0.7f, 1f)
    drawLine(
        Brush.linearGradient(listOf(Color.Transparent, color.copy(alpha = fade)), tail, head),
        tail, head, 7.dp.toPx(), StrokeCap.Round,
    )
    drawCircle(Color.White.copy(alpha = fade), 3.dp.toPx(), head)
}

/** Half of a tilted ring with a comet on it: the back half is drawn behind the logo, the front over it. */
private fun DrawScope.orbit(t: Float, front: Boolean, tilt: Float, color: Color, turn: Float) {
    val grow = easeOut(part(t, 0.2f, 0.5f))
    if (grow <= 0f) return
    val wide = size.width * 0.47f * grow
    val high = size.height * 0.13f * grow
    val box = Offset(center.x - wide, center.y - high)
    val oval = Size(wide * 2, high * 2)
    val half = if (front) 0f else 180f
    rotate(tilt) {
        drawArc(color.copy(alpha = 0.35f * grow), half, 180f, false, box, oval, style = Stroke(1.5.dp.toPx()))
        // The comet: short pieces, brighter towards its head.
        val head = ((turn * 360f) % 360f + 360f) % 360f
        for (i in 0 until 14) {
            val angle = (head - i * 6f + 360f) % 360f
            if (angle >= half && angle < half + 180f) {
                val strength = (1 - i / 14f) * grow
                drawArc(
                    color.copy(alpha = strength), angle - 6f, 7f, false, box, oval,
                    style = Stroke((1.5f + 4f * strength).dp.toPx(), cap = StrokeCap.Round),
                )
            }
        }
    }
}

/**
 * Opening animation built around the app's logo: two streaks of light meet, the logo turns into
 * place, red and blue rings circle it, a shine passes over it and the name rises. A tap skips it.
 */
@Composable
fun Splash(onDone: () -> Unit) {
    val time = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        time.animateTo(1f, tween(2_700, easing = LinearEasing))
        onDone()
    }
    val context = LocalContext.current
    // The owner's logo, which the admin app can replace; the drawn icon if there is none.
    val logo = remember {
        context.resources.getIdentifier("brand_logo", "drawable", context.packageName).takeIf { it != 0 } ?: R.drawable.ic_app
    }
    Box(
        Modifier.fillMaxSize()
            .graphicsLayer {
                val out = part(time.value, 0.88f, 1f)
                alpha = 1 - out
                scaleX = 1 + 0.18f * out * out
                scaleY = scaleX
            }
            .background(SplashBackground)
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onDone),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val t = time.value
            val middle = Offset(size.width / 2, size.height * 0.42f)
            streak(Offset(-size.width * 0.2f, size.height * 0.75f), middle, part(t, 0f, 0.28f), Blue)
            streak(Offset(size.width * 1.2f, size.height * 0.1f), middle, part(t, 0.03f, 0.31f), Red)
            // Where they meet, a flash that leaves a soft glow behind the logo.
            val flash = part(t, 0.16f, 0.42f)
            val glow = easeOut(part(t, 0.18f, 0.45f)) * (0.30f + 0.08f * kotlin.math.sin(t * 18f)) +
                (if (flash > 0f && flash < 1f) (1 - flash) * 0.45f else 0f)
            if (glow > 0f) {
                drawCircle(
                    Brush.radialGradient(listOf(Red.copy(alpha = glow), Color.Transparent), middle, size.width * 0.75f),
                    size.width * 0.75f, middle,
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Box(Modifier.size(330.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val t = time.value
                    orbit(t, false, -12f, Red, t * 1.6f)
                    orbit(t, false, 10f, Blue, -t * 1.3f + 0.5f)
                }
                Image(
                    painterResource(logo), null,
                    Modifier.size(320.dp)
                        .graphicsLayer {
                            val p = part(time.value, 0.12f, 0.46f)
                            alpha = part(time.value, 0.12f, 0.24f)
                            scaleX = 0.35f + 0.65f * overshoot(p)
                            scaleY = scaleX
                            rotationY = -80f * (1 - easeOut(p))
                            cameraDistance = 14f * density
                            // Its own layer, so the shine lands only on the logo.
                            compositingStrategy = CompositingStrategy.Offscreen
                        }
                        .drawWithContent {
                            drawContent()
                            val shine = part(time.value, 0.48f, 0.72f)
                            if (shine > 0f && shine < 1f) {
                                val x = size.width * (-0.4f + 1.8f * shine)
                                drawRect(
                                    Brush.linearGradient(
                                        listOf(Color.Transparent, Color.White.copy(alpha = 0.45f), Color.Transparent),
                                        Offset(x - size.width * 0.18f, 0f), Offset(x + size.width * 0.18f, size.height * 0.25f),
                                    ),
                                    blendMode = BlendMode.SrcAtop,
                                )
                            }
                            // The picture's edges fade out, so no square shows over the glow behind it.
                            val edges = arrayOf(0f to Color.Transparent, 0.14f to Color.Black, 0.86f to Color.Black, 1f to Color.Transparent)
                            drawRect(Brush.horizontalGradient(*edges), blendMode = BlendMode.DstIn)
                            drawRect(Brush.verticalGradient(*edges), blendMode = BlendMode.DstIn)
                        },
                )
                Canvas(Modifier.fillMaxSize()) {
                    val t = time.value
                    orbit(t, true, -12f, Red, t * 1.6f)
                    orbit(t, true, 10f, Blue, -t * 1.3f + 0.5f)
                }
            }
            Spacer(Modifier.height(8.dp))
            val own = BuildConfig.APP_NAME.takeIf { it != "Pro Screen Recorder" }?.uppercase()
            Row {
                (own ?: "PRO SCREEN").forEachIndexed { i, letter ->
                    Text(
                        letter.toString(), color = Color.White, fontSize = if ((own?.length ?: 10) > 14) 20.sp else 32.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.graphicsLayer {
                            val p = easeOut(part(time.value, 0.46f + i * 0.015f, 0.62f + i * 0.015f))
                            alpha = p
                            translationY = (1 - p) * 30.dp.toPx()
                        },
                    )
                }
            }
            if (own == null) {
                Text(
                    "RECORDER", color = Red, fontSize = 18.sp, fontWeight = FontWeight.Bold, letterSpacing = 10.sp,
                    modifier = Modifier.graphicsLayer {
                        val p = easeOut(part(time.value, 0.6f, 0.76f))
                        alpha = p
                        scaleX = 1.6f - 0.6f * p
                    },
                )
            }
            Spacer(Modifier.height(16.dp))
            Canvas(Modifier.size(170.dp, 3.dp)) {
                val fill = easeOut(part(time.value, 0.62f, 0.84f))
                val y = size.height / 2
                if (fill > 0f) {
                    drawLine(
                        Brush.horizontalGradient(listOf(Blue, Color.White, Red)),
                        Offset(size.width * (1 - fill) / 2, y), Offset(size.width * (1 + fill) / 2, y), size.height, StrokeCap.Round,
                    )
                }
            }
        }
    }
}
