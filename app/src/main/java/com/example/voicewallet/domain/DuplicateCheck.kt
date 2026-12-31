package com.example.voicewallet.domain

import com.example.voicewallet.data.TransactionEntity
import com.example.voicewallet.data.TxType
import kotlin.math.abs

/** Заметить повтор: то же самое распознали или нажали второй раз. Только предупреждение, не запрет. */
object DuplicateCheck {
    const val WINDOW_MS = 2 * 60_000L

    /**
     * Есть ли только что записанная такая же операция. Время операции равно времени записи минус названные дни,
     * поэтому близкие значения означают «записана только что на ту же дату».
     */
    fun isRepeat(
        saved: List<TransactionEntity>,
        type: TxType,
        amountMinor: Long,
        accountId: Long,
        timestamp: Long,
    ): Boolean = saved.any {
        it.type == type && it.amountMinor == amountMinor && it.accountId == accountId &&
            abs(it.timestamp - timestamp) <= WINDOW_MS
    }
}
