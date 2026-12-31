package com.example.voicewallet.ui

import android.speech.SpeechRecognizer
import com.example.voicewallet.R

/** Понятное объяснение кода ошибки [SpeechRecognizer]. Строка для неизвестного кода принимает сам код (%1$d). */
fun speechErrorMessage(code: Int): Int = when (code) {
    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> R.string.speech_no_match
    SpeechRecognizer.ERROR_AUDIO -> R.string.speech_audio
    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER,
    11, // ERROR_SERVER_DISCONNECTED (API 31)
    -> R.string.speech_network
    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> R.string.mic_permission_denied
    SpeechRecognizer.ERROR_RECOGNIZER_BUSY, 10 /* TOO_MANY_REQUESTS */ -> R.string.speech_busy
    12, 13 /* язык не поддерживается или не загружен */ -> R.string.recognition_lang_unavailable
    else -> R.string.recognition_error
}
