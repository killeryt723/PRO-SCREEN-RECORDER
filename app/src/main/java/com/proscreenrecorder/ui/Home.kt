package com.proscreenrecorder.ui

import androidx.compose.foundation.layout.fillMaxSize
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import com.proscreenrecorder.BuildConfig
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.draw.scale
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.proscreenrecorder.R
import com.proscreenrecorder.data.DeviceInfo
import com.proscreenrecorder.data.Library
import com.proscreenrecorder.record.RecordConfig
import com.proscreenrecorder.record.RecorderState
import com.proscreenrecorder.update.Remote
import com.proscreenrecorder.update.Updater

private val Orange = Color(0xFFF07C00)
private val Purple = Color(0xFF8B3FE0)
private val Teal = Color(0xFF0E8F83)

/** Card washed with a feature colour on top of the current theme's surface. */
@Composable
fun TintCard(accent: Color, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val p = LocalPreset.current
    if (p.effect != Effect.NONE) {
        NeonCard(modifier, p) { content() }
        return
    }
    val base = p.surface.compositeOver(p.backgroundTop)
    if (p.plain) {
        Column(modifier.fillMaxWidth().clip(p.shape).background(base).padding(16.dp)) { content() }
        return
    }
    Column(
        modifier.fillMaxWidth()
            .shadow(p.glow.dp, p.shape, ambientColor = accent, spotColor = accent)
            .clip(p.shape)
            .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.16f).compositeOver(base), base)))
            .border(1.dp, accent.copy(alpha = 0.35f), p.shape)
            .padding(16.dp),
    ) { content() }
}

@Composable
private fun IconTile(@DrawableRes icon: Int, accent: Color, size: Int) {
    val p = LocalPreset.current
    val plain = p.plain
    if (p.effect == Effect.SOFT_BW) {
        val shape = RoundedCornerShape((size / 4).dp)
        Box(Modifier.size(size.dp).raised(p, shape, 4f), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), null, Modifier.size((size / 2).dp), tint = p.primary)
        }
        return
    }
    Box(
        Modifier.size(size.dp).clip(RoundedCornerShape((size / 4).dp))
            .background(Brush.linearGradient(listOf(if (plain) accent else lerp(accent, Color.White, 0.25f), accent))),
        contentAlignment = Alignment.Center,
    ) { Icon(painterResource(icon), null, Modifier.size((size / 2).dp), tint = Color.White) }
}

@Composable
private fun FeatureCard(
    accent: Color,
    @DrawableRes icon: Int,
    title: String,
    subtitle: String,
    chips: List<String>,
    action: String,
    onClick: () -> Unit,
) {
    // The black and white theme keeps to its one blue.
    val p = LocalPreset.current
    val accent = if (p.effect == Effect.SOFT_BW) p.primary else accent
    TintCard(accent) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon, accent, 60)
            Spacer(Modifier.width(14.dp))
            Column {
                Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                Text(subtitle, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Row(Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            chips.forEach {
                Text(
                    it, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                    modifier = Modifier.border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                )
            }
        }
        GradientButton(action, accent, onClick)
    }
}

@Composable
fun GradientButton(text: String, accent: Color, onClick: () -> Unit, enabled: Boolean = true) {
    val p = LocalPreset.current
    if (p.effect == Effect.SOFT_BW) {
        val shape = RoundedCornerShape(16.dp)
        Box(
            Modifier.fillMaxWidth().height(52.dp).raised(p, shape, 4f).clip(shape)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { Text(text, color = p.primary, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp) }
        return
    }
    val shade = if (p.plain) accent else lerp(accent, Color.Black, 0.18f)
    Box(
        Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(14.dp))
            .background(Brush.horizontalGradient(listOf(accent, shade)))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp) }
}

