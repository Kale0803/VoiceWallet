package com.example.voicewallet.ui

import androidx.annotation.StringRes
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.voicewallet.R
import com.example.voicewallet.domain.CardLive
import com.example.voicewallet.domain.BudgetMemeRules
import com.example.voicewallet.domain.BudgetMeme

enum class CardGroup(@StringRes val title: Int) {
    LIVE(R.string.card_group_live),
    PREMIUM(R.string.card_group_premium),
    LOCAL_NATURE(R.string.card_group_local),
    GLASS_AESTHETIC(R.string.card_group_glass),
    RETRO_TECH(R.string.card_group_retro),
    MEMES(R.string.card_group_memes),
    CLASSIC(R.string.card_group_classic),
    NOODLE_SCENES(R.string.card_group_noodle),
    MINIMAL(R.string.card_group_minimal),
    ABSTRACT(R.string.card_group_abstract),
    NATURE(R.string.card_group_nature),
}

/** Подписи мемных карточек зависят от того, как идут дела в этом месяце. */
private class Mood(@StringRes val good: Int, @StringRes val bad: Int, @StringRes val empty: Int)

/** Неизменная подпись для стилей, где настроение месяца не важно. */
private fun fixed(@StringRes text: Int) = Mood(text, text, text)

/**
 * То, что у стиля зависит от темы: в [CardStyle.colors] лежит тёмный вариант, здесь — светлый фон
 * и цвета текста. [muted] — второстепенные надписи на тёмном, [lightInk]/[lightMuted] — на светлой теме.
 */
private class Themed(
    val lightColors: List<Color>,
    val muted: Color,
    val lightInk: Color? = null,
    val lightMuted: Color? = null,
)

private class Stickers(val good: String, val bad: String, val empty: String)

private fun skinArt(art: Int, accent: Long, fx: SkinFx = SkinFx.SHEEN, framePadding: Dp? = null) =
    Skin(art, Color(accent), fx, framePadding)

private fun meme(art: Int) = Skin(art, Color(0xFFFF8A3D), SkinFx.STICKER)

private val white = Color.White
private val darkInk = Color(0xFF16161D)

/**
 * Стили карточки баланса. Простые нарисованы кодом; дизайнерские скины ([skin]) — с иллюстрациями
 * из drawable-nodpi (`skin_<id>.webp`).
 * Имя элемента хранится в настройках, поэтому переименовывать их нельзя.
 */
