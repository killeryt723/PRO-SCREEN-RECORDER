package com.proscreenrecorder.record

import com.proscreenrecorder.ui.tr
import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.Bundle
import android.os.Handler
import android.util.Log
import android.view.Surface
import java.io.File
import kotlin.concurrent.thread

/**
 * Records one session into one MP4. The canvas and encoder never change: when the phone rotates
 * or the app window changes size, Android scales the picture to fit inside the canvas,
 * keeping its aspect ratio and leaving the unused area black.
 */
class ScreenRecorder(
    private val context: Context,
    private val projection: MediaProjection,
    private val config: RecordConfig,
    private val file: File,
) {
    private var display: VirtualDisplay? = null
    private var encoding: Encoding? = null
    private var paused = false
    private var systemHeard = false
    private var audioMissing = false

    /** True when audio was requested but the phone delivered none at all. */
    val noAudio get() = audioMissing

    /** Encoded bytes in the file so far. */
    val bytesWritten get() = encoding?.bytesWritten ?: 0L

    /** True when app sound was requested but only silence arrived. */
    val systemSilent get() = config.audio.usesSystem && !systemHeard

    /** Returns a message when the requested settings had to be changed. */
    @Synchronized
    fun start(canvas: Size, shortSide: Int): String? {
        val next = Encoding(canvas, shortSide)
        encoding = next
        display = projection.createVirtualDisplay(
            "ProScreenRecorder", next.size.width, next.size.height,
            context.resources.configuration.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, next.surface, null, null,
        )
        next.run()
        return if (next.reduced) {
            tr("Encoder limit: recording at %s, %s FPS", "${next.size.width}x${next.size.height}", next.fps)
        } else {
            null
        }
    }

    @Synchronized
    fun pause() {
        paused = true
        encoding?.clock?.pause(System.nanoTime() / 1000)
    }

    @Synchronized
    fun resume() {
        paused = false
        val s = encoding ?: return
        s.needKeyFrame = true
        s.clock.resume(System.nanoTime() / 1000)
        s.codec.setParameters(Bundle().apply { putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0) })
        // Re-attach so a static screen still produces a fresh frame.
        display?.surface = null
        display?.surface = s.surface
    }

    /**
     * One frame of the session for a screenshot. The same virtual display is pointed at an image
     * for a moment and then back at the encoder, so no second capture permission is needed.
     */
    @Synchronized
    fun screenshot(screen: Size, main: Handler, done: (Bitmap?) -> Unit) {
        val s = encoding
        val target = display
        if (s == null || target == null) return done(null)
        val reader = ImageReader.newInstance(s.size.width, s.size.height, PixelFormat.RGBA_8888, 2)
        var finished = false
        fun finish(bitmap: Bitmap?) {
            if (finished) return
            finished = true
            synchronized(this) { if (encoding === s) display?.surface = s.surface }
            reader.setOnImageAvailableListener(null, null)
            reader.close()
            done(bitmap)
        }
        reader.setOnImageAvailableListener({ source ->
            if (finished) return@setOnImageAvailableListener
            val image = source.acquireLatestImage() ?: return@setOnImageAvailableListener
            val bitmap = runCatching {
                val plane = image.planes[0]
                val padded = Bitmap.createBitmap(plane.rowStride / plane.pixelStride, image.height, Bitmap.Config.ARGB_8888)
                padded.copyPixelsFromBuffer(plane.buffer)
                // Leave out the black bars around a screen that does not fill the canvas.
                val scale = minOf(image.width / screen.width.toFloat(), image.height / screen.height.toFloat())
                val width = (screen.width * scale).toInt().coerceIn(1, image.width)
                val height = (screen.height * scale).toInt().coerceIn(1, image.height)
                Bitmap.createBitmap(padded, (image.width - width) / 2, (image.height - height) / 2, width, height)
            }.getOrNull()
            image.close()
            finish(bitmap)
        }, main)
        target.surface = reader.surface
        main.postDelayed({ finish(null) }, 1000)
    }

    /** Finalises the file. Returns false if nothing usable was written. */
    @Synchronized
    fun stop(): Boolean {
        val ok = encoding?.finish() ?: false
        encoding = null
        display?.release()
        display = null
        return ok
    }

    private inner class Encoding(input: Size, shortSide: Int) {
        val clock = PauseClock()
        val codec: MediaCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        val size: Size
        val fps: Int
        val reduced: Boolean
        val surface: Surface
        @Volatile var needKeyFrame = false
        @Volatile private var stopRequestedAt = 0L
        private val muxer: Muxer
        val bytesWritten get() = muxer.bytesWritten
        private var audio: AudioPipeline? = null
        private var worker: Thread? = null
        private var videoTrack = -1

        init {
            val caps = codec.codecInfo.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC).videoCapabilities
            val rates = listOf(config.fps, 30).filter { it <= config.fps }.distinct()
            val wanted = minOf(shortSide, minOf(input.width, input.height))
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
            var waitingSince = System.nanoTime()
            var frames = 0
            var retries = 0
            while (true) {
                // A new virtual display sometimes delivers nothing while the screen looks unchanged.
                if (frames == 0 && retries < 3 && stopRequestedAt == 0L &&
                    System.nanoTime() - waitingSince > 700_000_000L
                ) {
                    Log.w("PSR", "no video yet, attaching the surface again")
                    display?.surface = null
                    display?.surface = surface
                    waitingSince = System.nanoTime()
                    retries++
                }
                val index = codec.dequeueOutputBuffer(info, 10_000)
                if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    videoTrack = muxer.addTrack(codec.outputFormat)
                } else if (index >= 0) {
                    val codecConfig = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                    val key = info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME != 0
                    val pts = clock.adjust(info.presentationTimeUs)
                    if (!codecConfig && info.size > 0) frames++
                    // After a pause, restart on a key frame so the video stays decodable.
                    if (!codecConfig && info.size > 0 && videoTrack >= 0 && pts != null && (!needKeyFrame || key) &&
                        !afterStop(info.presentationTimeUs)
                    ) {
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

        /** Frames drawn while the end of the audio is still being collected. */
        private fun afterStop(rawUs: Long) = stopRequestedAt != 0L && rawUs > stopRequestedAt / 1000

        fun finish(): Boolean {
            stopRequestedAt = System.nanoTime()
            audio?.let {
                it.stop(stopRequestedAt / 1000)
                systemHeard = systemHeard || it.systemHeard
                audioMissing = !it.delivered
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
