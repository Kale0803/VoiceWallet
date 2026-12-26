package com.example.voicewallet.data

import androidx.room.withTransaction
import com.example.voicewallet.domain.CategoryNames
import com.example.voicewallet.domain.CategoryRules
import com.example.voicewallet.domain.NewCategory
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

    /**
     * Создаёт предложенную категорию (или берёт уже существующую такую же) и выполняет [save] с её id.
     * Одна транзакция: не сохранилась операция — не остаётся и пустой категории.
     */
    suspend fun <T> saveWithCategory(
        new: NewCategory,
        displayName: (CategoryEntity) -> String,
        save: suspend (categoryId: String) -> T,
    ): T = db.withTransaction {
        val all = dao.all()
        val existing = all.firstOrNull { it.id == new.stableId }
            ?: CategoryNames.find(new.name, new.type, all, displayName)
        val id = existing?.id ?: (new.stableId ?: "c_" + System.currentTimeMillis()).also { id ->
            dao.insert(
                CategoryEntity(
                    id = id, type = new.type, customName = CategoryRules.normalizeName(new.name), iconKey = new.iconKey,
                    colorArgb = new.colorArgb, isBuiltIn = false, isHidden = false, sortOrder = dao.maxSortOrder(new.type) + 1,
                )
            )
        }
        save(id)
    }

    /**
     * Удаляет свою категорию. Операции переносятся в [moveToId] того же типа (ни одна не теряется),
     * бюджет удаляемой категории убирается. Встроенные можно только скрыть.
     */
    suspend fun delete(id: String, moveToId: String): OpResult<Int> = db.withTransaction {
        val cat = dao.getById(id) ?: return@withTransaction OpResult.Err(FinanceError.CATEGORY_NOT_FOUND)
        if (cat.isBuiltIn) return@withTransaction OpResult.Err(FinanceError.CATEGORY_PROTECTED)
        val target = dao.getById(moveToId)
        if (target == null || target.id == id || target.type != cat.type) {
            return@withTransaction OpResult.Err(FinanceError.CATEGORY_NOT_FOUND)
        }
        val moved = dao.operationCount(id)
        dao.moveOperations(id, moveToId)
        dao.moveSchedules(id, moveToId)
        dao.deleteBudget(id)
        dao.delete(id)
        OpResult.Ok(moved)
    }

    suspend fun setHidden(id: String, hidden: Boolean): OpResult<Unit> = db.withTransaction {
        val cat = dao.getById(id) ?: return@withTransaction OpResult.Err(FinanceError.CATEGORY_NOT_FOUND)
        if (hidden && !CategoryRules.canHide(id)) return@withTransaction OpResult.Err(FinanceError.CATEGORY_PROTECTED)
        dao.update(cat.copy(isHidden = hidden))
        OpResult.Ok(Unit)
    }
}
