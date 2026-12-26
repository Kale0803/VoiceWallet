package com.example.voicewallet.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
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

/** Одна сессия системного распознавателя. Отдельный интерфейс, чтобы жизненный цикл проверялся тестами. */
interface SpeechEngine {
    fun start(intent: Intent, listener: RecognitionListener)
    fun stopListening()

    /** Прервать запись и освободить микрофон и службу. */
    fun release()
}

private class AndroidSpeechEngine(context: Context) : SpeechEngine {
    private val recognizer = SpeechRecognizer.createSpeechRecognizer(context)

    override fun start(intent: Intent, listener: RecognitionListener) {
        recognizer.setRecognitionListener(listener)
        recognizer.startListening(intent)
    }

    override fun stopListening() = recognizer.stopListening()

    override fun release() {
        // Служба могла уже умереть: освобождение не должно ронять приложение.
        runCatching { recognizer.cancel() }
        runCatching { recognizer.destroy() }
    }
}

/**
 * Обёртка над системным [SpeechRecognizer]. Все методы вызывать с главного потока.
 * Финальный текст приходит через [finalResults], прогресс — через [state].
 *
 * Каждый запуск — отдельная сессия: после результата, ошибки или [stop] она освобождается,
 * а запоздавшие и повторные ответы службы отбрасываются, поэтому одна фраза не приходит дважды.
 */
class VoiceRecognizer(
    private val context: Context,
    private val createEngine: () -> SpeechEngine = { AndroidSpeechEngine(context) },
) {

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

    private var engine: SpeechEngine? = null
    private var session = 0
    private val handler = Handler(Looper.getMainLooper())

    /** Некоторые службы при тишине не присылают ничего: тогда сессию закрываем сами. */
    private val silence = Runnable { fail(SpeechRecognizer.ERROR_SPEECH_TIMEOUT) }

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun start(lang: VoiceLang) {
        // Кыргызского офлайн-пакета на большинстве устройств нет, поэтому для него офлайн не просим.
        start(lang, preferOffline = lang != VoiceLang.KY)
    }

    private fun start(lang: VoiceLang, preferOffline: Boolean) {
        stop()
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang.tag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, preferOffline)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        _state.value = State.Listening
        try {
            val created = createEngine()
            engine = created
            created.start(intent, Listener(session, lang, preferOffline))
            watch(NO_SPEECH_MS)
        } catch (e: RuntimeException) {
            // Служба речи может отсутствовать или отказать в запуске — это не повод падать.
            fail(SpeechRecognizer.ERROR_CLIENT)
        }
    }

    /** Остановить запись; распознанное до этого момента всё равно придёт в onResults. */
    fun stopListening() {
        val current = engine ?: return
        current.stopListening()
        watch(AFTER_STOP_MS)
    }

    /** Отменить: результат этой сессии уже не придёт. */
    fun stop() {
        release()
        _state.value = State.Idle
    }

    fun destroy() = stop()

    private fun release() {
        session++
        handler.removeCallbacks(silence)
        engine?.release()
        engine = null
    }

    private fun fail(code: Int) {
        release()
        _state.value = State.Error(code)
    }

    private fun watch(millis: Long) {
        handler.removeCallbacks(silence)
        handler.postDelayed(silence, millis)
    }

    private inner class Listener(
        private val own: Int,
        private val lang: VoiceLang,
        private val offline: Boolean,
    ) : RecognitionListener {
        private val current get() = own == session

        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {
            if (current) watch(SPEAKING_MS)
        }

        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {
            if (current) watch(SPEAKING_MS)
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}

        override fun onError(error: Int) {
            if (!current) return
            // Офлайн-модели для языка нет: один раз пробуем через сеть.
            if (offline && (error == 12 || error == 13)) start(lang, preferOffline = false) else fail(error)
        }

        override fun onPartialResults(partialResults: Bundle?) {
            if (!current) return
            val text = partialResults.firstText() ?: return
            _state.value = State.Partial(text)
            watch(SPEAKING_MS)
        }

        override fun onResults(results: Bundle?) {
            if (!current) return
            val text = results.firstText()
            // Пустой ответ — это тоже «не расслышал», а не молчаливое закрытие.
            if (text == null) return fail(SpeechRecognizer.ERROR_NO_MATCH)
            stop()
            _finalResults.tryEmit(text)
        }
    }

    private fun Bundle?.firstText(): String? =
        this?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.takeIf { it.isNotBlank() }

    companion object {
        const val NO_SPEECH_MS = 12_000L
        const val SPEAKING_MS = 20_000L
        const val AFTER_STOP_MS = 7_000L
    }
}
