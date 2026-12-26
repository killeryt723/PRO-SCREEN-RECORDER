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
import androidx.compose.foundation.shape.CutCornerShape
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

/** Moving decoration of the neon themes, taken from the owner's two web prototypes. */
enum class Effect { NONE, NEON_HEX, NEON_EDGE }

enum class Pattern { HEX, RINGS, GRID, WAVES, TRIANGLES, DOTS, DIAGONAL, DIAMONDS, SOFT, NONE }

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
    /** Soft look: pastel wallpaper, round cards, no outlines. */
    val soft: Boolean = false,
)

enum class ThemeMode(val label: String) { THEME("Theme's own"), LIGHT("Light"), DARK("Dark"), PHONE("Follow phone") }

/** The same identity in light or dark: its designed partner if it has one, otherwise derived colours. */
fun Preset.inMode(wantDark: Boolean): Preset {
    if (wantDark == dark) return this
    val partner = if (id.endsWith("_light")) id.removeSuffix("_light") else "${id}_light"
    Presets.firstOrNull { it.id == partner || (soft && it.soft && it.id != id) }?.let { return it }
    return if (wantDark) {
        val base = lerp(Color(0xFF0D0F17), primary, 0.08f)
        copy(
            dark = true, backgroundTop = base, backgroundBottom = lerp(Color(0xFF141826), primary, 0.14f),
            surface = lerp(Color(0xFF1B1F2E), primary, 0.10f), primary = lerp(primary, Color.White, 0.45f),
            text = Color(0xFFF1F2FA), muted = Color(0xFFAEB3C9), onPrimary = Color(0xFF0C0E16),
        )
    } else {
        copy(
            dark = false, backgroundTop = lerp(Color(0xFFF7F8FC), primary, 0.05f),
            backgroundBottom = lerp(Color(0xFFE9ECF5), primary, 0.10f), surface = Color(0xF2FFFFFF),
            primary = lerp(primary, Color.Black, 0.45f), text = Color(0xFF151A2B), muted = Color(0xFF555D74),
            onPrimary = Color.White,
        )
    }
}

