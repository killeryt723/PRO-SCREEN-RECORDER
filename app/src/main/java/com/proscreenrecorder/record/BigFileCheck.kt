package com.proscreenrecorder.record

import android.content.Context
import android.graphics.Color
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.util.Log
import com.proscreenrecorder.data.Library
import java.nio.ByteBuffer

/**
 * CI only (debug builds with a flag set through adb): writes a video larger than 4 GB with the
 * recorder's own muxer, one second per frame, reads every frame back and moves it to the Gallery.
 */
object BigFileCheck {
    private const val FRAME = 1_000_000

    fun run(context: Context, frames: Int) {
        val result = runCatching { verify(context, frames) }
        Log.i("PSR_BIG", result.fold({ "PASS $it" }, { "FAIL $it" }))
    }

    private fun verify(context: Context, frames: Int): String {
        val (format, key) = keyFrame()
        val library = Library(context)
        val file = library.newFile()
        val muxer = Muxer(file, 1)
        val track = muxer.addTrack(format)
        val sample = ByteBuffer.allocateDirect(FRAME)
        sample.put(key)
        // Padding and markers avoid zero bytes: 00 00 00 01 would be read as the start of a new H.264 unit.
        while (sample.hasRemaining()) sample.put(-1)
        for (i in 0 until frames) {
            sample.clear()
            sample.putLong(FRAME - 8, marker(i))
            val info = MediaCodec.BufferInfo().apply { set(0, FRAME, i * 1_000_000L, MediaCodec.BUFFER_FLAG_KEY_FRAME) }
            muxer.write(track, sample, info)
            // Do not let samples pile up in memory faster than the disk takes them.
            var waited = 0
            while (muxer.bytesWritten - file.length() > 100L * FRAME && waited++ < 500) Thread.sleep(20)
        }
        check(muxer.close()) { "the file could not be finalised" }
        val size = file.length()
        check(size > 1L shl 32) { "only $size bytes" }

        val reader = MediaExtractor()
        reader.setDataSource(file.path)
        reader.selectTrack(0)
        val read = ByteBuffer.allocateDirect(FRAME * 2)
        var count = 0
        var lastUs = 0L
        while (true) {
            val n = reader.readSampleData(read, 0)
            if (n < 0) break
            check(n >= 8 && read.getLong(n - 8) == marker(count)) { "frame $count of $frames is damaged" }
            lastUs = reader.sampleTime
            count++
            reader.advance()
        }
        reader.release()
        check(count == frames) { "$count of $frames frames read back" }

        library.moveToGallery(file)
        val saved = library.list().single { it.name == file.name }
        check(saved.sizeBytes == size) { "Gallery copy has ${saved.sizeBytes} of $size bytes" }
        library.delete(saved)
        return "$size bytes, $count frames, ${lastUs / 60_000_000} minutes"
    }

    /** The frame number in eight bytes, seven bits each, with the top bit always set. */
    private fun marker(i: Int): Long =
        (0 until 8).fold(0L) { value, k -> value or ((((i.toLong() shr (7 * k)) and 0x7F) or 0x80) shl (8 * k)) }

    /** A real H.264 key frame and its format, from this device's encoder. */
    private fun keyFrame(): Pair<MediaFormat, ByteArray> {
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        codec.configure(
            MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, 320, 240).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, 500_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, 30)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            },
            null, null, MediaCodec.CONFIGURE_FLAG_ENCODE,
        )
        val surface = codec.createInputSurface()
        codec.start()
        try {
            val info = MediaCodec.BufferInfo()
            var format: MediaFormat? = null
            repeat(300) {
                surface.lockHardwareCanvas().also { it.drawColor(Color.BLUE); surface.unlockCanvasAndPost(it) }
                val index = codec.dequeueOutputBuffer(info, 20_000)
                if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) format = codec.outputFormat
                if (index >= 0) {
                    val key = info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME != 0
                    val bytes = ByteArray(info.size)
                    codec.getOutputBuffer(index)!!.apply { position(info.offset) }.get(bytes)
                    codec.releaseOutputBuffer(index, false)
                    if (key && format != null) return format!! to bytes
                }
            }
            error("the encoder gave no key frame")
        } finally {
            codec.stop()
            codec.release()
            surface.release()
        }
    }
}
