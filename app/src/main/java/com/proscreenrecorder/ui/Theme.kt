package com.proscreenrecorder.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp

/** Moving decoration of a theme. */
enum class Effect { NONE, SOFT_NEON, SOFT_BW }

enum class Pattern { HEX, RINGS, GRID, WAVES, TRIANGLES, DOTS, NONE }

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
)

enum class ThemeMode(val label: String) { SYSTEM("System"), DARK("Dark"), LIGHT("Light") }

/** The one dark look, the same whatever theme is chosen, like a phone's own dark mode. */
val PlainDark = Preset(
    "dark", "Dark", true, Color(0xFF121212), Color(0xFF121212), Color(0xFF1E1E1E),
    Color(0xFF8AB4F8), Color(0xFF8AB4F8), Color(0xFFE8EAED), Color(0xFF9AA0A6), Color(0xFF10151F),
    Pattern.NONE, RoundedCornerShape(16.dp), 0, plain = true,
)

/** Soft black and white: raised keys on a flat page, a blue light running round the cards. */
val SoftWhite = Preset(
    "softbw", "Soft Black & White", false, Color(0xFFEDECE8), Color(0xFFEDECE8), Color(0xFFF1F0EC),
    Color(0xFF0A6FE0), Color(0xFF00C8FF), Color(0xFF151515), Color(0xFF5E5D59), Color.White,
    Pattern.NONE, RoundedCornerShape(24.dp), 0, Effect.SOFT_BW, plain = true,
)

