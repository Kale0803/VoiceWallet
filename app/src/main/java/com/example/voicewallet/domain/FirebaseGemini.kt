package com.example.voicewallet.domain

import android.content.Context
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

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

    /** Достаёт ли телефон до серверов Google, нужных Firebase AI: любой HTTP-код значит «достаёт», исключение показывается как есть. */
    private suspend fun installationsStatus(): String = withContext(Dispatchers.IO) {
        listOf("firebaseinstallations.googleapis.com", "firebasevertexai.googleapis.com").joinToString("; ") { host ->
            runCatching {
                val c = URL("https://$host/").openConnection() as HttpURLConnection
                try {
                    c.connectTimeout = 2_500
                    c.readTimeout = 2_500
                    "$host HTTP ${c.responseCode}"
                } finally {
                    c.disconnect()
                }
            }.getOrElse { "$host ${it.javaClass.simpleName}" }
        }
    }
}
