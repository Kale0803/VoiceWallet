package com.example.voicewallet.data

import androidx.room.withTransaction
import com.example.voicewallet.domain.CategoryRules
import com.example.voicewallet.domain.FinanceError
import com.example.voicewallet.domain.OpResult
import kotlinx.coroutines.flow.Flow

class CategoryRepository(private val db: AppDatabase) {
    private val dao = db.categoryDao()

    fun observeAll(): Flow<List<CategoryEntity>> = dao.observeAll()

    /** @param existingNames названия категорий этого типа, уже показанные пользователю — для проверки дублей. */
    suspend fun create(
        name: String,
        type: TxType,
        iconKey: String,
        colorArgb: Long,
        existingNames: Collection<String>,
    ): OpResult<String> {
        val clean = CategoryRules.normalizeName(name) ?: return OpResult.Err(FinanceError.BLANK_NAME)
        if (CategoryRules.isDuplicate(clean, existingNames)) return OpResult.Err(FinanceError.DUPLICATE_NAME)
        return db.withTransaction {
            val id = "c_" + System.currentTimeMillis()
            dao.insert(
                CategoryEntity(
                    id = id, type = type, customName = clean, iconKey = iconKey, colorArgb = colorArgb,
                    isBuiltIn = false, isHidden = false, sortOrder = dao.maxSortOrder(type) + 1,
                )
            )
            OpResult.Ok(id)
        }
    }

    /** Название и оформление. [name] = null или пусто у встроенной возвращает название по умолчанию. */
    suspend fun edit(
        id: String,
        name: String?,
        iconKey: String,
        colorArgb: Long,
        existingNames: Collection<String>,
    ): OpResult<Unit> = db.withTransaction {
        val cat = dao.getById(id) ?: return@withTransaction OpResult.Err(FinanceError.CATEGORY_NOT_FOUND)
        val clean = name?.let { CategoryRules.normalizeName(it) }
        if (clean == null && !cat.isBuiltIn) return@withTransaction OpResult.Err(FinanceError.BLANK_NAME)
        if (clean != null && !clean.equals(cat.customName, ignoreCase = true) &&
            CategoryRules.isDuplicate(clean, existingNames)
        ) return@withTransaction OpResult.Err(FinanceError.DUPLICATE_NAME)
        dao.update(cat.copy(customName = clean, iconKey = iconKey, colorArgb = colorArgb))
        OpResult.Ok(Unit)
    }

    suspend fun setHidden(id: String, hidden: Boolean): OpResult<Unit> = db.withTransaction {
        val cat = dao.getById(id) ?: return@withTransaction OpResult.Err(FinanceError.CATEGORY_NOT_FOUND)
        if (hidden && !CategoryRules.canHide(id)) return@withTransaction OpResult.Err(FinanceError.CATEGORY_PROTECTED)
        dao.update(cat.copy(isHidden = hidden))
        OpResult.Ok(Unit)
    }
}
