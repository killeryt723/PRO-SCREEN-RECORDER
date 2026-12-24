package com.proscreenrecorder.data

import android.app.ActivityManager
import android.content.Context
import android.graphics.Point
import android.hardware.display.DisplayManager
import android.media.MediaCodecList
import android.media.MediaFormat
import android.os.Build
import android.view.Display
import java.util.Locale
import kotlin.math.roundToInt

/** Specifications read from the phone this app is running on. */
data class DeviceInfo(
    val model: String,
    val display: String,
    val cpu: String,
    val refresh: String,
    val ram: String,
    val os: String,
) {
    companion object {
        fun read(context: Context): DeviceInfo {
            val screen = context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
            val size = Point()
            @Suppress("DEPRECATION")
            screen.getRealSize(size)
            val memory = ActivityManager.MemoryInfo()
            context.getSystemService(ActivityManager::class.java).getMemoryInfo(memory)
            val soc = if (Build.VERSION.SDK_INT >= 31) {
                listOf(Build.SOC_MANUFACTURER, Build.SOC_MODEL).filter { it != Build.UNKNOWN }.joinToString(" ")
            } else {
                ""
            }
            val maker = Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
            return DeviceInfo(
                model = if (Build.MODEL.startsWith(maker, true)) Build.MODEL else "$maker ${Build.MODEL}",
                display = "${size.x} x ${size.y}",
                cpu = soc.ifBlank { Build.HARDWARE },
                refresh = "${screen.refreshRate.roundToInt()} Hz",
                // Android reports usable memory, which is a little under the advertised figure.
                ram = String.format(Locale.US, "%.1f GB usable", memory.totalMem / 1_073_741_824.0),
                os = "Android ${Build.VERSION.RELEASE}",
            )
        }

        /** Which common recording sizes a hardware or software encoder accepts. */
        fun encoderSupport(mime: String = MediaFormat.MIMETYPE_VIDEO_AVC): List<Pair<String, Boolean>> {
            val encoders = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
                .filter { info -> info.isEncoder && info.supportedTypes.any { it.equals(mime, true) } }
                .map { it.getCapabilitiesForType(mime).videoCapabilities }
            return listOf(Triple(720, 1280, 30), Triple(720, 1280, 60), Triple(1080, 1920, 30), Triple(1080, 1920, 60))
                .map { (short, long, fps) ->
                    "${short}p $fps FPS" to encoders.any {
                        it.areSizeAndRateSupported(long, short, fps.toDouble()) ||
                            it.areSizeAndRateSupported(short, long, fps.toDouble())
                    }
                }
        }
    }
}
