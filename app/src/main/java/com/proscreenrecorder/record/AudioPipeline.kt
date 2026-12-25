package com.proscreenrecorder.record

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.os.Process
import android.util.Log
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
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
    private var reader: Thread? = null
    private class Captured(val data: ShortArray, val startUs: Long)
    /** Reading never waits for the encoder: chunks queue here. */
    private val captured = LinkedBlockingQueue<Captured>()
    @Volatile private var reading = true
    /** When the user pressed stop, on the monotonic clock; 0 while recording. */
    @Volatile private var stopAtUs = 0L

    /** Sound arrives late, so reading goes on this long after stop to collect the end of it. */
    private fun tailDone() = stopAtUs != 0L && System.nanoTime() / 1000 > stopAtUs + 1_500_000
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
            sources += openWithRetry("app sound") {
                AudioRecord.Builder()
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(bufferBytes)
                    .setAudioPlaybackCaptureConfig(capture)
                    .build()
            } to systemGain
        }
        if (mode.usesMic) {
            sources += openWithRetry("microphone") {
                AudioRecord.Builder()
                    .setAudioSource(MediaRecorder.AudioSource.MIC)
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(bufferBytes)
                    .build()
            } to micGain
        }

        val out = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, RATE, CHANNELS).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 160_000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, FRAMES * CHANNELS * 2)
        }
        codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        codec.configure(out, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
    }

    /** Android sometimes refuses a new audio input for a moment, so try a few times. */
    private fun openWithRetry(name: String, open: () -> AudioRecord): AudioRecord {
        repeat(5) { attempt ->
            val record = runCatching(open).getOrNull()
            if (record?.state == AudioRecord.STATE_INITIALIZED) return record
            record?.release()
            Log.w("PSR", "audio open failed for $name, attempt ${attempt + 1}")
            Thread.sleep(250)
        }
        sources.forEach { it.first.release() }
        error("Audio input unavailable ($name)")
    }

    fun start() {
        codec.start()
        sources.forEach { it.first.startRecording() }
        reader = thread(name = "audio-read") { read() }
        worker = thread(name = "audio") { loop() }
    }

    private fun read() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
        val size = FRAMES * CHANNELS
        val first = ShortArray(size)
        val second = ShortArray(size)
        val mixed = ShortArray(size)
        var last = System.nanoTime()
        var longestMs = 0L
        while (running && !tailDone()) {
            val n = fill(sources[0].first, first, size)
            if (n <= 0) continue
            val now = System.nanoTime()
            delivered = true
            longestMs = maxOf(longestMs, (now - last) / 1_000_000)
            last = now
            // The first source is app playback whenever the mode includes it.
            if (hasSystem && !systemHeard) systemHeard = (0 until n).any { first[it] != 0.toShort() }
            if (sources.size > 1) {
                second.fill(0)
                fill(sources[1].first, second, n)
                Pcm.mix(first, sources[0].second, second, sources[1].second, mixed, n)
            } else {
                Pcm.mix(first, sources[0].second, first, 0f, mixed, n)
            }
            captured.put(Captured(mixed.copyOf(n), now / 1000 - (n / CHANNELS) * 1_000_000L / RATE))
        }
        val room = sources[0].first.bufferSizeInFrames * 1000L / RATE
        Log.i("PSR", "audio read: longest wait $longestMs ms, buffer $room ms")
        reading = false
    }

    /**
     * Reads up to [count] samples without ever blocking inside Android, so that stopping stays
     * safe even when an input delivers nothing.
     */
    private fun fill(record: AudioRecord, into: ShortArray, count: Int): Int {
        var filled = 0
        while (running && !tailDone() && filled < count) {
            val n = record.read(into, filled, count - filled, AudioRecord.READ_NON_BLOCKING)
            if (n < 0) {
                Log.w("PSR", "audio read error $n")
                Thread.sleep(20)
                break
            }
            if (n == 0) Thread.sleep(5) else filled += n
        }
        return filled - filled % CHANNELS
    }

    /** True once any sound data, silent or not, has been received. */
    @Volatile var delivered = false
        private set

    private fun loop() {
        val silence = ShortArray(FRAMES * CHANNELS)
        val info = MediaCodec.BufferInfo()
        val timeline = AudioTimeline<ShortArray>(RATE)
        var lastPtsUs = 0L

        fun encode(slot: AudioTimeline.Slot<ShortArray>) {
            // Whatever belongs after the moment of stopping is left out.
            if (stopAtUs != 0L && slot.ptsUs >= stopAtUs) return
            if (slot.silence > 0) {
                // Sound was lost. Fill the hole with silence so players stay in sync.
                Log.w("PSR", "audio lost ${slot.silence * 1000 / RATE} ms")
                var done = 0L
                while (done < slot.silence) {
                    val count = minOf(slot.silence - done, FRAMES.toLong()).toInt()
                    clock.adjust(slot.silencePtsUs + done * 1_000_000 / RATE)?.let {
                        feed(silence, count * CHANNELS, it, 0)
                        drain(info, false)
                    }
                    done += count
                }
            }
            clock.adjust(slot.ptsUs)?.let {
                lastPtsUs = it
                feed(slot.data, slot.frames * CHANNELS, it, 0)
            }
            drain(info, false)
        }

        while (reading || captured.isNotEmpty()) {
            val chunk = captured.poll(20, TimeUnit.MILLISECONDS) ?: continue
            timeline.add(chunk.data, chunk.data.size / CHANNELS, chunk.startUs).forEach(::encode)
        }
        timeline.flush().forEach(::encode)
        val end = clock.adjust(if (stopAtUs != 0L) stopAtUs else System.nanoTime() / 1000) ?: lastPtsUs
        Log.i("PSR", "audio lag at end ${timeline.lagUs / 1000} ms, ends ${(end - lastPtsUs) / 1000} ms before stop")
        feed(silence, 0, maxOf(end, lastPtsUs), MediaCodec.BUFFER_FLAG_END_OF_STREAM)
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

    fun stop(atUs: Long) {
        stopAtUs = atUs
        reader?.join(2500)
        running = false
        reader?.join(1000)
        reading = false
        worker?.join(3000)
        sources.forEach { (record, _) ->
            runCatching { record.stop() }
            record.release()
        }
        runCatching { codec.stop() }
        codec.release()
    }
}
