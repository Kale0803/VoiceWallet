package com.example.voicewallet.domain

import android.content.Context
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.security.MessageDigest

/**
 * Подключение [GeminiAssistant] к Gemini через проект Firebase.
 * Запрос идёт прямым HTTPS-вызовом, а не через SDK: SDK на реальном телефоне зависал без ошибки,
 * а прямой вызов отвечает за секунды и сам отдаёт понятную ошибку сервера.
 * Работает, только если в сборку включён google-services.json.
 */
object FirebaseGemini {
    /** Сначала лёгкая модель (для разбора фразы её достаточно, отвечает быстрее), при перегрузке или таймауте вторая. */
    private val MODELS = listOf("gemini-3.5-flash-lite", "gemini-3.5-flash")
    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 14_000

    /** true, если Firebase инициализирован (плагин google-services нашёл google-services.json при сборке). */
    fun isAvailable(context: Context): Boolean = FirebaseApp.getApps(context).isNotEmpty()

    fun createOrNull(context: Context, isOnline: () -> Boolean): GeminiAssistant? {
        if (!isAvailable(context)) return null
        val app = context.applicationContext
        return GeminiAssistant(isOnline) { prompt -> firstAvailable(MODELS) { model -> generate(app, model, prompt) } }
    }

    /** Пробует модели по очереди. Дальше идём только при временных сбоях; ошибки настройки (403, 400) сразу наружу. */
    internal suspend fun <T> firstAvailable(models: List<String>, call: suspend (String) -> T): T {
        var last: IOException? = null
        for (model in models) {
            try {
                return call(model)
            } catch (e: IOException) {
                if (!isTemporary(e)) throw e
                last = e
            }
        }
        throw last ?: IOException("нет моделей")
    }

    private fun isTemporary(e: IOException): Boolean =
        e is SocketTimeoutException || listOf("HTTP 404", "HTTP 429", "HTTP 500", "HTTP 503").any { e.message.orEmpty().startsWith(it) }

    private suspend fun generate(context: Context, model: String, prompt: String): String? = withContext(Dispatchers.IO) {
        val options = FirebaseApp.getInstance().options
        val url = URL("https://firebasevertexai.googleapis.com/v1beta/projects/${options.projectId}/models/$model:generateContent")
        val body = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", prompt)))))
            .put("generationConfig", JSONObject().put("responseMimeType", "application/json").put("temperature", 0))
        val conn = url.openConnection() as HttpURLConnection
        try {
            // Блокирующее чтение не прерывается отменой корутины, поэтому при отмене (в том числе по таймауту) закрываем соединение.
            coroutineScope {
                val watcher = launch(start = CoroutineStart.UNDISPATCHED) {
                    try {
                        awaitCancellation()
                    } finally {
                        conn.disconnect()
                    }
                }
                try {
                    conn.requestMethod = "POST"
                    conn.connectTimeout = CONNECT_TIMEOUT_MS
                    conn.readTimeout = READ_TIMEOUT_MS
                    conn.doOutput = true
                    conn.setRequestProperty("content-type", "application/json")
                    conn.setRequestProperty("x-goog-api-key", options.apiKey)
                    // Если ключ ограничен приложением в Google Cloud, сервер сверяет пакет и отпечаток подписи.
                    conn.setRequestProperty("X-Android-Package", context.packageName)
                    certSha1(context)?.let { conn.setRequestProperty("X-Android-Cert", it) }
                    conn.outputStream.use { it.write(body.toString().toByteArray()) }
                    val code = conn.responseCode
                    val text = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
                    if (code !in 200..299) {
                        val message = runCatching { JSONObject(text).getJSONObject("error").getString("message") }.getOrDefault(text)
                        throw IOException("HTTP $code ${message.take(160)}")
                    }
                    extractText(text)
                } finally {
                    watcher.cancel()
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    /** Склеивает текстовые части первого кандидата, пропуская «мысли» модели. */
    internal fun extractText(responseJson: String): String? {
        val parts = JSONObject(responseJson).optJSONArray("candidates")?.optJSONObject(0)
            ?.optJSONObject("content")?.optJSONArray("parts") ?: return null
        return (0 until parts.length()).mapNotNull { parts.optJSONObject(it) }
            .filter { !it.optBoolean("thought", false) && it.has("text") }
            .joinToString("") { it.optString("text") }
            .ifBlank { null }
    }

    @Suppress("DEPRECATION")
    private fun certSha1(context: Context): String? = runCatching {
        val pm = context.packageManager
        val sig = if (android.os.Build.VERSION.SDK_INT >= 28) {
            pm.getPackageInfo(context.packageName, android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES).signingInfo?.apkContentsSigners?.firstOrNull()
        } else {
            pm.getPackageInfo(context.packageName, android.content.pm.PackageManager.GET_SIGNATURES).signatures?.firstOrNull()
        }
        sig?.let { MessageDigest.getInstance("SHA-1").digest(it.toByteArray()).joinToString("") { b -> "%02X".format(b) } }
    }.getOrNull()
}
