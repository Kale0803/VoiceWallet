package com.example.voicewallet.domain

/** Реакция Noodle в авто-режиме «по балансу». */
enum class NoodleReaction { AKCHA_BAR, ZEN, THIS_IS_FINE, DOSHIK, WHERE_SOM }

object NoodleBudgetRules {
    /**
     * Реакция по остатку бюджета, который задал пользователь, в процентах (без привязки к суммам):
     * больше 60% — «Акча бар», 25–60% — «дзен», 10–25% — «всё нормально», меньше 10% — «лапша»,
     * ничего не осталось — «где мои сомы». null — бюджета нет, авто-режиму не от чего считать.
     */
    fun reaction(limitMinor: Long, spentMinor: Long): NoodleReaction? {
        if (limitMinor <= 0) return null
        val left = limitMinor - spentMinor
        // Целочисленно, без деления: деньги хранятся в минорных единицах.
        return when {
            left <= 0 -> NoodleReaction.WHERE_SOM
            left * 100 > limitMinor * 60 -> NoodleReaction.AKCHA_BAR
            left * 100 >= limitMinor * 25 -> NoodleReaction.ZEN
            left * 100 >= limitMinor * 10 -> NoodleReaction.THIS_IS_FINE
            else -> NoodleReaction.DOSHIK
        }
    }
}
