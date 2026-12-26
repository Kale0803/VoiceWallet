package com.example.voicewallet.domain

/** Серия быстрых нажатий на номер версии. Пауза длиннее [MAX_GAP_MILLIS] начинает счёт заново. */
class SecretTapCounter {
    private var count = 0
    private var lastAt = 0L

    sealed interface Result {
        /** Обычное нажатие: ничего не показываем. */
        data object Nothing : Result
        data class Hint(val left: Int) : Result
        data object Open : Result
    }

    fun tap(now: Long): Result {
        if (count > 0 && now - lastAt > MAX_GAP_MILLIS) count = 0
        lastAt = now
        count++
        return when {
            count >= TAPS -> {
                count = 0
                Result.Open
            }
            count >= HINT_FROM -> Result.Hint(TAPS - count)
            else -> Result.Nothing
        }
    }

    companion object {
        const val TAPS = 7
        const val HINT_FROM = 4
        const val MAX_GAP_MILLIS = 700L
    }
}