enum class CardStyle(
    val group: CardGroup,
    @StringRes val title: Int,
    val colors: List<Color>,
    private val baseInk: Color = white,
    val outlined: Boolean = false,
    private val sticker: String? = null,
    private val mood: Mood? = null,
    private val themed: Themed? = null,
    private val moodStickers: Stickers? = null,
    /** Живая карточка: сцена внутри, меняется от действий и реагирует на нажатие. */
    val live: LiveKind? = null,
    /** Значок на миниатюре в студии. */
    val emblem: String? = null,
    /** Дизайнерский скин с иллюстрацией. */
    val skin: Skin? = null,
    private val art: DrawScope.(isDark: Boolean) -> Unit = {},
) {
    VIOLET(CardGroup.CLASSIC, R.string.card_violet, listOf(Color(0xFF1F1B4D), Color(0xFF352A8F), Color(0xFF5B3DB8))),
    OCEAN(CardGroup.CLASSIC, R.string.card_ocean, listOf(Color(0xFF06283D), Color(0xFF0B5A7A), Color(0xFF1189A8))),
    EMERALD(CardGroup.CLASSIC, R.string.card_emerald, listOf(Color(0xFF052E24), Color(0xFF0B5D45), Color(0xFF12825E))),
    SIGNATURE(CardGroup.CLASSIC, R.string.card_signature, listOf(Color(0xFF161513), Color(0xFF2A2724)), baseInk = Color(0xFFF6F2E9), art = {
        drawCircle(Color(0xFFFF8A3D), radius = 7f * density, center = Offset(size.width - 34f * density, size.height * 0.42f))
    }),

    GRAPHITE(CardGroup.MINIMAL, R.string.card_graphite, listOf(Color(0xFF26272E), Color(0xFF26272E)), outlined = true),
    PAPER(CardGroup.MINIMAL, R.string.card_paper, listOf(Color(0xFFF7F4EC), Color(0xFFF7F4EC)), baseInk = darkInk, outlined = true),
    BLACK(CardGroup.MINIMAL, R.string.card_black, listOf(Color(0xFF000000), Color(0xFF000000)), outlined = true),
    LINE(CardGroup.MINIMAL, R.string.card_line, listOf(Color(0xFF1B1C22), Color(0xFF1B1C22)), art = {
        drawRect(Color(0xFFFF8A3D), size = size.copy(width = 6f * density))
    }),

    AURORA(CardGroup.ABSTRACT, R.string.card_aurora, listOf(Color(0xFF101430), Color(0xFF101430)), art = {
        glow(Color(0xFF2BE0A8), 0.15f, 0.1f, 0.65f)
        glow(Color(0xFF8B5CF6), 0.85f, 0.25f, 0.7f)
        glow(Color(0xFFEC4899), 0.6f, 1.05f, 0.55f)
    }),
    WAVES(CardGroup.ABSTRACT, R.string.card_waves, listOf(Color(0xFF231557), Color(0xFF44107A)), art = {
        wave(0.62f, 0.10f, Color(0x33FF6FD8))
        wave(0.74f, -0.08f, Color(0x333FD8FF))
        wave(0.86f, 0.06f, Color(0x40FFFFFF))
    }),
    SHAPES(CardGroup.ABSTRACT, R.string.card_shapes, listOf(Color(0xFFB4235A), Color(0xFF7A1FA2)), art = {
        drawCircle(Color(0x33FFD166), size.height * 0.45f, Offset(size.width * 0.9f, size.height * 0.1f))
        drawCircle(Color(0x2606D6A0), size.height * 0.3f, Offset(size.width * 0.72f, size.height * 0.95f))
        drawRect(Color(0x22FFFFFF), topLeft = Offset(size.width * 0.55f, -size.height * 0.1f), size = size.copy(width = size.width * 0.12f))
    }),
    ORBITS(CardGroup.ABSTRACT, R.string.card_orbits, listOf(Color(0xFF0B1020), Color(0xFF1C2A52)), art = {
        val center = Offset(size.width * 0.92f, size.height * 0.2f)
        for (i in 1..5) drawCircle(Color.White.copy(alpha = 0.13f), size.height * 0.17f * i, center, style = Stroke(1.5f * density))
        drawCircle(Color(0xFFFF8A3D), 6f * density, Offset(center.x - size.height * 0.51f, center.y))
    }),

    OBSIDIAN_TITANIUM(
        CardGroup.PREMIUM, R.string.card_skin_obsidian_titanium, listOf(Color(0xFF0C0F18), Color(0xFF1B2133)),
        skin = skinArt(R.drawable.skin_obsidian_titanium, 0xFFD9B86C, framePadding = 22.dp),
    ),
    SWISS_MONOLITH(
        CardGroup.PREMIUM, R.string.card_skin_swiss_monolith, listOf(Color(0xFF202023), Color(0xFF2C2C30)),
        skin = skinArt(R.drawable.skin_swiss_monolith, 0xFFFF4D2D),
    ),
    LIQUID_CHROME(
        CardGroup.PREMIUM, R.string.card_skin_liquid_chrome, listOf(Color(0xFF161B2E), Color(0xFF2F3A56)),
        skin = skinArt(R.drawable.skin_liquid_chrome, 0xFFC7D2FE),
    ),
    ISSYK_KUL_DUSK(
        CardGroup.LOCAL_NATURE, R.string.card_skin_issyk_kul_dusk, listOf(Color(0xFF0E1A33), Color(0xFF0F6B73)),
        skin = skinArt(R.drawable.skin_issyk_kul_dusk, 0xFFC89B3C, framePadding = 36.dp),
    ),
    ALA_ARCHA_MIST(
        CardGroup.LOCAL_NATURE, R.string.card_skin_ala_archa_mist, listOf(Color(0xFF142228), Color(0xFF2E4E52)),
        skin = skinArt(R.drawable.skin_ala_archa_mist, 0xFFE8D5A8, SkinFx.MIST),
    ),
    SHYRDAK_GOLD(
        CardGroup.LOCAL_NATURE, R.string.card_skin_shyrdak_gold, listOf(Color(0xFF191426), Color(0xFF231B36)),
        skin = skinArt(R.drawable.skin_shyrdak_gold, 0xFFC89B3C, framePadding = 22.dp),
    ),
    AURORA_GLASS(
        CardGroup.GLASS_AESTHETIC, R.string.card_skin_aurora_glass, listOf(Color(0xFF0E1426), Color(0xFF17223F)),
        skin = skinArt(R.drawable.skin_aurora_glass, 0xFF2CD9C5, SkinFx.BREATHE),
    ),
    ESPRESSO_NOIR(
        CardGroup.GLASS_AESTHETIC, R.string.card_skin_espresso_noir, listOf(Color(0xFF1A1412), Color(0xFF3A2920)),
        skin = skinArt(R.drawable.skin_espresso_noir, 0xFFD9A066),
    ),
    MATCHA_FROST(
        CardGroup.GLASS_AESTHETIC, R.string.card_skin_matcha_frost, listOf(Color(0xFF16241E), Color(0xFF284739)),
        skin = skinArt(R.drawable.skin_matcha_frost, 0xFFC5D6B8),
    ),
    TERMINAL_AMBER(
        CardGroup.RETRO_TECH, R.string.card_skin_terminal_amber, listOf(Color(0xFF0D0E0B), Color(0xFF17150C)),
        skin = skinArt(R.drawable.skin_terminal_amber, 0xFFFFB648, SkinFx.CONSOLE),
    ),
    NIGHT_BISHKEK(
        CardGroup.RETRO_TECH, R.string.card_skin_night_bishkek, listOf(Color(0xFF0D111C), Color(0xFF141B2E)),
        skin = skinArt(R.drawable.skin_night_bishkek, 0xFF2CD9C5, SkinFx.BOKEH),
    ),
    MEME_NOODLE_THIS_IS_FINE(
        CardGroup.MEMES, R.string.card_skin_meme_noodle_this_is_fine, listOf(Color(0xFF182C4C), Color(0xFF191C42)),
        mood = fixed(R.string.quip_noodle_this_is_fine), skin = meme(R.drawable.skin_meme_noodle_this_is_fine),
    ),
    MEME_NOODLE_DOSHIK(
        CardGroup.MEMES, R.string.card_skin_meme_noodle_doshik, listOf(Color(0xFF0A1022), Color(0xFF191C42)),
        mood = fixed(R.string.quip_noodle_doshik), skin = meme(R.drawable.skin_meme_noodle_doshik),
    ),
    MEME_NOODLE_AKCHA_BAR(
        CardGroup.MEMES, R.string.card_skin_meme_noodle_akcha_bar, listOf(Color(0xFF0F142C), Color(0xFF191C42)),
        mood = fixed(R.string.quip_noodle_akcha_bar), skin = meme(R.drawable.skin_meme_noodle_akcha_bar),
    ),
    MEME_NOODLE_WHERE_SOM(
        CardGroup.MEMES, R.string.card_skin_meme_noodle_where_som, listOf(Color(0xFF0D1027), Color(0xFF191C42)),
        mood = fixed(R.string.quip_noodle_where_som), skin = meme(R.drawable.skin_meme_noodle_where_som),
    ),
    MEME_NOODLE_KONOK(
        CardGroup.MEMES, R.string.card_skin_meme_noodle_konok, listOf(Color(0xFF0B0F22), Color(0xFF191C42)),
        mood = fixed(R.string.quip_noodle_konok), skin = meme(R.drawable.skin_meme_noodle_konok),
    ),
    MEME_NOODLE_MARSHRUTKA(
        CardGroup.MEMES, R.string.card_skin_meme_noodle_marshrutka, listOf(Color(0xFF0D1025), Color(0xFF191C42)),
        mood = fixed(R.string.quip_noodle_marshrutka), skin = meme(R.drawable.skin_meme_noodle_marshrutka),
    ),
    MEME_NOODLE_ZEN(
        CardGroup.MEMES, R.string.card_skin_meme_noodle_zen, listOf(Color(0xFF0C122C), Color(0xFF191C42)),
        mood = fixed(R.string.quip_noodle_zen), skin = meme(R.drawable.skin_meme_noodle_zen),
    ),
    MEME_NOODLE_SPEEDRUN(
        CardGroup.MEMES, R.string.card_skin_meme_noodle_speedrun, listOf(Color(0xFF0C112D), Color(0xFF191C42)),
        mood = fixed(R.string.quip_noodle_speedrun), skin = meme(R.drawable.skin_meme_noodle_speedrun),
    ),

    PAYDAY_COUNTDOWN(
        CardGroup.NOODLE_SCENES, R.string.card_payday, listOf(Color(0xFF1E293B), Color(0xFF334155), Color(0xFF0F766E)),
        baseInk = Color(0xFFF8FAFC),
        themed = Themed(listOf(Color(0xFF25364A), Color(0xFF2E5266), Color(0xFF0F766E)), muted = Color(0xFFCBD5E1)),
        mood = Mood(R.string.mood_payday_good, R.string.mood_payday_bad, R.string.mood_payday_empty),
        moodStickers = Stickers("🎉", "⏳", "📅"),
        art = { paydayCountdown(it) },
    ),
    EMPTY_POCKET(
        CardGroup.NOODLE_SCENES, R.string.card_pocket, listOf(Color(0xFF3B2F2F), Color(0xFF5A4638), Color(0xFF2C221E)),
        baseInk = Color(0xFFFFF8F0),
        themed = Themed(listOf(Color(0xFF4B3C3A), Color(0xFF6B5343), Color(0xFF3B2E28)), muted = Color(0xFFE2CFC0)),
        mood = Mood(R.string.mood_pocket_good, R.string.mood_pocket_bad, R.string.mood_pocket_empty),
        moodStickers = Stickers("🪙", "💨", "💨"),
        art = { emptyPocket(it) },
    ),
    LONG_RECEIPT(
        CardGroup.NOODLE_SCENES, R.string.card_receipt, listOf(Color(0xFF2D2A32), Color(0xFF433A4F), Color(0xFF1E1B24)),
        themed = Themed(listOf(Color(0xFF3A3542), Color(0xFF524760), Color(0xFF2B2633)), muted = Color(0xFFD8D2E1)),
        sticker = "🧾",
        mood = Mood(R.string.mood_receipt_good, R.string.mood_receipt_bad, R.string.mood_receipt_empty),
        art = { longReceipt(it) },
    ),
    MIDNIGHT_RAMEN(
        CardGroup.NOODLE_SCENES, R.string.card_ramen, listOf(Color(0xFF4A1D1F), Color(0xFF7C2D12), Color(0xFF9A3412)),
        baseInk = Color(0xFFFFF7ED),
        themed = Themed(listOf(Color(0xFF5F2426), Color(0xFF923616), Color(0xFFB44318)), muted = Color(0xFFFED7AA)),
        sticker = "🍜",
        mood = Mood(R.string.mood_ramen_good, R.string.mood_ramen_bad, R.string.mood_ramen_empty),
        art = { midnightRamen(it) },
    ),

    SUNSET(CardGroup.NATURE, R.string.card_sunset, listOf(Color(0xFF3B1C5A), Color(0xFFB8456B), Color(0xFFE8884A)), art = {
        drawCircle(Color(0x66FFE08A), size.height * 0.24f, Offset(size.width * 0.84f, size.height * 0.45f))
    }),
    MOUNTAINS(CardGroup.NATURE, R.string.card_mountains, listOf(Color(0xFF12355B), Color(0xFF3D7EA6)), art = {
        ridge(Color(0x550B1F33), 0.55f, 0.28f, 0.68f, 0.36f)
        ridge(Color(0x880B1F33), 0.82f, 0.52f, 0.9f, 0.6f)
    }),
    NIGHT(CardGroup.NATURE, R.string.card_night, listOf(Color(0xFF020617), Color(0xFF172554)), art = {
        stars()
        drawCircle(Color(0xFFF6F2E9), 16f * density, Offset(size.width * 0.85f, size.height * 0.44f))
        drawCircle(Color(0xFF07102A), 15f * density, Offset(size.width * 0.85f - 8f * density, size.height * 0.44f - 5f * density))
    }),
    ISSYK_KUL(
        CardGroup.NATURE, R.string.card_issyk_kul, listOf(Color(0xFF0C4A6E), Color(0xFF0284C7), Color(0xFF0F766E)),
        baseInk = Color(0xFFF0F9FF),
        themed = Themed(listOf(Color(0xFF0369A1), Color(0xFF0EA5E9), Color(0xFF0D9488)), muted = Color(0xFFBAE6FD)),
        mood = fixed(R.string.mood_issyk_kul),
        art = { issykKul(it) },
    ),
    LEDGER_GRID(
        CardGroup.MINIMAL, R.string.card_ledger, listOf(Color(0xFF1B2430), Color(0xFF222E3D), Color(0xFF17202A)),
        baseInk = Color(0xFFF1F5F9),
        outlined = true,
        themed = Themed(
            listOf(Color(0xFFF4F1EA), Color(0xFFEAE4D7), Color(0xFFDFD7C5)),
            muted = Color(0xFF94A3B8),
            lightInk = Color(0xFF1E293B),
            lightMuted = Color(0xFF475569),
        ),
        mood = fixed(R.string.mood_ledger),
        art = { ledgerGrid(it) },
    ),
    LIVE_NOODLE(
        CardGroup.LIVE, R.string.card_live_noodle, listOf(Color(0xFF3A2419), Color(0xFF6C422B), Color(0xFF8A5A32)),
        live = LiveKind.NOODLE, emblem = "🐱",
    ),
    LIVE_SHIELD(
        CardGroup.LIVE, R.string.card_live_shield, listOf(Color(0xFF0F2740), Color(0xFF17486A), Color(0xFF1F6470)),
        live = LiveKind.SHIELD, emblem = "🛡️",
    ),
    LIVE_VAULT(
        CardGroup.LIVE, R.string.card_live_vault, listOf(Color(0xFF1B2440), Color(0xFF303F66), Color(0xFF3F636B)),
        live = LiveKind.VAULT, emblem = "🔐",
    ),
    LIVE_AQUARIUM(
        CardGroup.LIVE, R.string.card_live_aquarium, listOf(Color(0xFF062A3F), Color(0xFF0A4F6E), Color(0xFF0B6F78)),
        live = LiveKind.AQUARIUM, emblem = "🐠",
    ),
    LIVE_GARDEN(
        CardGroup.LIVE, R.string.card_live_garden, listOf(Color(0xFF10291C), Color(0xFF1D4A33), Color(0xFF35663F)),
        live = LiveKind.GARDEN, emblem = "🌱",
    ),
    LIVE_RADAR(
        CardGroup.LIVE, R.string.card_live_radar, listOf(Color(0xFF101B2B), Color(0xFF173A46), Color(0xFF1F5A52)),
        live = LiveKind.RADAR, emblem = "📡",
    );


    fun colors(isDark: Boolean): List<Color> = if (isDark) colors else themed?.lightColors ?: colors

    fun ink(isDark: Boolean): Color = if (isDark) baseInk else themed?.lightInk ?: baseInk

    /** Второстепенные надписи: свой цвет из палитры стиля или приглушённый основной. */
    fun muted(isDark: Boolean): Color = if (skin != null) baseInk.copy(alpha = 0.88f) else
        (if (isDark) themed?.muted else themed?.lightMuted ?: themed?.muted) ?: ink(isDark).copy(alpha = 0.72f)

    /** Цвета стрелок подобраны под светлый или тёмный фон. */
    fun incomeTint(isDark: Boolean): Color = if (onLightCard(isDark)) Color(0xFF0B7A53) else Color(0xFF86F0C8)
    fun expenseTint(isDark: Boolean): Color = if (onLightCard(isDark)) Color(0xFFC0303D) else Color(0xFFFFB4BA)

    /** Тёмные чернила означают, что сама карточка светлая. */
    private fun onLightCard(isDark: Boolean) = ink(isDark).luminance() < 0.5f

    /** Идентификатор из спецификации скинов. */
    val id: String get() = name.lowercase()

    fun background(scope: DrawScope, isDark: Boolean) = with(scope) {
        // Под иллюстрацией фон ровный, чтобы её край не был виден; градиент скина — ниже, под плитками.
        if (skin != null) drawRect(colors.first()) else drawRect(Brush.linearGradient(colors(isDark)))
        art(isDark)
    }

    /** У стилей со своим рисунком эмодзи стоит мелко перед подписью: крупный лёг бы поверх рисунка. */
    val stickerInCaption: Boolean get() = themed != null

    fun sticker(data: BalanceData): String? {
        val s = moodStickers ?: return sticker
        return when (monthState(data)) {
            MonthState.GOOD -> s.good
            MonthState.BAD -> s.bad
            MonthState.EMPTY -> s.empty
        }
    }

    @StringRes
    fun caption(data: BalanceData): Int? {
        val m = mood ?: return null
        return when (monthState(data)) {
            MonthState.GOOD -> m.good
            MonthState.BAD -> m.bad
            MonthState.EMPTY -> m.empty
        }
    }

    companion object {
        /** Удалённые мемы прежней версии и то, чем они заменяются у тех, кто их выбрал. */
        private val replaced = mapOf(
            "CAT" to "MEME_NOODLE_THIS_IS_FINE",
            "ROCKET" to "MEME_NOODLE_THIS_IS_FINE",
            "ZEN" to "MEME_NOODLE_ZEN",
            "NOODLES" to "MEME_NOODLE_DOSHIK",
        )

        /** Понимает и имя из настроек, и идентификатор из спецификации (`obsidian_titanium`). */
        fun byName(name: String?): CardStyle {
            val wanted = replaced[name?.uppercase()] ?: name
            return entries.firstOrNull { it.name.equals(wanted, ignoreCase = true) } ?: VIOLET
        }

        fun forReaction(reaction: BudgetMeme): CardStyle = when (reaction) {
            BudgetMeme.AKCHA_BAR -> MEME_NOODLE_AKCHA_BAR
            BudgetMeme.ZEN -> MEME_NOODLE_ZEN
            BudgetMeme.THIS_IS_FINE -> MEME_NOODLE_THIS_IS_FINE
            BudgetMeme.DOSHIK -> MEME_NOODLE_DOSHIK
            BudgetMeme.WHERE_SOM -> MEME_NOODLE_WHERE_SOM
        }
    }

    /** Что показывать на самом деле: в авто-режиме при заданном бюджете скин выбирает Noodle. */
    fun orAuto(auto: Boolean, live: CardLive): CardStyle {
        if (!auto) return this
        return BudgetMemeRules.reaction(live.budgetLimit, live.budgetSpent)?.let(::forReaction) ?: this
    }
}

