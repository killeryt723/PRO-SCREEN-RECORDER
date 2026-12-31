package com.proscreenrecorder.admin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AiEditsTest {
    private val path = "app/src/main/java/com/proscreenrecorder/ui/Home.kt"

    @Test fun onlyTheAppsOwnSourceMayChange() {
        assertTrue(AiEdits.allowed(path))
        assertTrue(AiEdits.allowed("app/src/main/res/drawable/ic_app.xml"))
        listOf(
            ".github/workflows/android.yml", "scripts/emulator_test.py", "app/build.gradle.kts",
            "app/src/main/AndroidManifest.xml", "app/src/main/java/com/proscreenrecorder/update/Updater.kt",
            "admin/src/main/java/com/proscreenrecorder/admin/GitHub.kt", "app/src/main/java/../../../x.kt",
        ).forEach { assertFalse(it, AiEdits.allowed(it)) }
    }

    @Test fun appliesEditsAndNewFiles() {
        val added = "app/src/main/java/com/proscreenrecorder/ui/New.kt"
        val plan = AiEdits.parse(
            """{"summary":"• x","edits":[{"path":"$path","old":"one","new":"two"}],"new_files":[{"path":"$added","content":"n"}]}""",
        )
        assertEquals(mapOf(path to "a two b", added to "n"), AiEdits.apply(plan, mapOf(path to "a one b", added to null)))
    }

    @Test fun refusesUnclearOrForbiddenEdits() {
        val plan = AiEdits.parse("""{"edits":[{"path":"$path","old":"one","new":"two"}]}""")
        assertThrows(IllegalArgumentException::class.java) { AiEdits.apply(plan, mapOf(path to "one one")) }
        assertThrows(IllegalArgumentException::class.java) { AiEdits.apply(plan, mapOf(path to "none here".replace("one", ""))) }
        assertThrows(IllegalArgumentException::class.java) {
            AiEdits.parse("""{"new_files":[{"path":"scripts/a.py","content":"x"}]}""")
        }
    }
}
