package com.example.voicewallet.data

import kotlinx.coroutines.flow.Flow

class TransactionRepository(private val dao: TransactionDao) {
    fun observeAll(): Flow<List<TransactionEntity>> = dao.observeAll()

    /** Вставляет новую запись или обновляет существующую (id != 0). */
    suspend fun save(tx: TransactionEntity) {
        if (tx.id == 0L) dao.insert(tx) else dao.update(tx)
    }

    suspend fun delete(tx: TransactionEntity) = dao.delete(tx)

    /** Возвращает удалённую запись с прежним id (для «Отменить»). */
    suspend fun restore(tx: TransactionEntity) {
        dao.insert(tx)
    }
}
