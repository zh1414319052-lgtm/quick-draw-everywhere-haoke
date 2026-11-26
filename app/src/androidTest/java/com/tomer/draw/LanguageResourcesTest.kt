package com.tomer.draw

import android.content.res.Configuration
import android.os.LocaleList
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LanguageResourcesTest {
    @Test fun launcherNameUsesOnlyThePrimarySystemLanguage() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val cases = mapOf(
            "en-US,zh-CN" to "Quick Draw Everywhere",
            "ja-JP,zh-TW" to "Quick Draw Everywhere",
            "fr-FR,zh-CN" to "Quick Draw Everywhere",
            "zh-CN,en-US" to "随处速画",
            "zh-TW,en-US" to "随处速画",
            "zh-Hant-HK,en-US" to "随处速画"
        )
        for ((languages, expected) in cases) {
            val configuration = Configuration(context.resources.configuration)
            configuration.setLocales(LocaleList.forLanguageTags(languages))
            val isolated = context.createConfigurationContext(configuration)
            assertEquals(languages, expected, isolated.getString(R.string.app_name))
        }
    }
}
