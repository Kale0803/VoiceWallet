package com.example.voicewallet.data

import com.example.voicewallet.domain.FinanceRules
import com.example.voicewallet.domain.Money
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Все данные приложения одним набором: то, что попадает в резервную копию и возвращается из неё. */
data class BackupData(
    val accounts: List<AccountEntity>,
    val categories: List<CategoryEntity>,
    val transactions: List<TransactionEntity>,
    val transfers: List<TransferEntity>,
    val adjustments: List<BalanceAdjustmentEntity>,
    val budgets: List<BudgetEntity>,
    val goals: List<GoalEntity>,
    val contributions: List<GoalContributionEntity>,
    /** Появились в 1.4.0: в старых копиях их нет. */
    val recurring: List<RecurringEntity> = emptyList(),
    val occurrences: List<OccurrenceEntity> = emptyList(),
)

/** Краткое описание файла копии для окна подтверждения. */
data class BackupSummary(val exportedAt: Long, val accounts: Int, val transactions: Int, val transfers: Int)

enum class BackupError {
    /** Не JSON или JSON не от VoiceWallet. */
    NOT_A_BACKUP,

    /** Копия сделана более новой версией формата: эта версия приложения её не прочитает. */
    NEWER_FORMAT,

    /** Файл похож на копию, но данные в нём неверные или противоречат друг другу. */
    CORRUPT,
}

sealed interface BackupDecode {
    data class Ok(val data: BackupData, val summary: BackupSummary) : BackupDecode
    data class Err(val error: BackupError) : BackupDecode
}

/**
 * Формат резервной копии (JSON, format = 1). Приложение ничего не «чинит» молча: если файл не проходит
 * проверку целиком, восстановление не начинается и текущие данные остаются как есть.
 */
object BackupCodec {
    const val APP = "VoiceWallet"
    const val FORMAT = 1

    private const val MAX_ROWS = 1_000_000
    /** Номер дня примерно до 2243 года. */
    private const val MAX_DAY = 100_000L
    private const val MAX_MINOR = Money.MAX_MINOR
    /** Балансы и разницы корректировок складываются из многих операций, поэтому их предел шире. */
    private const val MAX_BALANCE = MAX_MINOR * 100
    private const val MAX_TEXT = FinanceRules.MAX_NOTE

    private class Invalid(val error: BackupError) : Exception(null, null, false, false)

