package com.example.voicewallet.domain

import com.example.voicewallet.data.Category
import com.example.voicewallet.data.TxType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Фолбэк-категоризация через собственный прокси (см. server/). Секретного ключа Claude в приложении нет.
 * Наружу уходит только текст заметки и тип операции: без суммы, даты, счетов и баланса.
 * Любая ошибка (нет сети, таймаут, отказ) -> null: приложение работает офлайн на локальных правилах.
 */
class ProxyCategorizer private constructor(
    private val endpoint: String,
    private val token: String,
    private val isOnline: () -> Boolean,
) : Categorizer {

    override suspend fun categorize(text: String, type: TxType): CategoryGuess? {
        // Без сети не ждём таймаутов: сразу возвращаем null, и приложение работает на локальных правилах.
        if (!isOnline()) return null
        return withTimeoutOrNull(TOTAL_TIMEOUT_MS) { request(text, type) }
    }

    private suspend fun request(text: String, type: TxType): CategoryGuess? =
        withContext(Dispatchers.IO) {
            runCatching {
                val body = JSONObject().put("text", text.trim().take(MAX_TEXT)).put("type", type.name)
                val conn = URL(endpoint).openConnection() as HttpURLConnection
                try {
                    conn.requestMethod = "POST"
                    conn.connectTimeout = 4_000
                    conn.readTimeout = 8_000
                    conn.doOutput = true
                    conn.setRequestProperty("content-type", "application/json")
                    conn.setRequestProperty("x-app-token", token)
                    conn.outputStream.use { it.write(body.toString().toByteArray()) }
                    if (conn.responseCode !in 200..299) return@runCatching null
                    val key = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                        .optString("category", "")
                    // Принимаем только известный нам ключ нужного типа.
                    Category.forType(type).firstOrNull { it.key == key }
                        ?.let { CategoryGuess(it, CategoryGuess.Source.LLM) }
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()
        }

    companion object {
        private const val MAX_TEXT = 200
        private const val TOTAL_TIMEOUT_MS = 6_000L

        /** null, если прокси не настроен или адрес не HTTPS. Открытый http не используем никогда. */
        fun createOrNull(baseUrl: String, token: String, isOnline: () -> Boolean = { true }): ProxyCategorizer? {
            val base = baseUrl.trim().trimEnd('/')
            if (base.isEmpty() || token.isBlank() || !base.startsWith("https://")) return null
            return ProxyCategorizer("$base/v1/categorize", token, isOnline)
        }
    }
}
