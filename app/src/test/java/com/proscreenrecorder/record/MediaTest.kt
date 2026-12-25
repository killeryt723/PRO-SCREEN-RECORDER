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
            assertEquals(Size(2400, 2400) to 1440, VideoSize.canvas(screen, Orientation.SQUARE, 1080))
        }
    }

    @Test
    fun mixAppliesGainAndClips() {
        val out = ShortArray(3)
        Pcm.mix(shortArrayOf(1000, 30000, -30000), 1f, shortArrayOf(1000, 30000, -30000), 0.5f, out, 3)
        assertArrayEquals(shortArrayOf(1500, Short.MAX_VALUE, Short.MIN_VALUE), out)
    }
}
