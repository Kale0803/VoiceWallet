package com.example.voicewallet.data

import android.content.Context

/** Простые пользовательские настройки (SharedPreferences). */
class AppSettings(context: Context) {
    private val prefs = context.getSharedPreferences("voicewallet_settings", Context.MODE_PRIVATE)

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

    private companion object {
        const val KEY_AI = "ai_assistant"
        const val KEY_VOICE_REPLIES = "voice_replies"
        const val KEY_VOICE_LANG = "voice_lang"
    }
}
