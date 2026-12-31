package com.proscreenrecorder.record

/** Removes paused time from monotonic timestamps (microseconds). */
class PauseClock {
    private val pauses = mutableListOf<LongArray>() // [start, end]

    @Synchronized
    fun pause(nowUs: Long) {
        if (pauses.lastOrNull()?.get(1) == Long.MAX_VALUE) return
        pauses += longArrayOf(nowUs, Long.MAX_VALUE)
    }

    @Synchronized
    fun resume(nowUs: Long) {
        val last = pauses.lastOrNull() ?: return
        if (last[1] == Long.MAX_VALUE) last[1] = nowUs
    }

    /** Timestamp with earlier pauses removed, or null if it falls inside a pause. */
    @Synchronized
    fun adjust(ptsUs: Long): Long? {
        var removed = 0L
        for ((start, end) in pauses) {
            if (ptsUs < start) break
            if (ptsUs < end) return null
            removed += end - start
        }
        return ptsUs - removed
    }

    /** End time of a recording stopped at [nowUs], including a stop made while paused. */
    @Synchronized
    fun endAt(nowUs: Long): Long {
        val open = pauses.lastOrNull()?.takeIf { it[1] == Long.MAX_VALUE }
        return adjust(open?.let { it[0] - 1 } ?: nowUs) ?: nowUs
    }
}

/**
 * Gives audio chunks their timestamps. The sample count is the timeline; arrival times only
 * reveal real holes.
 *
 * Sound that arrives late is usually delayed, not lost, so following arrival times would push
 * audio behind the picture. Only a delay of more than half a second that persists is treated as
 * lost sound and becomes silence. A shorter loss cannot be told apart from a delay, and leaves
 * the following audio early by that much.
 */
class AudioTimeline<T>(private val rate: Int, private val windowUs: Long = 1_000_000) {
    class Slot<T>(val data: T, val frames: Int, val silence: Long, val silencePtsUs: Long, val ptsUs: Long)

    private class Chunk<T>(val data: T, val frames: Int, val arrivedUs: Long, val offsetUs: Long)

    private val queue = ArrayDeque<Chunk<T>>()
    private var read = 0L // real frames received
    private var nextUs = 0L

    /** How far the latest settled chunk is behind its arrival time, for diagnostics. */
    var lagUs = 0L
        private set
    private var started = false

    /** Adds a chunk whose first frame appears to be from [startUs]; returns those now settled. */
    fun add(data: T, frames: Int, startUs: Long): List<Slot<T>> {
        queue.addLast(Chunk(data, frames, startUs, startUs - read * 1_000_000 / rate))
        read += frames
        val ready = mutableListOf<Slot<T>>()
        while (queue.isNotEmpty() && startUs - queue.first().arrivedUs >= windowUs) ready += take()
        return ready
    }

    fun flush(): List<Slot<T>> = List(queue.size) { take() }

    private var emitted = 0L

    private fun take(): Slot<T> {
        val offset = queue.minOf { it.offsetUs }
        val chunk = queue.removeFirst()
        val target = offset + emitted * 1_000_000 / rate
        emitted += chunk.frames
        if (!started) {
            nextUs = target
            started = true
        }
        val error = target - nextUs
        val silencePts = nextUs
        var silence = 0L
        val length = chunk.frames * 1_000_000L / rate
        val pts = if (error > 500_000) {
            silence = error * rate / 1_000_000
            target
        } else {
            // Follow real clock drift only: at most 500 parts per million.
            nextUs + error.coerceIn(-length / 2000, length / 2000)
        }
        lagUs = target - pts
        nextUs = pts + length
        return Slot(chunk.data, chunk.frames, silence, silencePts, pts)
    }
}

/** When a recording must end so that the file can still be written out completely. */
object Limits {
    /** Stays under the 4 GB that the MP4 writer before Android 11 cannot pass. */
    const val MAX_FILE = 3_800_000_000L

    /** From Android 11 the writer uses 64-bit positions, so only free storage ends a recording. */
    fun maxFile(sdk: Int): Long = if (sdk >= 30) Long.MAX_VALUE else MAX_FILE
    const val MIN_FREE = 500_000_000L

    fun stopReason(written: Long, free: Long, maxFile: Long = MAX_FILE): String? = when {
        written >= maxFile -> "Stopped at the file size limit."
        free < MIN_FREE -> "Stopped because storage is almost full."
        else -> null
    }

    /** Rough minutes of fast-moving video that fit in one recording; still screens use less. */
    fun minutes(free: Long, mbps: Int, audio: Boolean, maxFile: Long = MAX_FILE): Long {
        val bytes = minOf(maxFile, free - MIN_FREE).coerceAtLeast(0)
        val bitsPerSecond = mbps * 1_000_000L + if (audio) 160_000 else 0
        return bytes * 8 / bitsPerSecond / 60
    }
}

data class Size(val width: Int, val height: Int)

object VideoSize {
    /** Canvas shape for a screen of this size, and the short side to encode it at. */
    fun canvas(screen: Size, orientation: Orientation, shortSide: Int): Pair<Size, Int> {
        val long = maxOf(screen.width, screen.height)
        val short = minOf(screen.width, screen.height)
        return when (orientation) {
            // The screen as it is held at the moment recording begins.
            Orientation.AUTO -> screen to shortSide
            Orientation.LANDSCAPE -> Size(long, short) to shortSide
            Orientation.PORTRAIT -> Size(short, long) to shortSide
            // As wide and tall as the screen's long side, so both orientations keep every pixel.
            Orientation.SQUARE -> Size(long, long) to (long.toLong() * minOf(shortSide, short) / short).toInt()
        }
    }

    /** Scales [input] so its short side is [shortSide], keeping the aspect ratio. */
    fun scale(input: Size, shortSide: Int, widthAlign: Int, heightAlign: Int): Size {
        val scale = shortSide.toDouble() / minOf(input.width, input.height)
        fun align(v: Int, a: Int): Int {
            val step = maxOf(2, a)
            return maxOf(step, Math.round(v * scale / step).toInt() * step)
        }
        return Size(align(input.width, widthAlign), align(input.height, heightAlign))
    }
}

object Pcm {
    /** Adds two 16-bit buffers with per-source gain and clipping. */
    fun mix(a: ShortArray, gainA: Float, b: ShortArray, gainB: Float, out: ShortArray, count: Int) {
        for (i in 0 until count) {
            val v = (a[i] * gainA + b[i] * gainB).toInt()
            out[i] = v.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }
}