@Composable
private fun Spec(label: String, value: String, modifier: Modifier) {
    val look = LocalPreset.current
    val accent = if (look.plain) look.muted else Teal
    Column(
        modifier.clip(RoundedCornerShape(12.dp))
            .background(accent.copy(alpha = 0.07f))
            .border(1.dp, accent.copy(alpha = 0.2f), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun HomeScreen(config: RecordConfig, onRecord: () -> Unit, onAudio: () -> Unit, onVideos: () -> Unit) {
    val context = LocalContext.current
    val device = remember { DeviceInfo.read(context) }
    val free = Formatter.formatFileSize(context, Library(context).freeBytes())
    val p = LocalPreset.current
    val remote = Remote.config
    Screen(null) {
        GlowCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // The owner's logo, when the admin app has published one.
                val logo = remember { context.resources.getIdentifier("brand_logo", "drawable", context.packageName) }
                if (logo != 0) {
                    // The picture has room around it for round launcher icons; here it is zoomed to the logo.
                    Box(Modifier.size(52.dp).clip(RoundedCornerShape(13.dp))) {
                        Image(painterResource(logo), null, Modifier.fillMaxSize().scale(1.45f))
                    }
                } else {
                    IconTile(R.drawable.ic_record, p.primary, 44)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    val name = Profile.name
                    // The owner's name for the app: from the live settings, else the one it was built with.
                    val title = remote.appTitle.ifBlank { BuildConfig.APP_NAME.takeIf { it != "Pro Screen Recorder" }.orEmpty() }
                    Text(
                        name.ifEmpty { title.ifBlank { "Pro Screen" } }, fontWeight = FontWeight.ExtraBold, fontSize = 19.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        remote.tagline.ifBlank {
                            if (name.isEmpty()) "RECORDER" else title.ifBlank { "PRO SCREEN RECORDER" }.uppercase()
                        },
                        fontWeight = FontWeight.ExtraBold, fontSize = if (name.isEmpty()) 13.sp else 10.sp,
                        color = p.primary, letterSpacing = if (name.isEmpty()) 3.sp else 1.sp, maxLines = 1,
                    )
                }
                if (RecorderState.recording) {
                    Text(
                        tr(if (RecorderState.paused) "Paused" else "● Recording"),
                        fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(end = 8.dp).border(1.dp, p.primary.copy(alpha = 0.5f), CircleShape)
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                }
                ThemeToggle()
            }
        }
        RecorderState.message?.let { GlowCard { Text(it) } }
        Updater.available?.let { GlowCard { UpdateCard() } }
        if (remote.banner.isNotBlank()) {
            val link = remote.bannerLink
            GlowCard(if (link.isEmpty()) Modifier else Modifier.clickable { openLink(context, link) }) {
                Text(remote.banner, fontWeight = FontWeight.SemiBold)
            }
        }
        TintCard(Teal) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_phone), null, tint = p.primary)
                Spacer(Modifier.width(10.dp))
                Text("MY DEVICE", fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp, color = p.primary)
            }
            Phone3D(p.primary, Modifier.fillMaxWidth().height(190.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Spec("Model", device.model, Modifier.fillMaxWidth())
                Spec("Processor", device.cpu, Modifier.fillMaxWidth())
                listOf(
                    ("Display" to device.display) to ("Refresh" to device.refresh),
                    ("OS" to device.os) to ("RAM" to device.ram),
                ).forEach { (left, right) ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Spec(left.first, left.second, Modifier.weight(1f))
                        Spec(right.first, right.second, Modifier.weight(1f))
                    }
                }
            }
        }
        FeatureCard(
            Orange, R.drawable.ic_record, remote.record.title.ifBlank { "SCREEN RECORD" },
            remote.record.subtitle.ifBlank { "Full screen or a single app" },
            listOf(tr("Up to %sp", config.shortSide), "${config.fps} FPS", "${config.mbps} Mbps"),
            if (RecorderState.recording) "OPEN RECORDING CONTROLS  →" else "SET UP & RECORD  →", onRecord,
        )
        FeatureCard(
            Purple, R.drawable.ic_mic, remote.audio.title.ifBlank { "AUDIO SOURCE" },
            remote.audio.subtitle.ifBlank { "Game sound, your voice, or both" },
            listOf(config.audio.label), "CHOOSE AUDIO  →", onAudio,
        )
        FeatureCard(
            Teal, R.drawable.ic_videos, remote.videos.title.ifBlank { "MY VIDEOS" },
            remote.videos.subtitle.ifBlank { "Play and share your recordings" },
            listOf(tr("%s free", free)), "OPEN VIDEOS  →", onVideos,
        )
        remote.links.filter { it.onHome }.forEach { link ->
            GradientButton(link.title, p.primary, { openLink(context, link.url) })
        }
    }
}

/** Bottom bar with a raised Record button in the middle. */
@Composable
fun BottomBar(selected: Int, onSelect: (Int) -> Unit) {
    val p = LocalPreset.current
    val items = listOf(
        "Home" to R.drawable.ic_home, "Videos" to R.drawable.ic_videos, "Record" to R.drawable.ic_record,
        "Tools" to R.drawable.ic_tools, "Settings" to R.drawable.ic_settings,
    )
    val shape = RoundedCornerShape(28.dp)
    Row(
        Modifier.fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 8.dp)
            .shadow(if (p.plain) 0.dp else 16.dp, shape, clip = false, ambientColor = p.primary, spotColor = p.primary)
            .background(p.surface.compositeOver(p.backgroundTop), shape)
            .border(
                1.dp,
                if (p.plain) SolidColor(Color.Transparent)
                else Brush.linearGradient(listOf(p.secondary, p.primary.copy(alpha = 0.2f), p.secondary)),
                shape,
            )
            .height(68.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { i, (name, icon) ->
            val active = selected == i
            val color by animateColorAsState(if (active) p.primary else p.muted, label = "tint")
            val pill by animateColorAsState(if (active) p.secondary.copy(alpha = 0.28f) else Color.Transparent, label = "pill")
            val scale by animateFloatAsState(if (active) 1.08f else 1f, label = "scale")
            Column(
                Modifier.weight(1f).clickable(role = Role.Tab) { onSelect(i) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (i == 2) {
                    Box(
                        Modifier.offset(y = (-6).dp).scale(scale).size(56.dp)
                            .shadow(if (p.plain) 0.dp else 14.dp, CircleShape, ambientColor = p.secondary, spotColor = p.primary)
                            .background(
                                if (p.plain) SolidColor(p.primary)
                                else Brush.linearGradient(listOf(p.primary, lerp(p.primary, Purple, 0.6f))),
                                CircleShape,
                            )
                            .border(2.dp, p.secondary, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { Icon(painterResource(icon), "Record", Modifier.size(30.dp), tint = if (p.plain) p.onPrimary else Color.White) }
                } else {
                    Box(Modifier.clip(CircleShape).background(pill).padding(horizontal = 14.dp, vertical = 3.dp)) {
                        Icon(painterResource(icon), null, Modifier.scale(scale), tint = color)
                    }
                    Text(name, fontSize = 11.sp, color = color, fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Medium)
                }
            }
        }
    }
}

fun formatTime(ms: Long): String = DateUtils.formatElapsedTime(ms / 1000)
