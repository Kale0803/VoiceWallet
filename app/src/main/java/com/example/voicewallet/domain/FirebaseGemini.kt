package com.example.voicewallet.domain

import android.content.Context
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.generationConfig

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
        return GeminiAssistant(isOnline) { prompt -> model.generateContent(prompt).text }
    }
}
