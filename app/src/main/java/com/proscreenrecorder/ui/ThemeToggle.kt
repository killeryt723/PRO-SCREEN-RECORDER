package com.proscreenrecorder.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Changes between light and dark; [at] is where on the screen the new colours spread from. */
val LocalThemeSwitch = staticCompositionLocalOf<(Offset) -> Unit> { {} }

/** The sun / moon pill. */
@Composable
fun ThemeToggle(modifier: Modifier = Modifier) {
    val p = LocalPreset.current
    val switch = LocalThemeSwitch.current
    var centre by remember { mutableStateOf(Offset.Zero) }
    Row(
        modifier
            .onGloballyPositioned { centre = it.boundsInWindow().center }
            .raised(p, CircleShape, 3f)
            .clip(CircleShape)
            .clickable(role = Role.Button) { switch(centre) }
            .semantics { contentDescription = if (p.dark) "Switch to light mode" else "Switch to dark mode" }
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Half(!p.dark, p) { sun(it) }
        Half(p.dark, p) { moon(it) }
    }
}

@Composable
private fun Half(on: Boolean, p: Preset, icon: DrawScope.(Color) -> Unit) {
    Box(
        Modifier.size(28.dp).clip(CircleShape).background(if (on) p.primary else Color.Transparent),
        contentAlignment = Alignment.Center,
    ) { Canvas(Modifier.size(16.dp)) { icon(if (on) Color.White else p.muted) } }
}

private fun DrawScope.sun(color: Color) {
    val r = size.minDimension / 2
    drawCircle(color, r * 0.45f)
    for (i in 0 until 8) {
        val a = i * PI.toFloat() / 4
        val dir = Offset(cos(a), sin(a))
        drawLine(color, center + dir * (r * 0.68f), center + dir * r, r * 0.18f, StrokeCap.Round)
    }
}

private fun DrawScope.moon(color: Color) {
    val r = size.minDimension / 2 * 0.9f
    val disc = Path().apply { addOval(Rect(center, r)) }
    val bite = Path().apply { addOval(Rect(center + Offset(r * 0.55f, -r * 0.45f), r * 0.85f)) }
    drawPath(Path.combine(PathOperation.Difference, disc, bite), color)
}
