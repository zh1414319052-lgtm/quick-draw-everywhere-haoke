package com.tomer.draw

import com.tomer.draw.utils.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class AppLanguageTest {
    @Test fun primaryLanguageDeterminesSimplifiedChineseOrEnglish() {
        for (tag in listOf("zh", "zh-CN", "zh-TW", "zh-HK", "zh-Hant")) {
            assertEquals(Locale.SIMPLIFIED_CHINESE, AppLanguage.languageFor(Locale.forLanguageTag(tag)))
        }
        for (tag in listOf("en", "en-US", "ja-JP", "fr-FR", "ar", "de-DE")) {
            assertEquals(Locale.ENGLISH, AppLanguage.languageFor(Locale.forLanguageTag(tag)))
        }
        assertEquals(Locale.ENGLISH, AppLanguage.languageFor(null))
    }
}
