package com.example.voicewallet.domain

enum class FinanceError {
    INVALID_AMOUNT,
    SAME_ACCOUNT,
    ACCOUNT_NOT_FOUND,
    ACCOUNT_ARCHIVED,
    /** Удаление последнего рабочего счёта оставило бы приложение без счетов. */
    LAST_ACCOUNT,
    BLANK_NAME,
    DUPLICATE_NAME,
    CATEGORY_NOT_FOUND,
    CATEGORY_PROTECTED,
    GOAL_NOT_FOUND,
    INSUFFICIENT_FUNDS,
    INSUFFICIENT_GOAL_FUNDS,
    SCHEDULE_NOT_FOUND,
    /** Эта дата расписания уже записана или пропущена. */
    ALREADY_RECORDED,
    /** Срок платежа ещё не наступил или расписание на паузе. */
    NOT_DUE,
    /** Данные изменились, пока пользователь подтверждал. */
    STALE,
}

sealed interface OpResult<out T> {
    data class Ok<T>(val value: T) : OpResult<T>
    data class Err(val error: FinanceError) : OpResult<Nothing>
}

/** Проверки финансовых операций. Чистый Kotlin, без доступа к БД. */
object FinanceRules {

    /** null — перевод допустим. */
    fun validateTransfer(
        fromId: Long,
        toId: Long,
        amountMinor: Long,
        fromArchived: Boolean,
        toArchived: Boolean,
    ): FinanceError? = when {
        amountMinor <= 0 -> FinanceError.INVALID_AMOUNT
        fromId == toId -> FinanceError.SAME_ACCOUNT
        fromArchived || toArchived -> FinanceError.ACCOUNT_ARCHIVED
        else -> null
    }

    /** Пределы текста; их же проверяет резервная копия, поэтому длиннее сохранять нельзя. */
    const val MAX_NAME = 200
    const val MAX_NOTE = 2_000

    fun normalizeNote(raw: String): String = raw.trim().take(MAX_NOTE)

    /** Название счёта или цели: без пробелов по краям, не пустое, не длиннее [MAX_NAME]. */
    fun normalizeName(raw: String): String? =
        raw.trim().replace(Regex("\\s+"), " ").take(MAX_NAME).trim().ifEmpty { null }
}