private enum class MonthState { GOOD, BAD, EMPTY }

private fun monthState(data: BalanceData) = when {
    data.total < 0 || data.expense > data.income && data.expense > 0 -> MonthState.BAD
    data.total == 0L -> MonthState.EMPTY
    else -> MonthState.GOOD
}

private fun DrawScope.glow(color: Color, x: Float, y: Float, radius: Float) {
    val center = Offset(size.width * x, size.height * y)
    val r = size.width * radius
    drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.55f), Color.Transparent), center, r), r, center)
}

private fun DrawScope.wave(level: Float, swing: Float, color: Color) {
    val y = size.height * level
    val a = size.height * swing
    val path = Path().apply {
        moveTo(0f, y)
        cubicTo(size.width * 0.3f, y - a * 2, size.width * 0.65f, y + a * 2, size.width, y - a)
        lineTo(size.width, size.height)
        lineTo(0f, size.height)
        close()
    }
    drawPath(path, color)
}

private fun DrawScope.ridge(color: Color, left: Float, peak: Float, valley: Float, right: Float) {
    val path = Path().apply {
        moveTo(0f, size.height * left)
        lineTo(size.width * 0.3f, size.height * peak)
        lineTo(size.width * 0.55f, size.height * valley)
        lineTo(size.width * 0.78f, size.height * right)
        lineTo(size.width, size.height * left)
        lineTo(size.width, size.height)
        lineTo(0f, size.height)
        close()
    }
    drawPath(path, color)
}

