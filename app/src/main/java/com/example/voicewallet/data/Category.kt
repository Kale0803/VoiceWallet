package com.example.voicewallet.data

import androidx.annotation.StringRes
import com.example.voicewallet.R

enum class TxType { EXPENSE, INCOME }

/** Встроенные категории. В БД хранится [key], поэтому его менять нельзя. */
enum class Category(val key: String, val type: TxType, @StringRes val label: Int) {
    FOOD("food", TxType.EXPENSE, R.string.cat_food),
    TRANSPORT("transport", TxType.EXPENSE, R.string.cat_transport),
    HOME("home", TxType.EXPENSE, R.string.cat_home),
    HEALTH("health", TxType.EXPENSE, R.string.cat_health),
    FUN("fun", TxType.EXPENSE, R.string.cat_fun),
    SHOPPING("shopping", TxType.EXPENSE, R.string.cat_shopping),
    BILLS("bills", TxType.EXPENSE, R.string.cat_bills),
    EDUCATION("education", TxType.EXPENSE, R.string.cat_education),
    OTHER_EXPENSE("other_expense", TxType.EXPENSE, R.string.cat_other_expense),

    SALARY("salary", TxType.INCOME, R.string.cat_salary),
    GIFT("gift", TxType.INCOME, R.string.cat_gift),
    FREELANCE("freelance", TxType.INCOME, R.string.cat_freelance),
    OTHER_INCOME("other_income", TxType.INCOME, R.string.cat_other_income);

    companion object {
        fun fromKey(key: String): Category =
            entries.firstOrNull { it.key == key } ?: OTHER_EXPENSE

        fun fromKeyOrNull(key: String): Category? = entries.firstOrNull { it.key == key }

        fun forType(type: TxType): List<Category> = entries.filter { it.type == type }

        fun defaultFor(type: TxType): Category =
            if (type == TxType.EXPENSE) OTHER_EXPENSE else OTHER_INCOME
    }
}