val Presets = listOf(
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
    Preset("sunset", "Sunset Ember", true, Color(0xFF1C110D), Color(0xFF33190F), Color(0xE63A231A),
        Color(0xFFFF8A3D), Color(0xFFFFC34D), Color(0xFFFFF3EA), Color(0xFFD1B2A1), Color(0xFF2A1205),
        Pattern.DIAGONAL, CutCornerShape(topStart = 18.dp, bottomEnd = 18.dp), 9),
    Preset("gold", "Royal Gold", false, Color(0xFFFBF8F0), Color(0xFFEFE7D3), Color(0xF2FFFDF7),
        Color(0xFF7A5C18), Color(0xFFD9BC73), Color(0xFF26231C), Color(0xFF6B6455), Color.White,
        Pattern.DIAMONDS, CutCornerShape(10.dp), 4),
    Preset("neonhex", "Neon Hex", true, Color(0xFF07090F), Color(0xFF07090F), Color(0xFF0E1420),
        Color(0xFF00B7FF), Color(0xFF00C8FF), Color(0xFFEAF6FF), Color(0xFF9DB1C5), Color(0xFF001320),
        Pattern.HEX, RoundedCornerShape(24.dp), 12, Effect.NEON_HEX),
    Preset("neonhex_light", "Neon Hex Light", false, Color(0xFFECEEF2), Color(0xFFECEEF2), Color(0xFFF3F5F9),
        Color(0xFF0A6FB8), Color(0xFF00C8FF), Color(0xFF1B2033), Color(0xFF555D72), Color.White,
        Pattern.HEX, RoundedCornerShape(24.dp), 8, Effect.NEON_HEX),
    Preset("neonedge", "Neon Edge", true, Color(0xFF18191F), Color(0xFF18191F), Color(0xFF1B1C23),
        Color(0xFF2FA8F0), Color(0xFF00C8FF), Color(0xFFECEEFA), Color(0xFFA7AABA), Color(0xFF04121E),
        Pattern.NONE, RoundedCornerShape(24.dp), 8, Effect.NEON_EDGE),
    Preset("neonedge_light", "Neon Edge Light", false, Color(0xFFECEEF2), Color(0xFFECEEF2), Color(0xFFECEEF2),
        Color(0xFF0A6FB8), Color(0xFF00C8FF), Color(0xFF1B2033), Color(0xFF555D72), Color.White,
        Pattern.NONE, RoundedCornerShape(24.dp), 6, Effect.NEON_EDGE),
    Preset("soft", "Soft Cloud", false, Color(0xFFF6F1FA), Color(0xFFEAF3FB), Color(0xF7FFFFFF),
        Color(0xFF6C63C7), Color(0xFFF3A8C4), Color(0xFF2B2A40), Color(0xFF66647F), Color.White,
        Pattern.SOFT, RoundedCornerShape(30.dp), 5, soft = true),
    Preset("softnight", "Soft Night", true, Color(0xFF1B1C2B), Color(0xFF222338), Color(0xF72A2C42),
        Color(0xFFB9B2F5), Color(0xFFE79BB9), Color(0xFFF0EFFA), Color(0xFFB4B3CC), Color(0xFF1D1C33),
        Pattern.SOFT, RoundedCornerShape(30.dp), 5, soft = true),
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
            listOf(Offset(size.width, 0f) to p.secondary, Offset(0f, size.height * 0.62f) to p.primary).forEach { (at, c) ->
                drawCircle(
                    Brush.radialGradient(listOf(c.copy(alpha = 0.35f), Color.Transparent), at, size.width * 0.9f),
                    size.width * 0.9f, at,
                )
            }
            if (p.soft) drawSoftWallpaper(p)
            else if (p.effect == Effect.NONE) drawPattern(p.pattern, p.primary.copy(alpha = 0.14f))
        }
        if (p.effect == Effect.NEON_HEX) DriftingHexagons(p.primary.copy(alpha = 0.16f))
        content()
        if (p.effect == Effect.NEON_EDGE) EdgeLights(p.secondary)
    }
}

/** Large pastel clouds that fade into each other. */
private fun DrawScope.drawSoftWallpaper(p: Preset) {
    val w = size.width
    val h = size.height
    val strength = if (p.dark) 0.22f else 0.45f
    listOf(
        Triple(Offset(w * 0.1f, h * 0.08f), w * 0.75f, p.secondary),
        Triple(Offset(w * 0.95f, h * 0.35f), w * 0.65f, p.primary),
        Triple(Offset(w * 0.15f, h * 0.66f), w * 0.70f, Color(0xFF8FD8C8)),
        Triple(Offset(w * 0.85f, h * 0.93f), w * 0.80f, Color(0xFFFFC9A3)),
    ).forEach { (at, radius, colour) ->
        drawCircle(Brush.radialGradient(listOf(colour.copy(alpha = strength), Color.Transparent), at, radius), radius, at)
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
        Pattern.NONE, Pattern.SOFT -> Unit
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
        Pattern.DIAGONAL -> {
            var x = -size.height
            while (x < size.width) {
                drawLine(color, Offset(x, size.height), Offset(x + size.height, 0f))
                x += step / 1.5f
            }
        }
        Pattern.DIAMONDS -> cells { x, y, _ ->
            polygon(listOf(Offset(x, y - h), Offset(x + h, y), Offset(x, y + h), Offset(x - h, y)))
        }
    }
}

@Composable
fun GlowCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val p = LocalPreset.current
    if (p.effect != Effect.NONE) {
        NeonCard(modifier, p, content)
        return
    }
    if (p.soft) {
        Column(
            modifier.fillMaxWidth()
                .shadow(p.glow.dp, p.shape, ambientColor = p.primary, spotColor = p.primary)
                .clip(p.shape)
                .background(p.surface.compositeOnTop(p.backgroundTop))
                .padding(20.dp),
            content = content,
        )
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
