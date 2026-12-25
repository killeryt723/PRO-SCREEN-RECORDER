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
 * Gives audio chunks their timestamps. They follow the sample count, which is smooth, and are
 * steered towards the capture time so they cannot drift. A hole in the capture becomes silence.
 */
class AudioTimeline(private val rate: Int) {
    class Slot(val silence: Long, val silencePtsUs: Long, val ptsUs: Long)

    private var anchorUs = 0L
    private var started = false
    private var written = 0L // frames emitted, including silence

    fun place(capturedUs: Long, frames: Int): Slot {
        var byCount = written * 1_000_000 / rate
        if (!started) {
            anchorUs = capturedUs - byCount
            started = true
        }
        val error = capturedUs - (anchorUs + byCount)
        var silence = 0L
        val silencePts = anchorUs + byCount
        if (error > 200_000) {
            silence = error * rate / 1_000_000
            written += silence
            byCount = written * 1_000_000 / rate
        } else {
            anchorUs += if (error < -200_000) error else error / 100
        }
        written += frames
        return Slot(silence, silencePts, anchorUs + byCount)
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
