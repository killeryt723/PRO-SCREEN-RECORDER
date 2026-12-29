package com.proscreenrecorder.ui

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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.proscreenrecorder.shared.ThemeSpec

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

/** The built-in themes and the ones made in the admin app. */
fun allThemes(custom: List<ThemeSpec>): List<Preset> = Presets + custom.map { it.toPreset() }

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
    Box(Modifier.fillMaxSize().themedBackground(LocalPreset.current)) { content() }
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
