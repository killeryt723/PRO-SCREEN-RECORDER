package com.proscreenrecorder.record

import android.content.Context
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.projection.MediaProjection
import android.os.Bundle
import android.os.SystemClock
import android.view.Surface
import java.io.File
import kotlin.concurrent.thread

/**
 * Records one projection into one or more MP4 files. An MP4 video track has a fixed size,
 * so a change of orientation or app window size finishes the file and starts the next one.
 */
class ScreenRecorder(
    private val context: Context,
    private val projection: MediaProjection,
    private val config: RecordConfig,
    private val newFile: () -> File,
) {
    private var display: VirtualDisplay? = null
    private var segment: Segment? = null
    private var paused = false
    private var source = Size(0, 0)
    private val finished = mutableListOf<File>()
    private var systemHeard = false

    /** True when app sound was requested but only silence arrived. */
    val systemSilent get() = config.audio.usesSystem && !systemHeard

    /** Returns a message when the requested settings had to be changed. */
    @Synchronized
    fun start(width: Int, height: Int): String? {
        source = Size(width, height)
        val next = Segment(source)
        segment = next
        display = projection.createVirtualDisplay(
            "ProScreenRecorder", next.size.width, next.size.height,
            context.resources.configuration.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, next.surface, null, null,
        )
        next.run()
        return if (next.reduced) {
            "Encoder limit: recording at ${next.size.width}x${next.size.height}, ${next.fps} FPS"
        } else {
            null
        }
    }

    /** The captured screen or app window changed size. */
    @Synchronized
    fun resize(width: Int, height: Int) {
        val target = display ?: return
        if (width <= 0 || height <= 0 || sameShape(source, Size(width, height))) return
        source = Size(width, height)
        target.surface = null
        segment?.let { close(it, keepShort = false) }
        segment = null
        val next = Segment(source)
        segment = next
        target.resize(next.size.width, next.size.height, context.resources.configuration.densityDpi)
        target.surface = next.surface
        next.run()
    }

    @Synchronized
    fun pause() {
        paused = true
        segment?.clock?.pause(System.nanoTime() / 1000)
    }

    @Synchronized
    fun resume() {
        paused = false
        val s = segment ?: return
        s.needKeyFrame = true
        s.clock.resume(System.nanoTime() / 1000)
        s.codec.setParameters(Bundle().apply { putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0) })
        // Re-attach so a static screen still produces a fresh frame.
        display?.surface = null
        display?.surface = s.surface
    }

    /** Finalises and returns every usable file. */
    @Synchronized
    fun stop(): List<File> {
        segment?.let { close(it, keepShort = finished.isEmpty()) }
        segment = null
        display?.release()
        display = null
        return finished.toList()
    }

    private fun close(s: Segment, keepShort: Boolean) {
        val ok = s.finish()
        // Very short pieces appear while a rotation or app switch is still settling.
        if (ok && (keepShort || SystemClock.elapsedRealtime() - s.startedAt > 1500)) finished += s.file
        else s.file.delete()
    }

    private fun sameShape(a: Size, b: Size): Boolean {
        val ratio = (a.width.toFloat() / a.height) / (b.width.toFloat() / b.height)
        return ratio > 0.97f && ratio < 1.03f
    }

    private inner class Segment(input: Size) {
        val file = newFile()
        val clock = PauseClock()
        val codec: MediaCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        val size: Size
        val fps: Int
        val reduced: Boolean
        val surface: Surface
        val startedAt = SystemClock.elapsedRealtime()
        @Volatile var needKeyFrame = false
        @Volatile private var stopRequestedAt = 0L
        private val muxer: Muxer
        private var audio: AudioPipeline? = null
        private var worker: Thread? = null
        private var videoTrack = -1

        init {
            val caps = codec.codecInfo.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC).videoCapabilities
            val rates = listOf(config.fps, 30).filter { it <= config.fps }.distinct()
            val wanted = minOf(config.shortSide, minOf(input.width, input.height))
            // Step down gently, so an encoder limit costs as little resolution as possible.
            val choice = generateSequence(wanted) { it - 16 }.takeWhile { it >= minOf(wanted, 240) }
                .flatMap { side -> rates.asSequence().map { fps -> side to fps } }
                .map { (side, fps) ->
                    VideoSize.scale(input, side, caps.widthAlignment, caps.heightAlignment) to fps
                }
                .firstOrNull { (s, fps) -> caps.areSizeAndRateSupported(s.width, s.height, fps.toDouble()) }
            if (choice == null) {
                codec.release()
                error("This device's encoder supports none of the available sizes")
            }
            size = choice.first
            fps = choice.second
            reduced = minOf(size.width, size.height) < wanted - 16 || fps != config.fps

            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, size.width, size.height).apply {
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
        }

        fun run() {
            if (paused) clock.pause(System.nanoTime() / 1000)
            codec.start()
            worker = thread(name = "video") { drain() }
            audio?.start()
        }

        private fun drain() {
            val info = MediaCodec.BufferInfo()
            while (true) {
                val index = codec.dequeueOutputBuffer(info, 10_000)
                if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    videoTrack = muxer.addTrack(codec.outputFormat)
                } else if (index >= 0) {
                    val codecConfig = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                    val key = info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME != 0
                    val pts = clock.adjust(info.presentationTimeUs)
                    // After a pause, restart on a key frame so the video stays decodable.
                    if (!codecConfig && info.size > 0 && videoTrack >= 0 && pts != null && (!needKeyFrame || key)) {
                        needKeyFrame = false
                        info.presentationTimeUs = pts
                        muxer.write(videoTrack, codec.getOutputBuffer(index)!!, info)
                    }
                    codec.releaseOutputBuffer(index, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                }
                if (stopRequestedAt != 0L && System.nanoTime() - stopRequestedAt > 2_000_000_000L) return
            }
        }

        fun finish(): Boolean {
            stopRequestedAt = System.nanoTime()
            audio?.let {
                it.stop()
                systemHeard = systemHeard || it.systemHeard
            }
            runCatching { codec.signalEndOfInputStream() }
            worker?.join(4000)
            // A static screen sends no frames, so state how long the last one stays on screen.
            muxer.endTrack(videoTrack, clock.endAt(stopRequestedAt / 1000))
            runCatching { codec.stop() }
            codec.release()
            surface.release()
            return muxer.close()
        }
    }
}
