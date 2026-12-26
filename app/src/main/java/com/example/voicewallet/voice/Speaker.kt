package com.example.voicewallet.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * Озвучка ответов помощника системным TextToSpeech. Если для языка нет голоса,
 * молча ничего не произносит: ответ в любом случае виден на экране.
 */
class Speaker(context: Context) {
    private var ready = false
    private var pending: Pair<String, Locale>? = null
    private val appContext = context.applicationContext

    /** Создаётся при первой озвучке: подключение к службе речи на старте приложения не нужно. */
    private var tts: TextToSpeech? = null

    private fun create() = TextToSpeech(appContext) { status ->
        ready = status == TextToSpeech.SUCCESS
        if (ready) pending?.let { (text, locale) -> speakNow(text, locale) }
        pending = null
    }

    fun speak(text: String, locale: Locale) {
        if (ready) return speakNow(text, locale)
        pending = text to locale
        if (tts == null) tts = create()
    }

    private fun speakNow(text: String, locale: Locale) {
        val engine = tts ?: return
        if (engine.isLanguageAvailable(locale) < TextToSpeech.LANG_AVAILABLE) return
        engine.language = locale
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "voicewallet-reply")
    }

    fun stop() {
        pending = null
        tts?.stop()
    }

    fun shutdown() {
        stop()
        tts?.shutdown()
        tts = null
        ready = false
    }
}
