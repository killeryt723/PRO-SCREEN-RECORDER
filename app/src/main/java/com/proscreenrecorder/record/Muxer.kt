package com.proscreenrecorder.record

import android.media.MediaCodec
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.nio.ByteBuffer

/** Thread-safe MediaMuxer that holds samples until every expected track has a format. */
class Muxer(file: File, private val expectedTracks: Int) {
    private class Pending(val track: Int, val data: ByteBuffer, val info: MediaCodec.BufferInfo)

    private val muxer = MediaMuxer(file.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    private val pending = mutableListOf<Pending>()
    private val lastPts = HashMap<Int, Long>()
    private var tracks = 0
    private var started = false
    var samplesWritten = 0
        private set
    @Volatile var bytesWritten = 0L
        private set

    @Synchronized
    fun addTrack(format: MediaFormat): Int {
        val id = muxer.addTrack(format)
        if (++tracks == expectedTracks) {
            muxer.start()
            started = true
            pending.forEach { write(it.track, it.data, it.info) }
            pending.clear()
        }
        return id
    }

    @Synchronized
    fun write(track: Int, buffer: ByteBuffer, info: MediaCodec.BufferInfo) {
        buffer.position(info.offset)
        buffer.limit(info.offset + info.size)
        if (!started) {
            val copy = ByteBuffer.allocateDirect(info.size).put(buffer)
            copy.flip()
            val i = MediaCodec.BufferInfo().apply { set(0, info.size, info.presentationTimeUs, info.flags) }
            pending += Pending(track, copy, i)
            return
        }
        // MediaMuxer rejects timestamps that do not increase within a track.
        val last = lastPts[track] ?: -1L
        if (info.presentationTimeUs <= last) info.presentationTimeUs = last + 1
        lastPts[track] = info.presentationTimeUs
        muxer.writeSampleData(track, buffer, info)
        samplesWritten++
        bytesWritten += info.size
    }

    /** An empty end-of-stream sample sets the duration of the track's last sample. */
    @Synchronized
    fun endTrack(track: Int, ptsUs: Long) {
        val last = lastPts[track] ?: return
        if (!started || ptsUs <= last) return
        val info = MediaCodec.BufferInfo().apply { set(0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM) }
        runCatching { muxer.writeSampleData(track, ByteBuffer.allocate(0), info) }
    }

    /** Returns true if the file was finalised with data. */
    @Synchronized
    fun close(): Boolean {
        var ok = false
        if (started && samplesWritten > 0) ok = runCatching { muxer.stop() }.isSuccess
        runCatching { muxer.release() }
        return ok
    }
}
