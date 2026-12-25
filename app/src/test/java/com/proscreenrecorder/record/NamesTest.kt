package com.proscreenrecorder.record

import com.proscreenrecorder.data.Names
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NamesTest {
    @Test fun keepsOrdinaryNames() {
        assertEquals("Match 1.mp4", Names.fileName("  Match 1 "))
        assertEquals("खेल.mp4", Names.fileName("खेल.mp4"))
    }

    @Test fun removesPathAndReservedCharacters() {
        assertEquals("etcpasswd.mp4", Names.fileName("../etc/passwd"))
        assertEquals("ab.mp4", Names.fileName("a:*?\"<>|\\b"))
    }

    @Test fun rejectsEmptyAndHidden() {
        assertNull(Names.fileName("   "))
        assertNull(Names.fileName("///"))
        assertNull(Names.fileName("..."))
    }

    @Test fun limitsLengthWithoutSplittingAnEmoji() {
        assertEquals(84, Names.fileName("a".repeat(200))!!.length)
        assertEquals("a".repeat(79) + ".mp4", Names.fileName("a".repeat(79) + "\uD83C\uDFAE"))
    }
}
