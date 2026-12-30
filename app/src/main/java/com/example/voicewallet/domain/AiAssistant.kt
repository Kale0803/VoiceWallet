package com.example.voicewallet.domain

import com.example.voicewallet.data.TxType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.YearMonth

/** Счёт для ИИ: только id и названия. Балансов и операций наружу не уходит. */
data class AiAccount(val id: Long, val names: List<String>)

/** Ответ прокси после его проверки. Поля, которых нет, равны null. Деньги здесь в целых сомах (может быть дробь). */
data class AiIntentDto(
    val action: String,
    val type: String? = null,
    val amount: Double? = null,
    val note: String? = null,
    val daysAgo: Int? = null,
    val accountId: Long? = null,
    val fromAccountId: Long? = null,
    val toAccountId: Long? = null,
    val period: String? = null,
    val categoryText: String? = null,
    val monthA: String? = null,
    val monthB: String? = null,
    val reply: String? = null,
    val category: String? = null,
    val topic: String? = null,
    val percent: Int? = null,
    val name: String? = null,
    val months: Int? = null,
    val dayOfMonth: Int? = null,
)

/**
 * Превращает ответ ИИ в [VoiceIntent]. Ничего не доверяет: ещё раз проверяет счета по списку, сумму, дни и период.
 * Результат выполняется теми же путями, что и локальный разбор, то есть с подтверждением денежных операций.
 */
object AiIntentMapper {
    private const val MAX_AMOUNT = 1_000_000_000.0

    fun map(dto: AiIntentDto, allowedAccountIds: Set<Long>, today: LocalDate): VoiceIntent {
        fun acc(id: Long?): AccountMatch =
            if (id != null && id in allowedAccountIds) AccountMatch.Found(id) else AccountMatch.NotMentioned

        fun minor(v: Double?, allowZero: Boolean = false): Long? {
            if (v == null || v.isNaN() || v.isInfinite() || v > MAX_AMOUNT) return null
            if (v < 0 || (!allowZero && v <= 0.0)) return null
            return Math.round(v * 100)
        }

        fun period(p: String?): Period = Period.entries.firstOrNull { it.name == p } ?: Period.THIS_MONTH

        return when (dto.action) {
            "add_transaction" -> {
                val type = TxType.entries.firstOrNull { it.name == dto.type } ?: return VoiceIntent.Unknown
                VoiceIntent.AddTransaction(
                    type = type,
                    amountMinor = minor(dto.amount),
                    note = dto.note.orEmpty().trim().take(120),
                    daysAgo = (dto.daysAgo ?: 0).coerceIn(0, 365),
                    account = acc(dto.accountId),
                    category = dto.category?.trim()?.take(40)?.ifBlank { null },
                )
            }
            "transfer" -> {
                var from = acc(dto.fromAccountId)
                var to = acc(dto.toAccountId)
                if (from is AccountMatch.Found && from == to) {
                    from = AccountMatch.NotMentioned
                    to = AccountMatch.NotMentioned
                }
                VoiceIntent.Transfer(minor(dto.amount), from, to)
            }
            "adjust_balance" -> VoiceIntent.AdjustBalance(acc(dto.accountId), minor(dto.amount, allowZero = true))
            "query_total_balance" -> VoiceIntent.QueryTotalBalance
            "query_account_balance" -> VoiceIntent.QueryAccountBalance(acc(dto.accountId))
            "query_spent" -> VoiceIntent.QuerySpent(period(dto.period), dto.categoryText?.trim()?.take(40)?.ifBlank { null })
            "query_top_expenses" -> VoiceIntent.QueryTopExpenses(period(dto.period))
            "compare_months" -> {
                val a = runCatching { YearMonth.parse(dto.monthA) }.getOrNull()
                val b = runCatching { YearMonth.parse(dto.monthB) }.getOrNull()
                if (a != null && b != null) VoiceIntent.CompareMonths(a, b)
                else VoiceIntent.CompareMonths(YearMonth.from(today).minusMonths(1), YearMonth.from(today))
            }
            "query_budget_left" -> VoiceIntent.QueryBudgetLeft
            "query_income" -> VoiceIntent.QueryIncome(period(dto.period))
            "finance" -> {
                val topic = Topic.entries.firstOrNull { it.name == dto.topic } ?: return VoiceIntent.Unknown
                VoiceIntent.Finance(
                    FinanceRequest(
                        topic = topic,
                        period = Period.entries.firstOrNull { it.name == dto.period },
                        categoryText = dto.categoryText?.trim()?.take(40)?.ifBlank { null },
                        amountMinor = minor(dto.amount),
                        percent = dto.percent?.coerceIn(-100, 100),
                        name = dto.name?.trim()?.take(40)?.ifBlank { null },
                        months = dto.months?.coerceIn(1, 60),
                        dayOfMonth = dto.dayOfMonth?.takeIf { it in 1..31 },
                        section = if (topic == Topic.OPEN) {
                            ReportSection.entries.firstOrNull { it.name == dto.categoryText }
                        } else null,
                    ),
                )
            }
            "reply" -> dto.reply?.trim()?.take(600)?.ifBlank { null }?.let { VoiceIntent.Reply(it) } ?: VoiceIntent.Unknown
            else -> VoiceIntent.Unknown
        }
    }
}