    fun encode(data: BackupData, exportedAt: Long, dbVersion: Int): String {
        fun JSONObject.nullable(key: String, value: String?) = put(key, value ?: JSONObject.NULL)
        fun <T> arr(items: List<T>, f: (T) -> JSONObject) = JSONArray().also { a -> items.forEach { a.put(f(it)) } }

        return JSONObject()
            .put("app", APP)
            .put("format", FORMAT)
            .put("dbVersion", dbVersion)
            .put("exportedAt", exportedAt)
            .put("accounts", arr(data.accounts) {
                JSONObject().put("id", it.id).nullable("systemKey", it.systemKey).nullable("customName", it.customName)
                    .put("type", it.type.name).put("currency", it.currency).put("initialBalanceMinor", it.initialBalanceMinor)
                    .put("isArchived", it.isArchived).put("sortOrder", it.sortOrder).put("createdAt", it.createdAt)
            })
            .put("categories", arr(data.categories) {
                JSONObject().put("id", it.id).put("type", it.type.name).nullable("customName", it.customName)
                    .put("iconKey", it.iconKey).put("colorArgb", it.colorArgb).put("isBuiltIn", it.isBuiltIn)
                    .put("isHidden", it.isHidden).put("sortOrder", it.sortOrder)
            })
            .put("transactions", arr(data.transactions) {
                JSONObject().put("id", it.id).put("type", it.type.name).put("amountMinor", it.amountMinor)
                    .put("categoryKey", it.categoryKey).put("note", it.note.take(MAX_TEXT)).put("timestamp", it.timestamp)
                    .put("accountId", it.accountId).put("source", it.source.name)
            })
            .put("transfers", arr(data.transfers) {
                JSONObject().put("id", it.id).put("fromAccountId", it.fromAccountId).put("toAccountId", it.toAccountId)
                    .put("amountMinor", it.amountMinor).put("note", it.note.take(MAX_TEXT)).put("timestamp", it.timestamp)
            })
            .put("adjustments", arr(data.adjustments) {
                JSONObject().put("id", it.id).put("accountId", it.accountId).put("oldBalanceMinor", it.oldBalanceMinor)
                    .put("newBalanceMinor", it.newBalanceMinor).put("deltaMinor", it.deltaMinor)
                    .nullable("reason", it.reason?.take(MAX_TEXT)).put("timestamp", it.timestamp)
            })
            .put("budgets", arr(data.budgets) {
                JSONObject().put("categoryId", it.categoryId).put("limitMinor", it.limitMinor).put("createdAt", it.createdAt)
            })
            .put("goals", arr(data.goals) {
                JSONObject().put("id", it.id).put("name", it.name).put("targetMinor", it.targetMinor).put("createdAt", it.createdAt)
                    .put("deletedAt", it.deletedAt ?: JSONObject.NULL)
            })
            .put("goalContributions", arr(data.contributions) {
                JSONObject().put("id", it.id).put("goalId", it.goalId).put("accountId", it.accountId)
                    .put("amountMinor", it.amountMinor).put("timestamp", it.timestamp)
            })
            .put("recurring", arr(data.recurring) {
                JSONObject().put("id", it.id).put("type", it.type.name).put("amountMinor", it.amountMinor)
                    .put("categoryKey", it.categoryKey).put("title", it.title).put("accountId", it.accountId)
                    .put("period", it.period.name).put("anchorDay", it.anchorDay).put("nextDay", it.nextDay)
                    .put("isEnabled", it.isEnabled).put("createdAt", it.createdAt)
            })
            .put("recurringOccurrences", arr(data.occurrences) {
                JSONObject().put("scheduleId", it.scheduleId).put("dueDay", it.dueDay).put("status", it.status.name)
                    .put("transactionId", it.transactionId ?: JSONObject.NULL).put("resolvedAt", it.resolvedAt)
            })
            .toString()
    }

    fun decode(text: String): BackupDecode = try {
        parse(text)
    } catch (e: Invalid) {
        BackupDecode.Err(e.error)
    } catch (e: Exception) {
        // org.json бросает разные исключения на мусор (JSONException, ClassCast и т. п.)
        BackupDecode.Err(BackupError.CORRUPT)
    }

    // ---------- разбор ----------

    private fun bad(error: BackupError = BackupError.CORRUPT): Nothing = throw Invalid(error)

