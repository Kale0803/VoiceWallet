package com.example.voicewallet.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

enum class VoiceLang(val tag: String, val label: String) {
    RU("ru-RU", "RU"),
    EN("en-US", "EN"),

    /** Кыргызский: распознаётся не на каждом устройстве (зависит от службы речи); при отказе приложение так и скажет. */
    KY("ky-KG", "KY"),
}

/**
 * Обёртка над системным [SpeechRecognizer]. Все методы вызывать с главного потока.
 * Финальный текст приходит через [finalResults], прогресс — через [state].
 */
class VoiceRecognizer(private val context: Context) {

    sealed interface State {
        data object Idle : State
        data object Listening : State
        data class Partial(val text: String) : State
        data class Error(val code: Int) : State
    }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    private val _finalResults = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val finalResults: SharedFlow<String> = _finalResults.asSharedFlow()

    private var recognizer: SpeechRecognizer? = null

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    private var lastLang = VoiceLang.RU
    private var offlinePreferred = false

    fun start(lang: VoiceLang) {
        // Кыргызского офлайн-пакета на большинстве устройств нет, поэтому для него офлайн не просим.
        start(lang, preferOffline = lang != VoiceLang.KY)
    }

    private fun start(lang: VoiceLang, preferOffline: Boolean) {
        stop()
        lastLang = lang
        offlinePreferred = preferOffline

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang.tag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, preferOffline)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        _state.value = State.Listening
        try {
            val r = SpeechRecognizer.createSpeechRecognizer(context)
            recognizer = r
            r.setRecognitionListener(listener)
            r.startListening(intent)
        } catch (e: RuntimeException) {
            // Служба речи может отсутствовать или отказать в запуске — это не повод падать.
            _state.value = State.Error(SpeechRecognizer.ERROR_CLIENT)
        }
    }

    /** Остановить запись; распознанное до этого момента всё равно придёт в onResults. */
    fun stopListening() {
        recognizer?.stopListening()
    }

    fun stop() {
        recognizer?.destroy()
        recognizer = null
        _state.value = State.Idle
    }

    fun destroy() = stop()

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onEvent(eventType: Int, params: Bundle?) {}

        override fun onError(error: Int) {
            // Офлайн-модели для языка нет: один раз пробуем через сеть.
            if (offlinePreferred && (error == 12 || error == 13)) {
                start(lastLang, preferOffline = false)
                return
            }
            _state.value = State.Error(error)
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val text = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
            if (!text.isNullOrBlank()) _state.value = State.Partial(text)
        }

        override fun onResults(results: Bundle?) {
            val text = results
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
            _state.value = State.Idle
            if (!text.isNullOrBlank()) _finalResults.tryEmit(text)
        }
    }
}
