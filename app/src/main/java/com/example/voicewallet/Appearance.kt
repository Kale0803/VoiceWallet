package com.example.voicewallet

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import com.example.voicewallet.data.AppLanguage
import com.example.voicewallet.data.AppSettings
import com.example.voicewallet.data.ThemeMode
import java.util.Locale

/** Язык и тема приложения, выбранные в настройках. Применяются подменой конфигурации, поэтому действуют на все окна. */
object Appearance {
    private val SUPPORTED = listOf("ru", "en", "ky")

    /** Выбранный язык, а для «Системного» первый поддерживаемый из языков телефона, иначе английский (без смешения). */
    fun language(base: Context): String {
        AppSettings(base).appLanguage.tag?.let { return it }
        val system = base.resources.configuration.locales
        return (0 until system.size()).map { system[it].language }.firstOrNull { it in SUPPORTED } ?: "en"
    }

    /** Ресурсы на указанном языке, без смены текущего. */
    fun inLanguage(base: Context, language: String): Context {
        val config = Configuration(base.resources.configuration)
        config.setLocales(LocaleList(Locale.forLanguageTag(language)))
        return base.createConfigurationContext(config)
    }

    /** [base] — системный контекст (Application или то, что пришло в attachBaseContext). */
    fun wrap(base: Context): Context {
        val locale = Locale.forLanguageTag(language(base))
        // Даты и суммы форматируются по Locale.getDefault().
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocales(LocaleList(locale))
        val night = when (AppSettings(base).themeMode) {
            ThemeMode.SYSTEM -> null
            ThemeMode.LIGHT -> Configuration.UI_MODE_NIGHT_NO
            ThemeMode.DARK -> Configuration.UI_MODE_NIGHT_YES
        }
        if (night != null) config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night
        return base.createConfigurationContext(config)
    }
}