/** Звёзды на постоянных местах, чтобы карточка не «мигала» при перерисовке. */
private fun DrawScope.stars() {
    for (i in 0 until 40) {
        val x = (i * 73 % 101) / 101f
        val y = (i * 37 % 89) / 89f
        drawCircle(Color.White.copy(alpha = 0.25f + (i % 4) * 0.12f), (0.8f + i % 3 * 0.5f) * density, Offset(size.width * x, size.height * y))
    }
}

// Рисунки новых карточек держатся у правого и нижнего края: цифры и подписи слева остаются чистыми.

private fun DrawScope.at(x: Float, y: Float) = Offset(size.width * x, size.height * y)

private fun DrawScope.softLight(color: Color, center: Offset, radius: Float) {
    drawCircle(Brush.radialGradient(listOf(color, Color.Transparent), center, radius), radius, center)
}

private fun DrawScope.roundStroke(width: Float) = Stroke(width * density, cap = StrokeCap.Round)

private fun DrawScope.dashes(length: Float) = PathEffect.dashPathEffect(floatArrayOf(length * density, length * density))

private fun DrawScope.paydayCountdown(isDark: Boolean) {
    val line = Color.White.copy(alpha = if (isDark) 0.16f else 0.12f)
    val accent = Color(0xFF5EEAD4)
    val w = size.width * 0.22f
    val h = size.height * 0.42f
    val x = size.width * 0.72f
    val y = size.height * 0.12f
    softLight(Color(0xFF2DD4BF).copy(alpha = if (isDark) 0.18f else 0.12f), Offset(x + w * 0.6f, y + h * 0.7f), w * 1.4f)
    drawRoundRect(line, Offset(x, y), Size(w, h), CornerRadius(6f * density), style = roundStroke(1.2f))
    drawLine(line, Offset(x, y + h * 0.26f), Offset(x + w, y + h * 0.26f), 1f * density)
    for (pin in listOf(0.28f, 0.72f)) {
        drawLine(line, Offset(x + w * pin, y - 3f * density), Offset(x + w * pin, y + 4f * density), 1.5f * density, StrokeCap.Round)
    }
    for (row in 0..1) for (col in 0..2) {
        val color = if (row == 1 && col == 2) accent.copy(alpha = 0.5f) else line
        drawCircle(color, 2f * density, Offset(x + w * (0.24f + col * 0.26f), y + h * (0.50f + row * 0.24f)))
    }
    drawLine(line, at(0.56f, 0.80f), at(0.90f, 0.80f), 1.2f * density, StrokeCap.Round, dashes(4f))
    drawCircle(accent.copy(alpha = 0.45f), 3f * density, at(0.90f, 0.80f))
}

