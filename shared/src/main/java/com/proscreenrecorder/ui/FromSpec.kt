package com.proscreenrecorder.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.proscreenrecorder.shared.ThemeSpec

fun colourOf(hex: String): Color =
    Color(0xFF000000 or (hex.removePrefix("#").toLongOrNull(16) ?: 0x808080))

/** A theme made in the admin app, as the light look with its dark colours inside it. */
fun ThemeSpec.toPreset(): Preset {
    val main = colourOf(accent)
    fun look(dark: Boolean, back: Color, card: Color, text: Color) = Preset(
        id, name, dark, back, back, card, main, colourOf(light1), text,
        text.copy(alpha = 0.66f).compositeOver(card), if (main.luminance() > 0.5f) Color.Black else Color.White,
        Pattern.entries.firstOrNull { it.name == pattern } ?: Pattern.NONE,
        RoundedCornerShape(corner.dp), 0, Effect.SOFT_BW,
        // A pattern is only drawn on themes that are not plain.
        plain = pattern == "NONE",
        motion = LightMotion.entries.firstOrNull { it.name == motion } ?: LightMotion.TRAVEL,
        speed = speed.toFloat(), depth = depth.toFloat(), light2 = colourOf(light2),
    )
    return look(false, colourOf(lightBack), colourOf(lightCard), colourOf(lightText))
        .copy(night = look(true, colourOf(darkBack), colourOf(darkCard), colourOf(darkText)))
}