    private fun parse(text: String): BackupDecode.Ok {
        val root = try {
            JSONObject(text)
        } catch (e: Exception) {
            bad(BackupError.NOT_A_BACKUP)
        }
        if (root.opt("app") != APP) bad(BackupError.NOT_A_BACKUP)
        val format = root.opt("format") as? Int ?: bad(BackupError.NOT_A_BACKUP)
        if (format > FORMAT) bad(BackupError.NEWER_FORMAT)
        if (format < 1) bad(BackupError.NOT_A_BACKUP)
        val exportedAt = root.long("exportedAt", min = 0)

        val accounts = root.rows("accounts") { o ->
            AccountEntity(
                id = o.id(),
                systemKey = o.nullableText("systemKey", 40),
                customName = o.nullableText("customName", 200),
                type = o.enum<AccountType>("type"),
                currency = o.text("currency", 10),
                initialBalanceMinor = o.long("initialBalanceMinor", -MAX_MINOR, MAX_MINOR),
                isArchived = o.bool("isArchived"),
                sortOrder = o.int("sortOrder"),
                createdAt = o.long("createdAt", min = 0),
            )
        }
        val categories = root.rows("categories") { o ->
            CategoryEntity(
                id = o.text("id", 100).also { if (it.isBlank()) bad() },
                type = o.enum<TxType>("type"),
                customName = o.nullableText("customName", 200),
                iconKey = o.text("iconKey", 100),
                colorArgb = o.long("colorArgb", 0, 0xFFFFFFFFL),
                isBuiltIn = o.bool("isBuiltIn"),
                isHidden = o.bool("isHidden"),
                sortOrder = o.int("sortOrder"),
            )
        }
        val transactions = root.rows("transactions") { o ->
            TransactionEntity(
                id = o.id(),
                type = o.enum<TxType>("type"),
                amountMinor = o.long("amountMinor", 1, MAX_MINOR),
                categoryKey = o.text("categoryKey", 100),
                note = o.text("note", MAX_TEXT),
                timestamp = o.long("timestamp", min = 0),
                accountId = o.long("accountId", min = 1),
                source = o.enum<TxSource>("source"),
            )
        }
        val transfers = root.rows("transfers") { o ->
            TransferEntity(
                id = o.id(),
                fromAccountId = o.long("fromAccountId", min = 1),
                toAccountId = o.long("toAccountId", min = 1),
                amountMinor = o.long("amountMinor", 1, MAX_MINOR),
                note = o.text("note", MAX_TEXT),
                timestamp = o.long("timestamp", min = 0),
            )
        }
        val adjustments = root.rows("adjustments") { o ->
            BalanceAdjustmentEntity(
                id = o.id(),
                accountId = o.long("accountId", min = 1),
                oldBalanceMinor = o.long("oldBalanceMinor", -MAX_BALANCE, MAX_BALANCE),
                newBalanceMinor = o.long("newBalanceMinor", -MAX_BALANCE, MAX_BALANCE),
                deltaMinor = o.long("deltaMinor", -MAX_BALANCE, MAX_BALANCE),
                reason = o.nullableText("reason", MAX_TEXT),
                timestamp = o.long("timestamp", min = 0),
            )
        }
        val budgets = root.rows("budgets") { o ->
            BudgetEntity(
                categoryId = o.text("categoryId", 100),
                limitMinor = o.long("limitMinor", 1, MAX_MINOR),
                createdAt = o.long("createdAt", min = 0),
            )
        }
        val goals = root.rows("goals") { o ->
            GoalEntity(
                id = o.id(),
                name = o.text("name", 200),
                targetMinor = o.long("targetMinor", 1, MAX_MINOR),
                createdAt = o.long("createdAt", min = 0),
                // Поле появилось в 1.1.0: в старых копиях его нет, цель считается действующей.
                deletedAt = if (o.isNull("deletedAt")) null else o.long("deletedAt", min = 0),
            )
        }
        val contributions = root.rows("goalContributions") { o ->
            GoalContributionEntity(
                id = o.id(),
                goalId = o.long("goalId", min = 1),
                accountId = o.long("accountId", min = 1),
                amountMinor = o.long("amountMinor", -MAX_MINOR, MAX_MINOR).also { if (it == 0L) bad() },
                timestamp = o.long("timestamp", min = 0),
            )
        }

        val recurring = if (!root.has("recurring")) emptyList() else root.rows("recurring") { o ->
            RecurringEntity(
                id = o.id(),
                type = o.enum<TxType>("type"),
                amountMinor = o.long("amountMinor", 1, MAX_MINOR),
                categoryKey = o.text("categoryKey", 100),
                title = o.text("title", FinanceRules.MAX_NAME),
                accountId = o.long("accountId", min = 1),
                period = o.enum<RepeatPeriod>("period"),
                anchorDay = o.long("anchorDay", 0, MAX_DAY),
                nextDay = o.long("nextDay", 0, MAX_DAY),
                isEnabled = o.bool("isEnabled"),
                createdAt = o.long("createdAt", min = 0),
            ).also { if (it.nextDay < it.anchorDay) bad() }
        }
        val occurrences = if (!root.has("recurringOccurrences")) emptyList() else root.rows("recurringOccurrences") { o ->
            OccurrenceEntity(
                scheduleId = o.long("scheduleId", min = 1),
                dueDay = o.long("dueDay", 0, MAX_DAY),
                status = o.enum<OccurrenceStatus>("status"),
                transactionId = if (o.isNull("transactionId")) null else o.long("transactionId", min = 1),
                resolvedAt = o.long("resolvedAt", min = 0),
            )
        }

        // Без счетов и категорий приложение пустое и неработоспособное: такую копию не принимаем.
        if (accounts.isEmpty() || categories.isEmpty()) bad()
        unique(accounts.map { it.id }); unique(categories.map { it.id }); unique(transactions.map { it.id })
        unique(transfers.map { it.id }); unique(adjustments.map { it.id }); unique(goals.map { it.id })
        unique(contributions.map { it.id }); unique(budgets.map { it.categoryId })

        unique(recurring.map { it.id }); unique(occurrences.map { it.scheduleId to it.dueDay })

        // Ссылки, на которых держится база (внешние ключи). Каждая обязана вести на существующую запись.
        val accountIds = accounts.map { it.id }.toSet()
        val goalIds = goals.map { it.id }.toSet()
        if (transactions.any { it.accountId !in accountIds }) bad()
        if (transfers.any { it.fromAccountId !in accountIds || it.toAccountId !in accountIds || it.fromAccountId == it.toAccountId }) bad()
        if (adjustments.any { it.accountId !in accountIds }) bad()
        if (contributions.any { it.accountId !in accountIds || it.goalId !in goalIds }) bad()

        val scheduleIds = recurring.map { it.id }.toSet()
        if (recurring.any { it.accountId !in accountIds }) bad()
        if (occurrences.any { it.scheduleId !in scheduleIds }) bad()

        // Ссылку на удалённую операцию не переносим: после восстановления этот номер может занять другая.
        val transactionIds = transactions.map { it.id }.toSet()
        val linked = occurrences.map {
            if (it.transactionId == null || it.transactionId in transactionIds) it else it.copy(transactionId = null)
        }

        val data = BackupData(
            accounts, categories, transactions, transfers, adjustments, budgets, goals, contributions, recurring, linked,
        )
        return BackupDecode.Ok(data, BackupSummary(exportedAt, accounts.size, transactions.size, transfers.size))
    }