private fun DrawScope.emptyPocket(isDark: Boolean) {
    val line = Color(0xFFFFE4C4).copy(alpha = if (isDark) 0.14f else 0.12f)
    val pocket = Path().apply {
        moveTo(size.width * 0.68f, size.height * 0.54f)
        lineTo(size.width * 0.94f, size.height * 0.54f)
        lineTo(size.width * 0.94f, size.height * 0.88f)
        quadraticBezierTo(size.width * 0.81f, size.height * 1.02f, size.width * 0.68f, size.height * 0.88f)
        close()
    }
    drawPath(pocket, line, style = roundStroke(1.2f))
    drawLine(line, at(0.70f, 0.60f), at(0.92f, 0.60f), 1f * density, pathEffect = dashes(3f))
    val wind = Path().apply {
        moveTo(size.width * 0.62f, size.height * 0.36f)
        cubicTo(size.width * 0.72f, size.height * 0.28f, size.width * 0.80f, size.height * 0.40f, size.width * 0.88f, size.height * 0.26f)
    }
    val breeze = Path().apply {
        moveTo(size.width * 0.68f, size.height * 0.44f)
        cubicTo(size.width * 0.76f, size.height * 0.38f, size.width * 0.84f, size.height * 0.48f, size.width * 0.93f, size.height * 0.38f)
    }
    drawPath(wind, line, style = roundStroke(1.1f))
    drawPath(breeze, line.copy(alpha = 0.09f), style = roundStroke(0.9f))
}

