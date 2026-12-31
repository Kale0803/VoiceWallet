package com.example.voicewallet.security

/** Сколько ждать после провального входа по PIN, прежде чем пустить пробовать снова (сохраняется в настройках защиты). */
const val PIN_LOCKOUT_THRESHOLD = 5
const val PIN_LOCKOUT_SECONDS = 30

/** Через сколько снова запрашивать разблокировку после ухода приложения в фон. */
enum class AutoLockOption(val minutes: Int?) {
    IMMEDIATELY(0),
    MIN_1(1),
    MIN_5(5),
    MIN_15(15),
    /** Блокировка только при настоящем перезапуске процесса, не при каждом возврате в приложение. */
    NEVER(null);

    companion object {
        fun fromName(name: String?): AutoLockOption = entries.firstOrNull { it.name == name } ?: IMMEDIATELY
    }
}

/**
 * Решение «показывать ли экран блокировки сейчас» — чистая функция без Android-зависимостей,
 * поэтому её можно проверить обычным JUnit-тестом.
 *
 * [cold] — настоящий холодный старт процесса (как заставка): если защита включена, блокируем всегда,
 * независимо от выбранного таймаута. [pausedAtMillis] — когда приложение в этом процессе последний раз
 * уходило в фон; null, если ещё не уходило.
 */
object AppLockLogic {
    fun shouldLockOnForeground(
        configured: Boolean,
        cold: Boolean,
        option: AutoLockOption,
        pausedAtMillis: Long?,
        nowMillis: Long,
    ): Boolean {
        if (!configured) return false
        if (cold) return true
        if (option == AutoLockOption.NEVER) return false
        val paused = pausedAtMillis ?: return false
        val elapsedMinutes = (nowMillis - paused).coerceAtLeast(0) / 60_000.0
        val timeout = option.minutes ?: return false
        return elapsedMinutes >= timeout
    }
}
