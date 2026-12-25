package com.proscreenrecorder.record

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.AudioTimestamp
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.os.Process
import android.util.Log
import kotlin.concurrent.thread

private const val RATE = 48_000
private const val CHANNELS = 2
private const val FRAMES = 1024

/** Captures system and/or microphone audio and encodes it to AAC. */
@SuppressLint("MissingPermission") // The service checks RECORD_AUDIO first.
class AudioPipeline(
    projection: MediaProjection,
    mode: AudioMode,
    private val micGain: Float,
    private val systemGain: Float,
    private val muxer: Muxer,
    private val clock: PauseClock,
) {
    private val sources = mutableListOf<Pair<AudioRecord, Float>>()
    private val codec: MediaCodec
    @Volatile private var running = true
    /** Set once app playback delivers anything other than digital silence. */
    @Volatile var systemHeard = false
        private set
    private val hasSystem = mode.usesSystem
    private var worker: Thread? = null
    private var track = -1

    init {
        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(RATE)
            .setChannelMask(AudioFormat.CHANNEL_IN_STEREO)
            .build()
        // Room for two seconds: a rotation can stall the phone, and a small buffer loses sound.
        val bufferBytes = maxOf(
            AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_STEREO, AudioFormat.ENCODING_PCM_16BIT) * 4,
            RATE * CHANNELS * 2 * 2,
        )

        if (mode.usesSystem) {
            val capture = AudioPlaybackCaptureConfiguration.Builder(projection)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                .addMatchingUsage(AudioAttributes.USAGE_GAME)
                .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                .build()
            sources += AudioRecord.Builder()
                .setAudioFormat(format)
                .setBufferSizeInBytes(bufferBytes)
                .setAudioPlaybackCaptureConfig(capture)
                .build() to systemGain
        }
        if (mode.usesMic) {
            sources += AudioRecord.Builder()
                .setAudioSource(MediaRecorder.AudioSource.MIC)
                .setAudioFormat(format)
                .setBufferSizeInBytes(bufferBytes)
                .build() to micGain
        }
        val failed = sources.indexOfFirst { it.first.state != AudioRecord.STATE_INITIALIZED }
        check(failed < 0) { "Audio input unavailable (${if (mode.usesSystem && failed == 0) "app sound" else "microphone"})" }

        val out = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, RATE, CHANNELS).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 160_000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, FRAMES * CHANNELS * 2)
        }
        codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        codec.configure(out, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
    }

    fun start() {
        codec.start()
        sources.forEach { it.first.startRecording() }
        worker = thread(name = "audio") { loop() }
    }

    private fun loop() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
        val silence = ShortArray(FRAMES * CHANNELS)
        val size = FRAMES * CHANNELS
        val first = ShortArray(size)
        val second = ShortArray(size)
        val mixed = ShortArray(size)
        val info = MediaCodec.BufferInfo()
        val stamp = AudioTimestamp()
        var framesRead = 0L
        var anchorUs = -1L
        var lastPtsUs = 0L

        while (running) {
            val n = sources[0].first.read(first, 0, size)
            if (n <= 0) break
            // The first source is app playback whenever the mode includes it.
            if (hasSystem && !systemHeard) systemHeard = (0 until n).any { first[it] != 0.toShort() }
            if (sources.size > 1) {
                second.fill(0)
                sources[1].first.read(second, 0, n)
                Pcm.mix(first, sources[0].second, second, sources[1].second, mixed, n)
            } else {
                Pcm.mix(first, sources[0].second, first, 0f, mixed, n)
            }

            // Time of the first frame in this chunk, on the same monotonic clock as the video.
            val frames = n / CHANNELS
            val estimate = if (
                sources[0].first.getTimestamp(stamp, AudioTimestamp.TIMEBASE_MONOTONIC) == AudioRecord.SUCCESS
            ) {
                stamp.nanoTime / 1000 - (stamp.framePosition - framesRead) * 1_000_000 / RATE
            } else {
                System.nanoTime() / 1000 - frames * 1_000_000L / RATE
            }
            val byCount = framesRead * 1_000_000 / RATE
            if (anchorUs < 0) anchorUs = estimate - byCount
            // Follow the sample count for smoothness; correct it slowly so it cannot drift.
            val error = estimate - (anchorUs + byCount)
            if (error > 200_000) {
                // Sound was lost. Fill the hole with silence so players stay in sync.
                Log.w("PSR", "audio lost ${error / 1000} ms")
                var missing = error * RATE / 1_000_000
                while (missing > 0 && running) {
                    val count = minOf(missing, FRAMES.toLong()).toInt()
                    clock.adjust(anchorUs + framesRead * 1_000_000 / RATE)?.let {
                        feed(silence, count * CHANNELS, it, 0)
                        drain(info, false)
                    }
                    framesRead += count
                    missing -= count
                }
            } else {
                anchorUs += if (error < -200_000) error else error / 100
            }
            val ptsCount = framesRead * 1_000_000 / RATE
            framesRead += frames

            clock.adjust(anchorUs + ptsCount)?.let {
                lastPtsUs = it
                feed(mixed, n, it, 0)
            }
            drain(info, false)
        }
        feed(mixed, 0, clock.adjust(System.nanoTime() / 1000) ?: lastPtsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
        drain(info, true)
    }

    private fun feed(data: ShortArray, count: Int, ptsUs: Long, flags: Int) {
        // Never drop a chunk: empty the encoder's output until it accepts the input.
        var index = codec.dequeueInputBuffer(10_000)
        val deadline = System.nanoTime() + 2_000_000_000L
        while (index < 0 && System.nanoTime() < deadline) {
            drain(MediaCodec.BufferInfo(), false)
            index = codec.dequeueInputBuffer(10_000)
        }
        if (index < 0) return
        val buffer = codec.getInputBuffer(index)!!
        buffer.clear()
        buffer.asShortBuffer().put(data, 0, count)
        codec.queueInputBuffer(index, 0, count * 2, ptsUs, flags)
    }

    private fun drain(info: MediaCodec.BufferInfo, untilEnd: Boolean) {
        val deadline = System.nanoTime() + 2_000_000_000L
        while (true) {
            val index = codec.dequeueOutputBuffer(info, if (untilEnd) 10_000 else 0)
            if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                track = muxer.addTrack(codec.outputFormat)
            } else if (index >= 0) {
                val config = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                if (!config && info.size > 0 && track >= 0) {
                    muxer.write(track, codec.getOutputBuffer(index)!!, info)
                }
                codec.releaseOutputBuffer(index, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
            } else if (!untilEnd || System.nanoTime() > deadline) {
                return
            }
        }
    }

    fun stop() {
        running = false
        worker?.join(3000)
        sources.forEach { (record, _) ->
            runCatching { record.stop() }
            record.release()
        }
        runCatching { codec.stop() }
        codec.release()
    }
}
