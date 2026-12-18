package com.example.voicewallet.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Категория операций. Встроенные (id совпадает с ключом [Category]) можно переименовать,
 * перекрасить и скрыть; свои — создавать. Удалять нельзя, только скрывать: старые операции
 * продолжают ссылаться на категорию по id и всегда отображаются корректно.
 */
@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey val id: String,
    val type: TxType,
    /** null — взять локализованное имя встроенной категории. */
    val customName: String?,
    val iconKey: String,
    /** ARGB, например 0xFFF59E0B. */
    val colorArgb: Long,
    val isBuiltIn: Boolean,
    val isHidden: Boolean,
    val sortOrder: Int,
)
