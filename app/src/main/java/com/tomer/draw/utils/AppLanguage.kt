package com.tomer.draw.utils

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import java.util.Locale

/** Resolve only the primary system language, even when a later language is Chinese. */
object AppLanguage {
    fun languageFor(primary: Locale?): Locale =
        if (primary?.language.equals("zh", ignoreCase = true)) Locale.SIMPLIFIED_CHINESE else Locale.ENGLISH

    fun wrap(base: Context): Context {
        val system = Resources.getSystem().configuration
        val primary = if (Build.VERSION.SDK_INT >= 24) system.locales[0] else system.locale
        val configuration = Configuration(base.resources.configuration)
        val language = languageFor(primary)
        if (Build.VERSION.SDK_INT >= 17) {
            configuration.setLocale(language)
            return base.createConfigurationContext(configuration)
        }
        configuration.locale = language
        base.resources.updateConfiguration(configuration, base.resources.displayMetrics)
        return base
    }
}
