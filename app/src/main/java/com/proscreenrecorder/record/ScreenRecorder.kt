package com.proscreenrecorder.record

import android.content.Context
import android.graphics.Point
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.projection.MediaProjection
import android.os.Bundle
import android.view.Surface
import android.view.Display
import java.io.File
import kotlin.concurrent.thread
import kotlin.math.roundToInt

class ScreenRecorder(
    private val context: Context,
    private val projection: MediaProjection,
    private val config: RecordConfig,
    private val file: File,
) {
    private val clock = PauseClock()
    private lateinit var codec: MediaCodec
    private lateinit var muxer: Muxer
    private lateinit var surface: Surface
    private var display: VirtualDisplay? = null
    private var audio: AudioPipeline? = null
    private var worker: Thread? = null
    @Volatile private var stopRequestedAt = 0L
    @Volatile private var needKeyFrame = false

    private fun screenBounds(): Rect {
        val display = context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        val size = Point()
        @Suppress("DEPRECATION")
        display.getRealSize(size)
        return Rect(0, 0, size.x, size.y)
    }

    /** Returns a message when the requested settings had to be changed. */
    fun start(): String? {
        val metrics = screenBounds()
        val density = context.resources.configuration.densityDpi
        codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        val caps = codec.codecInfo.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC).videoCapabilities

        fun sizeFor(shortSide: Int): Pair<Int, Int> {
            val scale = minOf(1f, shortSide.toFloat() / minOf(metrics.width(), metrics.height()))
            fun align(v: Int, a: Int) = ((v * scale) / a).roundToInt() * a
            return align(metrics.width(), maxOf(2, caps.widthAlignment)) to
                align(metrics.height(), maxOf(2, caps.heightAlignment))
        }

        val candidates = listOf(config.shortSide, 1080, 720, 480).filter { it <= config.shortSide }.distinct()
        val rates = listOf(config.fps, 30).filter { it <= config.fps }.distinct()
        val choice = candidates.asSequence()
            .flatMap { side -> rates.asSequence().map { side to it } }
            .firstOrNull { (side, fps) ->
                val (w, h) = sizeFor(side)
                caps.areSizeAndRateSupported(w, h, fps.toDouble())
            }
        if (choice == null) {
            codec.release()
            error("This device's encoder supports none of the available sizes")
        }
        val (side, fps) = choice
        val (width, height) = sizeFor(side)

        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, caps.bitrateRange.clamp(config.mbps * 1_000_000))
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setFloat(MediaFormat.KEY_MAX_FPS_TO_ENCODER, fps.toFloat())
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            setLong(MediaFormat.KEY_REPEAT_PREVIOUS_FRAME_AFTER, 1_000_000L / fps)
        }
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        surface = codec.createInputSurface()
        muxer = Muxer(file, if (config.audio == AudioMode.NONE) 1 else 2)
        if (config.audio != AudioMode.NONE) {
            audio = AudioPipeline(projection, config.audio, config.micGain, config.systemGain, muxer, clock)
        }
        codec.start()
        display = projection.createVirtualDisplay(
            "ProScreenRecorder", width, height, density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, surface, null, null,
        )
        worker = thread(name = "video") { drain() }
        audio?.start()

        return if (side != config.shortSide || fps != config.fps) {
            "Encoder limit: recording at ${width}x$height, $fps FPS"
        } else {
            null
        }
    }

    fun pause() = clock.pause(System.nanoTime() / 1000)

    fun resume() {
        needKeyFrame = true
        clock.resume(System.nanoTime() / 1000)
        codec.setParameters(Bundle().apply { putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0) })
        // Re-attach so a static screen still produces a fresh frame.
        display?.surface = null
        display?.surface = surface
    }

    private fun drain() {
        val info = MediaCodec.BufferInfo()
        var track = -1
        while (true) {
            val index = codec.dequeueOutputBuffer(info, 10_000)
            if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                track = muxer.addTrack(codec.outputFormat)
            } else if (index >= 0) {
                val config = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                val key = info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME != 0
                val pts = clock.adjust(info.presentationTimeUs)
                // After a pause, restart on a key frame so the video stays decodable.
                if (!config && info.size > 0 && track >= 0 && pts != null && (!needKeyFrame || key)) {
                    needKeyFrame = false
                    info.presentationTimeUs = pts
                    muxer.write(track, codec.getOutputBuffer(index)!!, info)
                }
                codec.releaseOutputBuffer(index, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
            }
            if (stopRequestedAt != 0L && System.nanoTime() - stopRequestedAt > 2_000_000_000L) return
        }
    }

    /** Finalises the file. Returns false if nothing usable was written. */
    fun stop(): Boolean {
        // A static screen sends no new frames, so the video would end early. Ask for a last one.
        runCatching {
            display?.surface = null
            display?.surface = surface
            Thread.sleep(200)
        }
        stopRequestedAt = System.nanoTime()
        audio?.stop()
        runCatching { codec.signalEndOfInputStream() }
        worker?.join(4000)
        display?.release()
        runCatching { codec.stop() }
        codec.release()
        surface.release()
        return muxer.close()
    }
}