    private fun unique(keys: List<Any>) {
        if (keys.toSet().size != keys.size) bad()
    }

    private fun <T> JSONObject.rows(key: String, f: (JSONObject) -> T): List<T> {
        val arr = opt(key) as? JSONArray ?: bad()
        if (arr.length() > MAX_ROWS) bad()
        return List(arr.length()) { i -> f(arr.opt(i) as? JSONObject ?: bad()) }
    }

    private fun JSONObject.id(): Long = long("id", min = 1)

    /** Только целое число: строки, дроби и null не принимаются. */
    private fun JSONObject.long(key: String, min: Long = Long.MIN_VALUE, max: Long = Long.MAX_VALUE): Long {
        val v = when (val raw = opt(key)) {
            is Int -> raw.toLong()
            is Long -> raw
            else -> bad()
        }
        if (v < min || v > max) bad()
        return v
    }

    private fun JSONObject.int(key: String): Int {
        val v = long(key, Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong())
        return v.toInt()
    }

    private fun JSONObject.bool(key: String): Boolean = opt(key) as? Boolean ?: bad()

    private fun JSONObject.text(key: String, max: Int): String {
        val s = opt(key) as? String ?: bad()
        if (s.length > max) bad()
        return s
    }

    private fun JSONObject.nullableText(key: String, max: Int): String? {
        val raw = opt(key)
        if (raw == null || raw === JSONObject.NULL) return null
        return text(key, max)
    }

