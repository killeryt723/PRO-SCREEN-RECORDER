package com.proscreenrecorder.record

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MediaTest {
    @Test
    fun pausedTimeIsRemoved() {
        val clock = PauseClock()
        clock.pause(1_000)
        clock.resume(3_000)
        clock.pause(5_000)
        assertEquals(500L, clock.adjust(500))
        assertNull(clock.adjust(2_000))
        assertEquals(2_000L, clock.adjust(4_000))
        assertNull(clock.adjust(6_000))
        clock.resume(7_000)
        assertEquals(4_000L, clock.adjust(8_000))
    }

    @Test
    fun endTimeExcludesPauses() {
        val clock = PauseClock()
        clock.pause(1_000)
        clock.resume(3_000)
        assertEquals(3_000L, clock.endAt(5_000))
        clock.pause(6_000)
        assertEquals(3_999L, clock.endAt(9_000))
    }

    @Test
    fun videoSizeKeepsAspectAndOrientation() {
        assertEquals(Size(1080, 2400), VideoSize.scale(Size(1080, 2400), 1080, 2, 2))
        assertEquals(Size(1600, 720), VideoSize.scale(Size(2400, 1080), 720, 2, 2))
    }

    @Test
    fun canvasShapeDoesNotDependOnHowThePhoneIsHeld() {
        for (screen in listOf(Size(1080, 2400), Size(2400, 1080))) {
            assertEquals(Size(2400, 1080), VideoSize.canvas(screen, Orientation.LANDSCAPE, 1080).first)
            assertEquals(Size(1080, 2400), VideoSize.canvas(screen, Orientation.PORTRAIT, 1080).first)
            assertEquals(Size(2400, 2400) to 2400, VideoSize.canvas(screen, Orientation.SQUARE, 1080))
            assertEquals(Size(2400, 2400) to 1600, VideoSize.canvas(screen, Orientation.SQUARE, 720))
        }
    }

    /** Feeds 200 chunks of 20 ms, each arriving [delayUs] after it should have. */
    private fun timeline(delayUs: (Int) -> Long): List<AudioTimeline.Slot<Int>> {
        val timeline = AudioTimeline<Int>(1_000) // one frame per millisecond
        return (0 until 200).flatMap { timeline.add(it, 20, it * 20_000L + delayUs(it)) } + timeline.flush()
    }

    @Test
    fun aPassingStallAddsNoSilence() {
        // Chunks 60..89 pile up and are then read together.
        val slots = timeline { if (it in 60 until 90) (90 - it) * 20_000L else 0 }
        assertEquals((0 until 200).toList(), slots.map { it.data })
        assertEquals(0L, slots.sumOf { it.silence })
        assertEquals(List(200) { it * 20_000L }, slots.map { it.ptsUs })
    }

    @Test
    fun lostAudioBecomesSilenceWhereItWasLost() {
        val slots = timeline { if (it >= 100) 700_000 else 0 }
        assertEquals(listOf(100), slots.filter { it.silence > 0 }.map { it.data })
        assertEquals(700L, slots[100].silence)
        assertEquals(2_000_000L, slots[100].silencePtsUs)
        assertEquals(2_700_000L, slots[100].ptsUs)
    }

    @Test
    fun aLastingDelayDoesNotPushAudioLate() {
        val slots = timeline { if (it >= 50) 300_000 else 0 }
        assertEquals(0L, slots.sumOf { it.silence })
        // Three seconds later the timeline has moved by no more than the drift allowance.
        assert(slots.last().ptsUs - 199 * 20_000L <= 2_000)
    }

    @Test
    fun recordingStopsBeforeFileOrStorageRunsOut() {
        val plenty = 100_000_000_000L
        assertNull(Limits.stopReason(1_000, plenty))
        assertEquals("Stopped at the file size limit.", Limits.stopReason(Limits.MAX_FILE, plenty))
        assertEquals("Stopped because storage is almost full.", Limits.stopReason(1_000, Limits.MIN_FREE - 1))
        assertEquals(62L, Limits.minutes(plenty, 8, true))
        assertEquals(0L, Limits.minutes(0, 8, true))
        // Android 11 and later: only free storage limits the length.
        assertNull(Limits.stopReason(Limits.MAX_FILE * 5, plenty, Limits.maxFile(34)))
        assertEquals(Limits.MAX_FILE, Limits.maxFile(29))
        assertEquals(1_625L, Limits.minutes(plenty, 8, true, Limits.maxFile(30))); // (100 GB - 0.5 GB) at 8.16 Mbps
    }

    @Test
    fun autoShapeFollowsTheScreenAtStart() {
        assertEquals(Size(1080, 2460) to 1080, VideoSize.canvas(Size(1080, 2460), Orientation.AUTO, 1080))
        assertEquals(Size(2460, 1080) to 720, VideoSize.canvas(Size(2460, 1080), Orientation.AUTO, 720))
    }

    @Test
    fun mixAppliesGainAndClips() {
        val out = ShortArray(3)
        Pcm.mix(shortArrayOf(1000, 30000, -30000), 1f, shortArrayOf(1000, 30000, -30000), 0.5f, out, 3)
        assertArrayEquals(shortArrayOf(1500, Short.MAX_VALUE, Short.MIN_VALUE), out)
    }
}
