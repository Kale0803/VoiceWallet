package com.example.voicewallet.domain

import android.content.Context
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.installations.FirebaseInstallations
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** Подключение [GeminiAssistant] к Firebase AI Logic. Работает, только если в сборку включён google-services.json. */
object FirebaseGemini {
    const val MODEL = "gemini-3.5-flash"

    /** true, если Firebase инициализирован (плагин google-services нашёл google-services.json при сборке). */
    fun isAvailable(context: Context): Boolean = FirebaseApp.getApps(context).isNotEmpty()

    fun createOrNull(context: Context, isOnline: () -> Boolean): GeminiAssistant? {
        if (!isAvailable(context)) return null
        val model = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                temperature = 0f
            },
        )
        return GeminiAssistant(isOnline, diagnose = { installationsStatus() }) { prompt -> model.generateContent(prompt).text }
    }

    /** Firebase Installations нужен любому запросу к Firebase AI. Если он зависает или падает, это видно по тексту. */
    private suspend fun installationsStatus(): String = suspendCancellableCoroutine { cont ->
        FirebaseInstallations.getInstance().id.addOnCompleteListener { t ->
            val text = if (t.isSuccessful) "Installations: ok" else "Installations: ${t.exception?.javaClass?.simpleName}: ${t.exception?.message.orEmpty().take(200)}"
            if (cont.isActive) cont.resume(text)
        }
    }
}