private fun DrawScope.longReceipt(isDark: Boolean) {
    val line = Color.White.copy(alpha = if (isDark) 0.16f else 0.14f)
    val left = size.width * 0.72f
    val right = size.width * 0.93f
    val top = size.height * 0.14f
    val bottom = size.height * 0.86f
    val teeth = 6
    val tooth = (right - left) / teeth
    val paper = Path().apply {
        moveTo(left, top)
        lineTo(right, top)
        lineTo(right, bottom)
        for (i in teeth downTo 1) {
            lineTo(left + tooth * (i - 0.5f), bottom - 4f * density)
            lineTo(left + tooth * (i - 1), bottom)
        }
        close()
    }
    drawPath(paper, Color.White.copy(alpha = if (isDark) 0.07f else 0.09f))
    drawPath(paper, line, style = roundStroke(1f))
    val margin = 6f * density
    for (i in 0..5) {
        val y = top + (bottom - top) * (0.16f + i * 0.12f)
        val end = left + (right - left) * if (i % 2 == 0) 0.62f else 0.45f
        drawLine(line, Offset(left + margin, y), Offset(end, y), 1f * density, StrokeCap.Round)
        drawCircle(line, 1.2f * density, Offset(right - margin, y))
    }
}

private fun DrawScope.midnightRamen(isDark: Boolean) {
    val line = Color(0xFFFFEDD5).copy(alpha = if (isDark) 0.16f else 0.14f)
    softLight(Color(0xFFFB923C).copy(alpha = if (isDark) 0.22f else 0.16f), at(0.84f, 0.62f), size.height * 0.55f)
    val bowl = Path().apply {
        moveTo(size.width * 0.72f, size.height * 0.58f)
        lineTo(size.width * 0.94f, size.height * 0.58f)
        cubicTo(size.width * 0.93f, size.height * 0.84f, size.width * 0.73f, size.height * 0.84f, size.width * 0.72f, size.height * 0.58f)
        close()
    }
    drawPath(bowl, line, style = roundStroke(1.4f))
    drawLine(line, at(0.75f, 0.56f), at(0.96f, 0.44f), 1.2f * density, StrokeCap.Round)
    val bend = 4f * density
    for (i in 0..2) {
        val x = size.width * (0.78f + i * 0.05f)
        val steam = Path().apply {
            moveTo(x, size.height * 0.50f)
            cubicTo(x - bend, size.height * 0.40f, x + bend, size.height * 0.30f, x, size.height * 0.20f)
        }
        drawPath(steam, line, style = roundStroke(1f))
    }
    val wave = Path().apply {
        moveTo(0f, size.height * 0.92f)
        cubicTo(size.width * 0.25f, size.height * 0.86f, size.width * 0.45f, size.height * 0.98f, size.width * 0.70f, size.height * 0.92f)
    }
    drawPath(wave, line.copy(alpha = 0.08f), style = roundStroke(1f))
}

