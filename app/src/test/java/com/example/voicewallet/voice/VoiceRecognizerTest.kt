package com.example.voicewallet.voice

import android.content.Intent
import android.os.Bundle
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.SpeechRecognizer
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

/** Жизненный цикл сессии распознавания на подставной службе речи. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VoiceRecognizerTest {
    private class FakeEngine : SpeechEngine {
        lateinit var listener: RecognitionListener
        var released = 0
        override fun start(intent: Intent, listener: RecognitionListener) { this.listener = listener }
        override fun stopListening() {}
        override fun release() { released++ }
    }

    private val engines = ArrayList<FakeEngine>()
    private val voice = VoiceRecognizer(ApplicationProvider.getApplicationContext()) { FakeEngine().also { engines += it } }
    private val heard = ArrayList<String>()

    private fun collect(block: () -> Unit) {
        val scope = CoroutineScope(Dispatchers.Unconfined)
        scope.launch(start = CoroutineStart.UNDISPATCHED) { voice.finalResults.collect { heard += it } }
        block()
        scope.cancel()
    }

    private fun results(text: String?) = Bundle().apply {
        putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, ArrayList(listOfNotNull(text)))
    }

    private fun passTime(millis: Long) = shadowOf(Looper.getMainLooper()).idleFor(millis, TimeUnit.MILLISECONDS)

    @Test
    fun repeatedResultIsDeliveredOnceAndEngineReleased() = collect {
        voice.start(VoiceLang.RU)
        val listener = engines.single().listener
        listener.onResults(results("такси 200"))
        listener.onResults(results("такси 200"))
        listener.onError(SpeechRecognizer.ERROR_NO_MATCH)

        assertEquals(listOf("такси 200"), heard)
        assertEquals(1, engines.single().released)
        assertEquals(VoiceRecognizer.State.Idle, voice.state.value)
    }

    @Test
    fun cancelledSessionCannotAnswerLater() = collect {
        voice.start(VoiceLang.RU)
        val old = engines.single().listener
        voice.stop()
        old.onResults(results("такси 200"))

        assertTrue(heard.isEmpty())
        assertEquals(VoiceRecognizer.State.Idle, voice.state.value)
    }

    @Test
    fun silenceEndsWithTimeoutAndReleases() {
        voice.start(VoiceLang.RU)
        passTime(VoiceRecognizer.NO_SPEECH_MS + 1)

        assertEquals(VoiceRecognizer.State.Error(SpeechRecognizer.ERROR_SPEECH_TIMEOUT), voice.state.value)
        assertEquals(1, engines.single().released)
    }

    @Test
    fun emptyResultIsReported() {
        voice.start(VoiceLang.RU)
        engines.single().listener.onResults(results(null))

        assertEquals(VoiceRecognizer.State.Error(SpeechRecognizer.ERROR_NO_MATCH), voice.state.value)
    }

    @Test
    fun missingOfflineModelRetriesOnlineOnce() {
        voice.start(VoiceLang.RU)
        engines[0].listener.onError(13)
        assertEquals(2, engines.size)
        engines[1].listener.onError(13)

        assertEquals(2, engines.size)
        assertEquals(VoiceRecognizer.State.Error(13), voice.state.value)
    }

    @Test
    fun brokenServiceDoesNotCrash() {
        val broken = VoiceRecognizer(ApplicationProvider.getApplicationContext()) { throw SecurityException("denied") }
        broken.start(VoiceLang.RU)

        assertTrue(broken.state.value is VoiceRecognizer.State.Error)
    }

    @Test
    fun languageListIsReadHonestly() {
        assertEquals(LanguageSupport.LISTED, languageSupport(listOf("ru-RU", "ky_KG"), "ky-KG"))
        assertEquals(LanguageSupport.NOT_LISTED, languageSupport(listOf("ru-RU", "en-US"), "ky-KG"))
        assertEquals(LanguageSupport.UNKNOWN, languageSupport(null, "ky-KG"))
    }
}
