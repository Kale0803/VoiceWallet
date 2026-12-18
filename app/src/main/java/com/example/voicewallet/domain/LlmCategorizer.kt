package com.example.voicewallet.domain

import com.example.voicewallet.data.Category
import com.example.voicewallet.data.TxType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Фолбэк-категоризация через Claude Messages API.
 * Отправляет наружу только текст заметки (без суммы и даты) и список допустимых ключей.
 * Любая ошибка сети/парсинга -> null, и приложение просто предложит выбрать категорию вручную.
 */
class LlmCategorizer(
    private val apiKey: String,
    private val model: String,
) : Categorizer {

    override suspend fun categorize(text: String, type: TxType): CategoryGuess? =
        withContext(Dispatchers.IO) {
            runCatching {
                val options = Category.forType(type)
                val prompt = buildString {
                    appendLine("Classify this personal finance note into exactly one category key.")
                    appendLine("Allowed keys: ${options.joinToString { it.key }}")
                    appendLine("Note (Russian or English): $text")
                    append("Answer with the key only.")
                }
                val body = JSONObject()
                    .put("model", model)
                    .put("max_tokens", 16)
                    .put(
                        "messages",
                        JSONArray().put(JSONObject().put("role", "user").put("content", prompt)),
                    )

                val conn = (URL("https://api.anthropic.com/v1/messages").openConnection() as HttpURLConnection)
                try {
                    conn.requestMethod = "POST"
                    conn.connectTimeout = 5_000
                    conn.readTimeout = 8_000
                    conn.doOutput = true
                    conn.setRequestProperty("content-type", "application/json")
                    conn.setRequestProperty("x-api-key", apiKey)
                    conn.setRequestProperty("anthropic-version", "2023-06-01")
                    conn.outputStream.use { it.write(body.toString().toByteArray()) }

                    if (conn.responseCode !in 200..299) return@runCatching null

                    val response = conn.inputStream.bufferedReader().use { it.readText() }
                    val answer = JSONObject(response)
                        .getJSONArray("content")
                        .getJSONObject(0)
                        .getString("text")
                        .trim()
                        .lowercase()

                    val match = options.firstOrNull { it.key == answer }
                        ?: options.firstOrNull { answer.contains(it.key) }
                    match?.let { CategoryGuess(it, CategoryGuess.Source.LLM) }
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()
        }
}
