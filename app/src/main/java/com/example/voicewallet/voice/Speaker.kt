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
    private var tts: TextToSpeech? = TextToSpeech(context.applicationContext) { status ->
        ready = status == TextToSpeech.SUCCESS
        if (ready) pending?.let { (text, locale) -> speakNow(text, locale) }
        pending = null
    }

    fun speak(text: String, locale: Locale) {
        if (ready) speakNow(text, locale) else pending = text to locale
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
