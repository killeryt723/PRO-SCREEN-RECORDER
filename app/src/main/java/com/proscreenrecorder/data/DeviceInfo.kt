package com.proscreenrecorder.data

import android.app.ActivityManager
import android.content.Context
import android.graphics.Point
import android.hardware.display.DisplayManager
import android.media.MediaCodecList
import android.media.MediaFormat
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES20
import android.os.PowerManager
import android.provider.Settings
import com.proscreenrecorder.record.Orientation
import com.proscreenrecorder.record.RecordConfig
import java.io.File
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
            val chip = if (Build.VERSION.SDK_INT >= 31) {
                ChipNames.name(Build.SOC_MANUFACTURER, Build.SOC_MODEL, Build.HARDWARE)
            } else {
                ChipNames.name("", "", Build.HARDWARE)
            }
            // The panel's fastest mode; the current rate drops to save battery on many phones.
            val hertz = screen.supportedModes.maxOfOrNull { it.refreshRate } ?: screen.refreshRate
            val maker = Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
            return DeviceInfo(
                model = modelName(context, maker),
                display = "${size.x} x ${size.y}",
                cpu = chip,
                refresh = "${hertz.roundToInt()} Hz",
                // Android reports usable memory, which is a little under the advertised figure.
                ram = ramText(memory),
                os = "Android ${Build.VERSION.RELEASE}",
            )
        }

        /** The sales name when the phone reports one (Build.MODEL is often only a code). */
        private fun modelName(context: Context, maker: String): String {
            val code = if (Build.MODEL.startsWith(maker, true)) Build.MODEL else "$maker ${Build.MODEL}"
            val named = Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME)
            return if (named.isNullOrBlank() || named.equals(Build.MODEL, true)) code else "$named (${Build.MODEL})"
        }

        private fun ramText(memory: ActivityManager.MemoryInfo): String {
            val usable = String.format(Locale.US, "%.1f GB usable", memory.totalMem / 1_073_741_824.0)
            if (Build.VERSION.SDK_INT < 34 || memory.advertisedMem <= 0) return usable
            return "${(memory.advertisedMem / 1_000_000_000.0).roundToInt()} GB ($usable)"
        }

        /** High bitrate and the screen's own resolution; 30 FPS keeps long games stable. */
        fun recommended(context: Context, current: RecordConfig): RecordConfig {
            val size = Point()
            @Suppress("DEPRECATION")
            context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY).getRealSize(size)
            val short = minOf(size.x, size.y)
            val side = listOf(720, 1080, 1440).firstOrNull { it >= short } ?: 1440
            return current.copy(
                shortSide = side, fps = 30, mbps = if (side >= 1440) 24 else 16,
                orientation = Orientation.SQUARE, singleApp = false,
            )
        }

        /** Available and total memory in bytes. */
        fun memory(context: Context): Pair<Long, Long> {
            val info = ActivityManager.MemoryInfo()
            context.getSystemService(ActivityManager::class.java).getMemoryInfo(info)
            return info.availMem to info.totalMem
        }

        fun details(context: Context): List<Pair<String, String>> {
            val cores = Runtime.getRuntime().availableProcessors()
            val maxKhz = (0 until cores).mapNotNull { core ->
                runCatching {
                    File("/sys/devices/system/cpu/cpu$core/cpufreq/cpuinfo_max_freq").readText().trim().toLong()
                }.getOrNull()
            }.maxOrNull()?.takeIf { it >= 100_000 } // some devices report a placeholder
            val thermal = when (context.getSystemService(PowerManager::class.java).currentThermalStatus) {
                PowerManager.THERMAL_STATUS_NONE -> "Normal"
                PowerManager.THERMAL_STATUS_LIGHT -> "Slightly warm"
                PowerManager.THERMAL_STATUS_MODERATE -> "Warm"
                else -> "Hot"
            }
            val hardware = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
                .filter { it.isEncoder && it.isHardwareAccelerated }
                .flatMap { it.supportedTypes.toList() }
                .filter { it.startsWith("video/") }
                .map { it.removePrefix("video/").uppercase() }
                .distinct()
            return listOf(
                "CPU cores" to cores.toString(),
                "Max clock" to (maxKhz?.let { String.format(Locale.US, "%.2f GHz", it / 1_000_000.0) } ?: "Not reported"),
                "Architecture" to (Build.SUPPORTED_ABIS.firstOrNull() ?: "Unknown"),
                "GPU" to (gpuName() ?: "Not reported"),
                "Thermal" to thermal,
                "Hardware encoders" to hardware.joinToString().ifEmpty { "None reported" },
            )
        }

        /** Reads the renderer name through a tiny off-screen GL context. */
        private fun gpuName(): String? = runCatching {
            val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            val version = IntArray(2)
            EGL14.eglInitialize(display, version, 0, version, 1)
            val configs = arrayOfNulls<EGLConfig>(1)
            val count = IntArray(1)
            val wanted = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT, EGL14.EGL_NONE,
            )
            EGL14.eglChooseConfig(display, wanted, 0, configs, 0, 1, count, 0)
            val gl = EGL14.eglCreateContext(
                display, configs[0], EGL14.EGL_NO_CONTEXT,
                intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0,
            )
            val surface = EGL14.eglCreatePbufferSurface(
                display, configs[0], intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0,
            )
            EGL14.eglMakeCurrent(display, surface, surface, gl)
            val name = GLES20.glGetString(GLES20.GL_RENDERER)
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            EGL14.eglDestroySurface(display, surface)
            EGL14.eglDestroyContext(display, gl)
            name
        }.getOrNull()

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
