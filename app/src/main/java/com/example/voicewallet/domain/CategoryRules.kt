package com.example.voicewallet.domain

/** Правила редактирования категорий. Чистый Kotlin. */
object CategoryRules {
    /** «Прочие» категории — запасной вариант для нераспознанного; скрывать их нельзя. */
    private val PROTECTED = setOf("other_expense", "other_income")

    fun canHide(id: String): Boolean = id !in PROTECTED

    fun normalizeName(raw: String): String? =
        raw.trim().replace(Regex("\\s+"), " ").takeIf { it.isNotEmpty() && it.length <= 40 }

    /** Одинаковые названия (без учёта регистра) в пределах одного типа не допускаются. */
    fun isDuplicate(name: String, existingNames: Collection<String>): Boolean =
        existingNames.any { it.trim().equals(name.trim(), ignoreCase = true) }
}
