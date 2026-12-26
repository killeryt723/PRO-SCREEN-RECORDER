package com.proscreenrecorder.record

import com.proscreenrecorder.update.ReleaseRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseRulesTest {
    @Test
    fun versionsCompareByNumberNotText() {
        assertTrue(ReleaseRules.isNewer("0.4.0-test.10", "0.4.0-test.9"))
        assertTrue(ReleaseRules.isNewer("v0.4.0", "0.4.0-test.9"))
        assertTrue(ReleaseRules.isNewer("0.5.0-test.1", "0.4.0"))
        assertFalse(ReleaseRules.isNewer("0.4.0-test.9", "0.4.0-test.9"))
        assertFalse(ReleaseRules.isNewer("admin-build", "0.4.0"))
    }

    @Test
    fun rolloutDefaultsToEveryone() {
        assertEquals(100, ReleaseRules.rollout("notes"))
        assertEquals(25, ReleaseRules.rollout("notes <!-- psr:rollout=25 -->"))
        assertEquals(100, ReleaseRules.rollout("<!-- psr:rollout=900 -->"))
    }
}
