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
 * Gives audio chunks their timestamps from the moment each one arrived.
 *
 * A chunk can arrive late (the phone was busy) but never early, so the smallest delay seen over
 * the following second is the true one. A passing stall therefore changes nothing, while a delay
 * that stays means sound was really lost and becomes silence at exactly that place.
 */
class AudioTimeline<T>(private val rate: Int, private val windowUs: Long = 1_000_000) {
    class Slot<T>(val data: T, val frames: Int, val silence: Long, val silencePtsUs: Long, val ptsUs: Long)

    private class Chunk<T>(val data: T, val frames: Int, val arrivedUs: Long, val offsetUs: Long)

    private val queue = ArrayDeque<Chunk<T>>()
    private var read = 0L // real frames received
    private var nextUs = 0L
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
        val pts = if (error > 100_000) {
            silence = error * rate / 1_000_000
            target
        } else {
            nextUs + error / 100 // follow slow clock drift only
        }
        nextUs = pts + chunk.frames * 1_000_000L / rate
        return Slot(chunk.data, chunk.frames, silence, silencePts, pts)
    }
}

data class Size(val width: Int, val height: Int)

object VideoSize {
    /** Canvas shape for a screen of this size, and the short side to encode it at. */
    fun canvas(screen: Size, orientation: Orientation, shortSide: Int): Pair<Size, Int> {
        val long = maxOf(screen.width, screen.height)
        val short = minOf(screen.width, screen.height)
        return when (orientation) {
            Orientation.LANDSCAPE -> Size(long, short) to shortSide
            Orientation.PORTRAIT -> Size(short, long) to shortSide
            // A larger side keeps both orientations reasonably sharp.
            Orientation.SQUARE -> Size(long, long) to shortSide * 4 / 3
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