    private inline fun <reified E : Enum<E>> JSONObject.enum(key: String): E {
        val name = text(key, 40)
        return enumValues<E>().firstOrNull { it.name == name } ?: bad()
    }
}

/**
 * Экспорт операций в CSV (RFC 4180, запятая, точка как десятичный разделитель). Одна строка на событие:
 * доход, расход, перевод, корректировка и взнос в цель. Для таблиц; восстановить из CSV нельзя, для этого есть копия.
 *
 * Колонки: date, type, amount, currency, account, counter_account, category, note, source.
 * type: income | expense | transfer | adjustment | goal. amount у дохода, расхода и перевода положительный;
 * у корректировки это изменение баланса, у цели — взнос (минус = возврат из цели).
 */
object CsvExport {
    /** Excel без BOM читает UTF-8 как «ANSI» и ломает кириллицу. */
    const val BOM = "\uFEFF"

    val HEADER = listOf("date", "type", "amount", "currency", "account", "counter_account", "category", "note", "source")

    private val dateFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

    fun build(
        data: BackupData,
        zone: ZoneId,
        accountName: (AccountEntity) -> String,
        categoryName: (String) -> String,
    ): String {
        val accounts = data.accounts.associateBy { it.id }
        val goals = data.goals.associateBy { it.id }
        fun acc(id: Long) = accounts[id]?.let(accountName).orEmpty()
        fun cur(id: Long) = accounts[id]?.currency.orEmpty()
        fun date(ts: Long) = dateFormat.format(Instant.ofEpochMilli(ts).atZone(zone))

        // Текстовые колонки проходят через cell() (кавычки, защита от формул); дата, тип, сумма и валюта безопасны как есть.
        class Row(val ts: Long, val order: Int, val id: Long, val line: String)

        fun row(ts: Long, order: Int, id: Long, type: String, amountMinor: Long, accountId: Long, counter: String, category: String, note: String, source: String) =
            Row(
                ts, order, id,
                listOf(date(ts), type, amount(amountMinor), cell(cur(accountId)), cell(acc(accountId)), cell(counter), cell(category), cell(note), source).joinToString(","),
            )

        val rows = ArrayList<Row>()
        for (t in data.transactions) {
            val type = if (t.type == TxType.INCOME) "income" else "expense"
            rows += row(t.timestamp, 0, t.id, type, t.amountMinor, t.accountId, "", categoryName(t.categoryKey), t.note, t.source.name.lowercase())
        }
        for (t in data.transfers) {
            rows += row(t.timestamp, 1, t.id, "transfer", t.amountMinor, t.fromAccountId, acc(t.toAccountId), "", t.note, "")
        }
        for (a in data.adjustments) {
            rows += row(a.timestamp, 2, a.id, "adjustment", a.deltaMinor, a.accountId, "", "", a.reason.orEmpty(), "")
        }
        for (c in data.contributions) {
            rows += row(c.timestamp, 3, c.id, "goal", c.amountMinor, c.accountId, goals[c.goalId]?.name.orEmpty(), "", "", "")
        }
        rows.sortWith(compareBy<Row>({ it.ts }, { it.order }, { it.id }))

        val sb = StringBuilder()
        sb.append(HEADER.joinToString(",")).append("\r\n")
        for (r in rows) sb.append(r.line).append("\r\n")
        return sb.toString()
    }

    /** 125050 -> "1250.50", -5 -> "-0.05". Всегда две цифры после точки: без локали и без округления. */
    fun amount(minor: Long): String = BigDecimal(minor).movePointLeft(2).setScale(2).toPlainString()

    /**
     * Ячейка по RFC 4180. Текст, который таблица приняла бы за формулу (=, +, -, @, таб), получает впереди апостроф,
     * иначе заметка вроде «=HYPERLINK(...)» выполнилась бы при открытии файла в Excel или Sheets.
     */
    fun cell(value: String): String {
        val safe = if (value.isNotEmpty() && value[0] in "=+-@\t\r") "'$value" else value
        return if (safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
    }
}
