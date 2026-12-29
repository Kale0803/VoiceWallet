package com.example.voicewallet.domain

/** Реакция Noodle в авто-режиме «по балансу». */
enum class BudgetMeme { AKCHA_BAR, ZEN, THIS_IS_FINE, DOSHIK, WHERE_SOM }

object BudgetMemeRules {
    /**
     * Реакция по остатку бюджета, который задал пользователь, в процентах (без привязки к суммам):
     * больше 60% — «Акча бар», 25–60% — «дзен», 10–25% — «всё нормально», меньше 10% — «лапша»,
     * ничего не осталось — «где мои сомы». null — бюджета нет, авто-режиму не от чего считать.
     */
    fun reaction(limitMinor: Long, spentMinor: Long): BudgetMeme? {
        if (limitMinor <= 0) return null
        val left = limitMinor - spentMinor
        // Целочисленно, без деления: деньги хранятся в минорных единицах.
        return when {
            left <= 0 -> BudgetMeme.WHERE_SOM
            left * 100 > limitMinor * 60 -> BudgetMeme.AKCHA_BAR
            left * 100 >= limitMinor * 25 -> BudgetMeme.ZEN
            left * 100 >= limitMinor * 10 -> BudgetMeme.THIS_IS_FINE
            else -> BudgetMeme.DOSHIK
        }
    }
}
