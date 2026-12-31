package com.example.voicewallet.data

import android.content.Context

/** Язык интерфейса; [tag] = null — как в телефоне. */
enum class AppLanguage(val tag: String?) { SYSTEM(null), RU("ru"), EN("en"), KY("ky") }

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Простые пользовательские настройки (SharedPreferences). */
class AppSettings(context: Context) {
    private val prefs = context.getSharedPreferences("voicewallet_settings", Context.MODE_PRIVATE)

    var appLanguage: AppLanguage
        get() = AppLanguage.entries.firstOrNull { it.name == prefs.getString(KEY_LANGUAGE, null) } ?: AppLanguage.SYSTEM
        set(value) = prefs.edit().putString(KEY_LANGUAGE, value.name).apply()

    var themeMode: ThemeMode
        get() = ThemeMode.entries.firstOrNull { it.name == prefs.getString(KEY_THEME, null) } ?: ThemeMode.SYSTEM
        set(value) = prefs.edit().putString(KEY_THEME, value.name).apply()

    /** Имя стиля карточки баланса (CardStyle). */
    var cardStyle: String?
        get() = prefs.getString(KEY_CARD_STYLE, null)
        set(value) = prefs.edit().putString(KEY_CARD_STYLE, value).apply()

    /** Авто-режим «Noodle по балансу»: мем выбирается по остатку бюджета. */
    var cardAutoNoodle: Boolean
        get() = prefs.getBoolean(KEY_CARD_AUTO_NOODLE, false)
        set(value) = prefs.edit().putBoolean(KEY_CARD_AUTO_NOODLE, value).apply()

    /** Озвучивать ответы помощника на голосовые команды. */
    var voiceReplies: Boolean
        get() = prefs.getBoolean(KEY_VOICE_REPLIES, true)
        set(value) = prefs.edit().putBoolean(KEY_VOICE_REPLIES, value).apply()

    /** Язык распознавания речи (VoiceLang.tag) или null — по языку системы. */
    var voiceLangTag: String?
        get() = prefs.getString(KEY_VOICE_LANG, null)
        set(value) = prefs.edit().putString(KEY_VOICE_LANG, value).apply()

    /** Разрешено ли отправлять фразу ИИ-помощнику (через свой прокси). По умолчанию включено, если прокси настроен. */
    var aiAssistant: Boolean
        get() = prefs.getBoolean(KEY_AI, true)
        set(value) = prefs.edit().putBoolean(KEY_AI, value).apply()

    /** Скрывать суммы баланса на главной и на счетах. Не секрет — просто настройка показа, можно хранить открыто. */
    var hideBalances: Boolean
        get() = prefs.getBoolean(KEY_HIDE_BALANCES, false)
        set(value) = prefs.edit().putBoolean(KEY_HIDE_BALANCES, value).apply()

    /** Показывать ли шутливую подпись под суммой на карточке. */
    var cardCaptions: Boolean
        get() = prefs.getBoolean(KEY_CARD_CAPTIONS, true)
        set(value) = prefs.edit().putBoolean(KEY_CARD_CAPTIONS, value).apply()

    /** Плавный наклон карточки баланса за движением телефона. */
    var cardTilt: Boolean
        get() = prefs.getBoolean(KEY_CARD_TILT, true)
        set(value) = prefs.edit().putBoolean(KEY_CARD_TILT, value).apply()

    private companion object {
        const val KEY_CARD_TILT = "card_tilt"
        const val KEY_CARD_CAPTIONS = "card_captions"
        const val KEY_CARD_STYLE = "card_style"
        const val KEY_CARD_AUTO_NOODLE = "card_auto_noodle"
        const val KEY_AI = "ai_assistant"
        const val KEY_LANGUAGE = "app_language"
        const val KEY_THEME = "theme_mode"
        const val KEY_VOICE_REPLIES = "voice_replies"
        const val KEY_VOICE_LANG = "voice_lang"
        const val KEY_HIDE_BALANCES = "hide_balances"
    }
}