/** Источник намерений для свободной речи. null — не удалось (нет сети, таймаут, отказ): работаем на локальных правилах. */
interface IntentSource {
    /** Причина последней неудачи (для показа пользователю), null если её нет или источник её не сообщает. */
    val lastError: String? get() = null

    suspend fun interpret(
        text: String,
        lang: String,
        today: LocalDate,
        accounts: List<AiAccount>,
        categories: List<String> = emptyList(),
    ): VoiceIntent?
}

/**
 * ИИ-помощник через собственный прокси (см. server/, эндпоинт /v1/assist). Ключа Claude в приложении нет.
 * Наружу уходит только фраза, язык, сегодняшняя дата и названия счетов. Без сумм на счетах, баланса и истории.
 */
class ProxyAssistant internal constructor(
    private val endpoint: String,
    private val token: String,
    private val isOnline: () -> Boolean,
    private val totalTimeoutMs: Long = TOTAL_TIMEOUT_MS,
) : IntentSource {

    /** null — ответа нет (нет сети, таймаут, не 2xx, битый ответ). Это не то же самое, что [VoiceIntent.Unknown] («ИИ не понял»). */
    override suspend fun interpret(
        text: String,
        lang: String,
        today: LocalDate,
        accounts: List<AiAccount>,
        categories: List<String>,
    ): VoiceIntent? {
        if (!isOnline() || accounts.isEmpty()) return null
        return withTimeoutOrNull(totalTimeoutMs) { request(text, lang, today, accounts) }
    }

    private suspend fun request(text: String, lang: String, today: LocalDate, accounts: List<AiAccount>): VoiceIntent? =
        withContext(Dispatchers.IO) {
            val body = JSONObject()
                .put("text", text.trim().take(MAX_TEXT))
                .put("lang", lang)
                .put("today", today.toString())
                .put(
                    "accounts",
                    JSONArray(accounts.take(20).map { a ->
                        JSONObject().put("id", a.id).put("names", JSONArray(a.names.map { it.take(40) }.take(8)))
                    }),
                )
            val conn = URL(endpoint).openConnection() as HttpURLConnection
            try {
                // Блокирующее чтение само по себе не прерывается отменой корутины, поэтому
                // при отмене (в том числе по общему таймауту) соединение закрывается принудительно.
                abortOnCancel(conn) {
                    conn.requestMethod = "POST"
                    conn.connectTimeout = CONNECT_TIMEOUT_MS
                    conn.readTimeout = READ_TIMEOUT_MS
                    conn.doOutput = true
                    conn.setRequestProperty("content-type", "application/json")
                    conn.setRequestProperty("x-app-token", token)
                    conn.outputStream.use { it.write(body.toString().toByteArray()) }
                    if (conn.responseCode !in 200..299) return@abortOnCancel null
                    val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() }).optJSONObject("intent")
                        ?: return@abortOnCancel null
                    AiIntentMapper.map(json.toDto(), accounts.map { it.id }.toSet(), today)
                }
            } catch (e: CancellationException) {
                throw e // отмену и таймаут нельзя проглатывать
            } catch (e: Exception) {
                null
            } finally {
                conn.disconnect()
            }
        }

    /** Выполняет блокирующий [block]; если корутину отменили, закрывает [conn], и блокирующий вызов падает сразу. */
    private suspend fun <T> abortOnCancel(conn: HttpURLConnection, block: () -> T): T = coroutineScope {
        // UNDISPATCHED: сторож гарантированно запущен до начала блокирующего вызова
        val watcher = launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                awaitCancellation()
            } finally {
                conn.disconnect()
            }
        }
        try {
            block()
        } finally {
            watcher.cancel()
        }
    }

    private fun JSONObject.toDto() = AiIntentDto(
        action = optString("action", "unknown"),
        type = optStringOrNull("type"),
        amount = if (has("amount") && !isNull("amount")) optDouble("amount") else null,
        note = optStringOrNull("note"),
        daysAgo = if (has("days_ago") && !isNull("days_ago")) optInt("days_ago") else null,
        accountId = optLongOrNull("account_id"),
        fromAccountId = optLongOrNull("from_account_id"),
        toAccountId = optLongOrNull("to_account_id"),
        period = optStringOrNull("period"),
        categoryText = optStringOrNull("category_text"),
        monthA = optStringOrNull("month_a"),
        monthB = optStringOrNull("month_b"),
    )

    private fun JSONObject.optStringOrNull(k: String): String? = if (has(k) && !isNull(k)) optString(k) else null
    private fun JSONObject.optLongOrNull(k: String): Long? = if (has(k) && !isNull(k)) optLong(k) else null

    companion object {
        private const val MAX_TEXT = 300
        const val TOTAL_TIMEOUT_MS = 9_000L
        private const val CONNECT_TIMEOUT_MS = 4_000
        private const val READ_TIMEOUT_MS = 8_000

        /** null, если прокси не настроен или адрес не HTTPS. */
        fun createOrNull(baseUrl: String, token: String, isOnline: () -> Boolean = { true }): ProxyAssistant? {
            val base = baseUrl.trim().trimEnd('/')
            if (base.isEmpty() || token.isBlank() || !base.startsWith("https://")) return null
            return ProxyAssistant("$base/v1/assist", token, isOnline)
        }
    }
}
