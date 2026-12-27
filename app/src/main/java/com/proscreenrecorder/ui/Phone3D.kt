package com.proscreenrecorder.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.proscreenrecorder.record.RecorderState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * A phone with real thickness, turning on the spot: front, back and sides are projected from 3D
 * points, so it never flattens into a line. Stands at an angle when animations are off.
 */
@Composable
fun Phone3D(accent: Color, modifier: Modifier) {
    val angle = if (motionAllowed() && !RecorderState.recording) {
        rememberInfiniteTransition(label = "phone").animateFloat(
            0f, 360f, infiniteRepeatable(tween(10_000, easing = LinearEasing), RepeatMode.Restart), label = "turn",
        )
    } else {
        null
    }
    Canvas(modifier) { phone(angle?.value ?: -32f, accent) }
}

private class Point3(val x: Float, val y: Float, val z: Float)

/** Corners of a rounded rectangle, going round once. */
private fun outline(halfWidth: Float, halfHeight: Float, radius: Float, cx: Float = 0f, cy: Float = 0f): List<Pair<Float, Float>> {
    val corners = listOf(
        Triple(halfWidth - radius, halfHeight - radius, 0f),
        Triple(-halfWidth + radius, halfHeight - radius, 90f),
        Triple(-halfWidth + radius, -halfHeight + radius, 180f),
        Triple(halfWidth - radius, -halfHeight + radius, 270f),
    )
    return corners.flatMap { (x, y, start) ->
        (0..6).map { step ->
            val a = (start + step * 15f) * PI.toFloat() / 180f
            (cx + x + radius * cos(a)) to (cy + y + radius * sin(a))
        }
    }
}

private fun DrawScope.phone(degrees: Float, accent: Color) {
    val height = size.height * 0.88f
    val halfH = height / 2
    val halfW = height * 0.24f
    val halfD = height * 0.045f
    val radius = halfW * 0.28f
    val turn = degrees * PI.toFloat() / 180f
    val tilt = -9f * PI.toFloat() / 180f
    val far = height * 4f

    fun rotate(p: Point3): Point3 {
        val x = p.x * cos(turn) + p.z * sin(turn)
        val z = -p.x * sin(turn) + p.z * cos(turn)
        return Point3(x, p.y * cos(tilt) - z * sin(tilt), p.y * sin(tilt) + z * cos(tilt))
    }

    fun project(p: Point3): Offset {
        val r = rotate(p)
        val scale = far / (far - r.z)
        return Offset(center.x + r.x * scale, center.y + r.y * scale)
    }

    fun path(points: List<Offset>) = Path().apply {
        moveTo(points[0].x, points[0].y)
        points.drop(1).forEach { lineTo(it.x, it.y) }
        close()
    }

    fun face(points: List<Pair<Float, Float>>, z: Float) = path(points.map { project(Point3(it.first, it.second, z)) })

    /** A face is seen when its outward direction points at the viewer. */
    fun seen(normal: Point3, at: Point3): Boolean {
        val n = rotate(normal)
        val a = rotate(at)
        return n.x * -a.x + n.y * -a.y + n.z * (far - a.z) > 0
    }

    // A soft shadow on the ground under the phone.
    drawOval(
        Color.Black.copy(alpha = 0.18f), Offset(center.x - halfW, size.height - 7.dp.toPx()),
        androidx.compose.ui.geometry.Size(halfW * 2, 7.dp.toPx()),
    )

    val rim = outline(halfW, halfH, radius)
    val frame = lerp(accent, Color(0xFF7D8696), 0.65f)
    for (i in rim.indices) {
        val a = rim[i]
        val b = rim[(i + 1) % rim.size]
        val nx = b.second - a.second
        val ny = a.first - b.first
        val length = kotlin.math.hypot(nx, ny)
        if (length < 0.01f) continue
        val normal = Point3(nx / length, ny / length, 0f)
        val middle = Point3((a.first + b.first) / 2, (a.second + b.second) / 2, 0f)
        if (!seen(normal, middle)) continue
        val n = rotate(normal)
        val light = (-0.45f * n.x - 0.6f * n.y + 0.65f * n.z).coerceIn(0f, 1f)
        val colour = lerp(lerp(frame, Color.Black, 0.55f), lerp(frame, Color.White, 0.45f), light)
        val side = path(
            listOf(
                project(Point3(a.first, a.second, halfD)), project(Point3(b.first, b.second, halfD)),
                project(Point3(b.first, b.second, -halfD)), project(Point3(a.first, a.second, -halfD)),
            ),
        )
        drawPath(side, colour)
        drawPath(side, colour, style = Stroke(1f)) // closes hairline gaps between strips
    }

    // Side buttons on the right edge.
    if (seen(Point3(1f, 0f, 0f), Point3(halfW, 0f, 0f))) {
        listOf(-0.42f to -0.2f, -0.12f to 0.02f).forEach { (from, to) ->
            drawLine(
                lerp(frame, Color.White, 0.6f),
                project(Point3(halfW + 1f, halfH * from, 0f)), project(Point3(halfW + 1f, halfH * to, 0f)),
                halfD * 0.7f,
            )
        }
    }

    if (seen(Point3(0f, 0f, 1f), Point3(0f, 0f, halfD))) {
        val body = face(rim, halfD)
        drawPath(body, Color(0xFF0E121A))
        val screen = face(outline(halfW * 0.92f, halfH * 0.95f, radius * 0.8f), halfD)
        drawPath(
            screen,
            Brush.linearGradient(
                listOf(Color(0xFF07121F), accent, lerp(accent, Color(0xFF7B2FF7), 0.6f), Color(0xFF07121F)),
                project(Point3(-halfW, -halfH, halfD)), project(Point3(halfW, halfH, halfD)),
            ),
        )
        drawPath(face(outline(halfW * 0.07f, halfW * 0.07f, halfW * 0.069f, cy = -halfH * 0.88f), halfD), Color.Black)
        drawPath(body, frame, style = Stroke(1.5.dp.toPx()))
    } else if (seen(Point3(0f, 0f, -1f), Point3(0f, 0f, -halfD))) {
        val body = face(rim, -halfD)
        drawPath(
            body,
            Brush.linearGradient(
                listOf(lerp(accent, Color.White, 0.2f), lerp(accent, Color.Black, 0.55f)),
                project(Point3(-halfW, -halfH, -halfD)), project(Point3(halfW, halfH, -halfD)),
            ),
        )
        // The camera block stands a little proud of the back. Seen from behind, left is +x.
        val cx = halfW * 0.45f
        val cy = -halfH * 0.66f
        drawPath(face(outline(halfW * 0.38f, halfH * 0.22f, halfW * 0.16f, cx, cy), -halfD * 1.35f), Color(0xCC10151F))
        listOf(-0.1f, 0.1f).forEach { dy ->
            val lens = cy + halfH * dy
            drawPath(face(outline(halfW * 0.2f, halfW * 0.2f, halfW * 0.199f, cx, lens), -halfD * 1.5f), Color(0xFF05070B))
            drawPath(face(outline(halfW * 0.09f, halfW * 0.09f, halfW * 0.089f, cx, lens), -halfD * 1.55f), accent)
        }
        drawPath(body, frame, style = Stroke(1.5.dp.toPx()))
    }
}
