package com.proscreenrecorder.record

import com.proscreenrecorder.shared.AppConfig
import com.proscreenrecorder.shared.LinkSpec
import com.proscreenrecorder.shared.Notice
import com.proscreenrecorder.shared.ThemeSpec
import com.proscreenrecorder.update.ReleaseRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppConfigTest {
    private val full = AppConfig(
        themes = listOf(ThemeSpec("custom-1", "Gold", accent = "#B8860B", speed = 2.5)),
        defaultTheme = "custom-1", appTitle = "My Recorder", banner = "Hello",
        links = listOf(LinkSpec("Instagram", "https://instagram.com/x", true)),
        notice = Notice(5, "T", "Body"),
    )

    @Test
    fun survivesSavingAndReading() = assertEquals(full, AppConfig.parse(full.toJson()))

    @Test
    fun refusesUnsafeValues() {
        val read = AppConfig.parse(
            """{"links":[{"title":"a","url":"http://x.example"},{"title":"b","url":"intent://x"}],
               "bannerLink":"javascript:alert(1)","themes":[{"id":"softbw"},{"id":"custom-2","accent":"red","corner":999}]}""",
        )!!
        assertTrue(read.links.isEmpty())
        assertEquals("", read.bannerLink)
        assertEquals(1, read.themes.size)
        assertEquals("#0A6FE0", read.themes[0].accent)
        assertEquals(36, read.themes[0].corner)
        assertNull(AppConfig.parse("not json"))
    }

    @Test
    fun describesChangesInHinglish() {
        val changes = AppConfig.changes(AppConfig(), full)
        assertTrue("Naya theme aaya hai: Gold" in changes)
        assertTrue("Naya link juda hai: Instagram" in changes)
        assertTrue(AppConfig.changes(full, full).isEmpty())
    }

    @Test
    fun showsOnlyTheUserPartOfReleaseNotes() =
        assertEquals("• naya", ReleaseRules.whatsNew("**X**\n<!--new-->\n• naya\n<!--/new-->\n**Known problems**"))
}