val SoftBlack = SoftWhite.copy(
    dark = true, backgroundTop = Color(0xFF161618), backgroundBottom = Color(0xFF161618),
    surface = Color(0xFF1C1C1F), primary = Color(0xFF0A84FF), text = Color(0xFFF2F2F2), muted = Color(0xFF9A9AA0),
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
    when {
        !(mode == ThemeMode.DARK || (mode == ThemeMode.SYSTEM && systemDark)) -> lightLook()
        id == SoftWhite.id -> SoftBlack
        else -> PlainDark
    }

val Presets = listOf(
    SoftWhite,
    Preset("arctic", "Arctic Neon", false, Color(0xFFEDF5FB), Color(0xFFD9ECFA), Color(0xE6FFFFFF),
        Color(0xFF0B6FC2), Color(0xFF42D9ED), Color(0xFF101C32), Color(0xFF52627D), Color.White,
        Pattern.HEX, RoundedCornerShape(22.dp), 10),
    Preset("midnight", "Midnight Pulse", true, Color(0xFF080C1D), Color(0xFF15102E), Color(0xD9171D38),
        Color(0xFF8B7CFF), Color(0xFF38D5FF), Color(0xFFF1F2FF), Color(0xFFA6ABCC), Color(0xFF0B0B1E),
        Pattern.RINGS, RoundedCornerShape(18.dp), 16),
    Preset("graphite", "Graphite Pro", true, Color(0xFF111214), Color(0xFF1C1E22), Color(0xF2262930),
        Color(0xFF8FB4E8), Color(0xFFC8CDD6), Color(0xFFF3F4F6), Color(0xFFA9AEB8), Color(0xFF0E1420),
        Pattern.GRID, RoundedCornerShape(8.dp), 3),
    Preset("ocean", "Ocean Glass", true, Color(0xFF042C36), Color(0xFF07475A), Color(0x990E6072),
        Color(0xFF4FE3D3), Color(0xFF4DA8FF), Color(0xFFEAFBFC), Color(0xFFA8D3D8), Color(0xFF032A2E),
        Pattern.WAVES, RoundedCornerShape(28.dp), 8),
    Preset("aurora", "Aurora Mint", false, Color(0xFFEFFAF5), Color(0xFFD6F3EA), Color(0xEBFFFFFF),
        Color(0xFF08775F), Color(0xFF5FE0B7), Color(0xFF0F2A24), Color(0xFF4C6B62), Color.White,
        Pattern.TRIANGLES, RoundedCornerShape(topStart = 30.dp, topEnd = 10.dp, bottomEnd = 30.dp, bottomStart = 10.dp), 7),
    Preset("lavender", "Lavender Aura", false, Color(0xFFF5F1FD), Color(0xFFE7DEFA), Color(0xE6FFFFFF),
        Color(0xFF6B46C1), Color(0xFFB794F4), Color(0xFF231942), Color(0xFF645A80), Color.White,
        Pattern.DOTS, RoundedCornerShape(26.dp), 12),
    Preset("softneon", "Soft Neon", false, Color(0xFFF1F6FB), Color(0xFFE6F1FA), Color(0xFFFAFCFF),
        Color(0xFF0077A8), Color(0xFF00C8FF), Color(0xFF17233A), Color(0xFF586A82), Color.White,
        Pattern.NONE, RoundedCornerShape(26.dp), 8, Effect.SOFT_NEON),
)

val LocalPreset = staticCompositionLocalOf { Presets[0] }

@Composable
fun AppTheme(preset: Preset, content: @Composable () -> Unit) {
    val base = if (preset.dark) darkColorScheme() else lightColorScheme()
    val solid = preset.surface.copy(alpha = 1f)
    val scheme = base.copy(
        primary = preset.primary, onPrimary = preset.onPrimary,
        secondary = preset.secondary,
        primaryContainer = preset.primary, onPrimaryContainer = preset.onPrimary,
        secondaryContainer = preset.secondary.copy(alpha = 0.3f), onSecondaryContainer = preset.text,
        background = preset.backgroundTop, onBackground = preset.text,
        surface = solid, onSurface = preset.text, onSurfaceVariant = preset.muted,
        surfaceVariant = solid, surfaceContainer = solid, surfaceContainerLow = solid,
        surfaceContainerHigh = solid, surfaceContainerHighest = solid,
        outline = preset.primary.copy(alpha = 0.5f),
    )
    val clock = rememberMotionClock(preset.effect != Effect.NONE)
    CompositionLocalProvider(LocalPreset provides preset, LocalMotionClock provides clock) {
        MaterialTheme(colorScheme = scheme) {
            CompositionLocalProvider(LocalContentColor provides preset.text, content = content)
        }
    }
}

@Composable
fun ThemedBackground(content: @Composable () -> Unit) {
    val p = LocalPreset.current
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(p.backgroundTop, p.backgroundBottom)))) {
        Canvas(Modifier.fillMaxSize()) {
            // Soft coloured light behind the geometry.
            if (p.plain) return@Canvas
            listOf(Offset(size.width, 0f) to p.secondary, Offset(0f, size.height * 0.62f) to p.primary).forEach { (at, c) ->
                drawCircle(
                    Brush.radialGradient(listOf(c.copy(alpha = 0.35f), Color.Transparent), at, size.width * 0.9f),
                    size.width * 0.9f, at,
                )
            }
            drawPattern(p.pattern, p.primary.copy(alpha = 0.14f))
        }
        content()
    }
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

@Composable
fun GlowCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val p = LocalPreset.current
    if (p.effect != Effect.NONE) {
        NeonCard(modifier, p, content)
        return
    }
    if (p.plain) {
        Column(modifier.fillMaxWidth().clip(p.shape).background(p.surface).padding(18.dp), content = content)
        return
    }
    Column(
        modifier
            .fillMaxWidth()
            .shadow((p.glow + 4).dp, p.shape, ambientColor = p.primary, spotColor = p.primary)
            .clip(p.shape)
            .background(p.surface.compositeOnTop(p.backgroundTop))
            .background(Brush.linearGradient(listOf(p.secondary.copy(alpha = 0.12f), Color.Transparent, p.primary.copy(alpha = 0.07f))))
            .border(1.5.dp, Brush.linearGradient(listOf(p.secondary, p.primary.copy(alpha = 0.2f), p.secondary.copy(alpha = 0.8f))), p.shape)
            .padding(18.dp),
        content = content,
    )
}

// Opaque blend, so the elevation shadow does not show through translucent cards.
private fun Color.compositeOnTop(under: Color) = Color(
    red * alpha + under.red * (1 - alpha),
    green * alpha + under.green * (1 - alpha),
    blue * alpha + under.blue * (1 - alpha),
)
