package com.example.voicewallet.data

import android.content.Context
import com.example.voicewallet.domain.Fx
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.math.BigDecimal
import java.math.MathContext
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** Курс: сомов за одну единицу валюты, дата (ISO) и откуда он взят. */
data class ExchangeRate(val perUnit: String, val date: String, val source: String)

/**
 * Курсы валют к сому с локальным кэшем: без интернета используется последний сохранённый, с его датой.
 * Официальные курсы НБКР имеют приоритет; валюты, которых там нет, берутся из открытого API.
 * Запросы не содержат никаких данных пользователя.
 */
class ExchangeRates(
    context: Context,
    private val isOnline: () -> Boolean,
    private val fetch: (String) -> String? = ::httpGet,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val prefs = context.applicationContext.getSharedPreferences("exchange_rates", Context.MODE_PRIVATE)
    private val mutex = Mutex()

    fun rate(code: String): ExchangeRate? = runCatching {
        val o = JSONObject(prefs.getString(KEY_RATES, null) ?: return null).optJSONObject(code) ?: return null
        ExchangeRate(o.getString("rate"), o.getString("date"), o.getString("source"))
    }.getOrNull()

    /** Обновляет кэш, если он старше [MAX_AGE_MS] и есть интернет. Ошибки сети молча оставляют прежний кэш. */
    suspend fun refreshIfStale() = mutex.withLock {
        val age = now() - prefs.getLong(KEY_FETCHED, 0)
        if (age in 0 until MAX_AGE_MS || !isOnline()) return@withLock
        withContext(Dispatchers.IO) {
            val fallback = fetch(OPEN_API_URL)?.let(::parseOpenApi).orEmpty()
            val weekly = fetch(NBKR_WEEKLY_URL)?.let(::parseNbkr).orEmpty()
            val daily = fetch(NBKR_DAILY_URL)?.let(::parseNbkr).orEmpty()
            val fresh = fallback + weekly + daily
            if (fresh.isEmpty()) return@withContext
            val all = runCatching { JSONObject(prefs.getString(KEY_RATES, null).orEmpty()) }.getOrElse { JSONObject() }
            fresh.forEach { (code, r) ->
                all.put(code, JSONObject().put("rate", r.perUnit).put("date", r.date).put("source", r.source))
            }
            prefs.edit().putString(KEY_RATES, all.toString()).putLong(KEY_FETCHED, now()).apply()
        }
    }

    companion object {
        const val NBKR_DAILY_URL = "https://www.nbkr.kg/XML/daily.xml"
        const val NBKR_WEEKLY_URL = "https://www.nbkr.kg/XML/weekly.xml"
        const val OPEN_API_URL = "https://open.er-api.com/v6/latest/USD"
        const val SOURCE_NBKR = "nbkr.kg"
        const val SOURCE_OPEN_API = "exchangerate-api.com"
        private const val MAX_AGE_MS = 6 * 60 * 60 * 1000L
        private const val KEY_RATES = "rates"
        private const val KEY_FETCHED = "fetched_at"

        private val xmlDate = Regex("""<CurrencyRates[^>]*\bDate="(\d{2}\.\d{2}\.\d{4})"""")
        private val xmlCurrency = Regex(
            """<Currency\s+ISOCode="([A-Z]{3})"\s*>\s*<Nominal>\s*(\d+)\s*</Nominal>\s*(?:<ValidFor>[^<]*</ValidFor>\s*)?<Value>\s*([\d.,]+)\s*</Value>"""
        )

        fun parseNbkr(xml: String): Map<String, ExchangeRate> = runCatching {
            val date = LocalDate.parse(xmlDate.find(xml)!!.groupValues[1], DateTimeFormatter.ofPattern("dd.MM.yyyy")).toString()
            xmlCurrency.findAll(xml).mapNotNull { m ->
                val (code, nominal, value) = m.destructured
                val perUnit = value.replace(',', '.').toBigDecimalOrNull()
                    ?.divide(BigDecimal(nominal), MathContext(8))
                    ?.takeIf { it.signum() > 0 } ?: return@mapNotNull null
                code to ExchangeRate(Fx.plainRate(perUnit), date, SOURCE_NBKR)
            }.toMap()
        }.getOrDefault(emptyMap())

        /** Ответ даёт «сколько валюты за доллар», поэтому сомов за единицу X = KGS / X. */
        fun parseOpenApi(json: String): Map<String, ExchangeRate> = runCatching {
            val root = JSONObject(json)
            check(root.getString("result") == "success")
            val date = Instant.ofEpochSecond(root.getLong("time_last_update_unix")).atZone(ZoneOffset.UTC).toLocalDate().toString()
            val rates = root.getJSONObject("rates")
            val kgs = BigDecimal(rates.get("KGS").toString())
            rates.keys().asSequence().filter { it != "KGS" }.mapNotNull { code ->
                val x = rates.get(code).toString().toBigDecimalOrNull()?.takeIf { it.signum() > 0 } ?: return@mapNotNull null
                code to ExchangeRate(Fx.plainRate(kgs.divide(x, MathContext(8))), date, SOURCE_OPEN_API)
            }.toMap()
        }.getOrDefault(emptyMap())

        private fun httpGet(url: String): String? = runCatching {
            val c = URL(url).openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 4_000
                c.readTimeout = 4_000
                if (c.responseCode != 200) null
                // Нужные поля латиницей и цифрами, так что кодировка названий валют не важна.
                else c.inputStream.use { it.readNBytesCompat(200_000) }.toString(Charsets.ISO_8859_1)
            } finally {
                c.disconnect()
            }
        }.getOrNull()

        private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8_192)
            while (out.size() < limit) {
                val n = read(buffer)
                if (n < 0) break
                out.write(buffer, 0, n)
            }
            return out.toByteArray()
        }
    }
}
