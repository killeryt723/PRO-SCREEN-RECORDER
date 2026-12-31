package com.proscreenrecorder.record

import com.proscreenrecorder.data.ChipNames
import com.proscreenrecorder.ui.Language
import com.proscreenrecorder.ui.Translations
import com.proscreenrecorder.ui.fill
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WordsTest {
    @Test
    fun chipCodesBecomeSalesNames() {
        assertEquals("Snapdragon 695 (SM6375)", ChipNames.name("QTI", "SM6375", "qcom"))
        assertEquals("Snapdragon 6s Gen 3 (SM6375-AC)", ChipNames.name("QTI", "SM6375-AC", "qcom"))
        assertEquals("Snapdragon 7s Gen 2 (SM7435-AB)", ChipNames.name("Qualcomm", "SM7435-AB", "qcom"))
        assertEquals("Qualcomm Snapdragon (SM9999)", ChipNames.name("QTI", "SM9999", "qcom"))
        assertEquals("Qualcomm Snapdragon", ChipNames.name("unknown", "unknown", "qcom"))
        assertEquals("MediaTek MT6877", ChipNames.name("Mediatek", "MT6877", "mt6877"))
        assertEquals("Samsung s5e8835", ChipNames.name("Samsung", "s5e8835", "s5e8835"))
        assertEquals("ranchu", ChipNames.name("unknown", "unknown", "ranchu"))
    }

    @Test
    fun argumentsFillInOrder() {
        assertEquals("a 1 b 2", fill("a %s b %s", arrayOf(1, 2)))
        assertEquals("100% 5", fill("100% %s", arrayOf(5)))
        assertEquals("plain %s", fill("plain %s", arrayOf()))
    }

    @Test
    fun everyLanguageCoversTheMainButtons() {
        Language.entries.filter { it != Language.ENGLISH }.forEach { language ->
            val table = Translations.of(language)
            Translations.core.forEach { key ->
                assertTrue("$language misses $key", !table[key].isNullOrBlank())
            }
        }
        Translations.short.forEach { (language, row) ->
            assertEquals("$language", Translations.core.size, row.split('|').size)
        }
    }

    @Test
    fun translationsKeepEveryPlaceholder() {
        fun count(text: String) = text.split("%s").size
        listOf(Language.HINGLISH, Language.HINDI).forEach { language ->
            Translations.of(language).forEach { (key, value) -> assertEquals("$language: $key", count(key), count(value)) }
        }
    }
}
