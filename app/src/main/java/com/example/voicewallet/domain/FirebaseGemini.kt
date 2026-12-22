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
        return GeminiAssistant(isOnline, diagnose = { directProbe(context) }) { prompt -> model.generateContent(prompt).text }
    }

    /**
     * Прямой запрос к тому же API без SDK, чтобы увидеть настоящий ответ сервера (какая ошибка, какой статус).
     * Вызывается только после таймаута основного запроса.
     */
    private suspend fun directProbe(context: Context): String = withContext(Dispatchers.IO) {
        runCatching {
            val o = FirebaseApp.getInstance().options
            val url = URL("https://firebasevertexai.googleapis.com/v1beta/projects/${o.projectId}/models/$MODEL:generateContent")
            val c = url.openConnection() as HttpURLConnection
            try {
                c.requestMethod = "POST"
                c.connectTimeout = 3_000
                c.readTimeout = 5_000
                c.doOutput = true
                c.setRequestProperty("content-type", "application/json")
                c.setRequestProperty("x-goog-api-key", o.apiKey)
                c.setRequestProperty("X-Android-Package", context.packageName)
                certSha1(context)?.let { c.setRequestProperty("X-Android-Cert", it) }
                c.outputStream.use { it.write("""{"contents":[{"role":"user","parts":[{"text":"ok"}]}]}""".toByteArray()) }
                val code = c.responseCode
                val body = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
                "прямой запрос: HTTP $code ${body.replace(Regex("\\s+"), " ").take(350)}"
            } finally {
                c.disconnect()
            }
        }.getOrElse { "прямой запрос: ${it.javaClass.simpleName}: ${it.message.orEmpty().take(150)}" }
    }

    @Suppress("DEPRECATION")
    private fun certSha1(context: Context): String? = runCatching {
        val pm = context.packageManager
        val sig = if (android.os.Build.VERSION.SDK_INT >= 28) {
            pm.getPackageInfo(context.packageName, android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES).signingInfo?.apkContentsSigners?.firstOrNull()
        } else {
            pm.getPackageInfo(context.packageName, android.content.pm.PackageManager.GET_SIGNATURES).signatures?.firstOrNull()
        }
        sig?.let { java.security.MessageDigest.getInstance("SHA-1").digest(it.toByteArray()).joinToString("") { b -> "%02X".format(b) } }
    }.getOrNull()
}