private fun DrawScope.issykKul(isDark: Boolean) {
    val peak = if (isDark) 0.16f else 0.18f
    softLight(Color(0xFFE0F2FE).copy(alpha = if (isDark) 0.20f else 0.22f), at(0.82f, 0.42f), size.height * 0.48f)
    val far = Path().apply {
        moveTo(size.width * 0.35f, size.height * 0.72f)
        lineTo(size.width * 0.55f, size.height * 0.46f)
        lineTo(size.width * 0.70f, size.height * 0.60f)
        lineTo(size.width * 0.86f, size.height * 0.36f)
        lineTo(size.width, size.height * 0.58f)
        lineTo(size.width, size.height * 0.72f)
        close()
    }
    val near = Path().apply {
        moveTo(size.width * 0.48f, size.height * 0.72f)
        lineTo(size.width * 0.66f, size.height * 0.54f)
        lineTo(size.width * 0.79f, size.height * 0.64f)
        lineTo(size.width * 0.94f, size.height * 0.48f)
        lineTo(size.width, size.height * 0.60f)
        lineTo(size.width, size.height * 0.72f)
        close()
    }
    drawPath(far, Color.White.copy(alpha = peak * 0.6f))
    drawPath(near, Color(0xFF0C4A6E).copy(alpha = 0.22f))
    val ripple = Color.White.copy(alpha = 0.16f)
    drawLine(ripple, at(0.60f, 0.79f), at(0.90f, 0.79f), 1f * density, StrokeCap.Round)
    drawLine(ripple, at(0.50f, 0.86f), at(0.82f, 0.86f), 1f * density, StrokeCap.Round)
    drawLine(ripple, at(0.66f, 0.92f), at(0.94f, 0.92f), 1f * density, StrokeCap.Round)
}

private fun DrawScope.ledgerGrid(isDark: Boolean) {
    val grid = if (isDark) Color.White.copy(alpha = 0.05f) else Color(0xFF1E293B).copy(alpha = 0.07f)
    val margin = if (isDark) Color(0xFFF87171).copy(alpha = 0.22f) else Color(0xFFDC2626).copy(alpha = 0.22f)
    val step = 14f * density
    var x = step
    while (x < size.width) {
        drawLine(grid, Offset(x, 0f), Offset(x, size.height), 1f)
        x += step
    }
    var y = step
    while (y < size.height) {
        drawLine(grid, Offset(0f, y), Offset(size.width, y), 1f)
        y += step
    }
    for (shift in listOf(0f, 3f)) {
        val line = size.width * 0.93f + shift * density
        drawLine(margin, Offset(line, 0f), Offset(line, size.height), 0.8f * density)
    }
}
