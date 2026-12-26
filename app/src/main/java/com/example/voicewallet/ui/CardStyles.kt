package com.example.voicewallet.ui

import androidx.annotation.StringRes
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.example.voicewallet.R

enum class CardGroup(@StringRes val title: Int) {
    CLASSIC(R.string.card_group_classic),
    MINIMAL(R.string.card_group_minimal),
    ABSTRACT(R.string.card_group_abstract),
    MEMES(R.string.card_group_memes),
    NATURE(R.string.card_group_nature),
}

/** Подписи мемных карточек зависят от того, как идут дела в этом месяце. */
private class Mood(@StringRes val good: Int, @StringRes val bad: Int, @StringRes val empty: Int)

private val white = Color.White
private val darkInk = Color(0xFF16161D)

/**
 * Стили карточки баланса. Все рисунки свои, кодом: без картинок в APK и без чужих изображений.
 * Имя элемента хранится в настройках, поэтому переименовывать их нельзя.
 */
enum class CardStyle(
    val group: CardGroup,
    @StringRes val title: Int,
    val colors: List<Color>,
    val ink: Color = white,
    val outlined: Boolean = false,
    val sticker: String? = null,
    private val mood: Mood? = null,
    private val art: DrawScope.() -> Unit = {},
) {
    VIOLET(CardGroup.CLASSIC, R.string.card_violet, listOf(Color(0xFF1F1B4D), Color(0xFF352A8F), Color(0xFF5B3DB8))),
    OCEAN(CardGroup.CLASSIC, R.string.card_ocean, listOf(Color(0xFF06283D), Color(0xFF0B5A7A), Color(0xFF1189A8))),
    EMERALD(CardGroup.CLASSIC, R.string.card_emerald, listOf(Color(0xFF052E24), Color(0xFF0B5D45), Color(0xFF12825E))),
    SIGNATURE(CardGroup.CLASSIC, R.string.card_signature, listOf(Color(0xFF161513), Color(0xFF2A2724)), ink = Color(0xFFF6F2E9), art = {
        drawCircle(Color(0xFFFF8A3D), radius = 7f * density, center = Offset(size.width - 34f * density, size.height * 0.42f))
    }),

    GRAPHITE(CardGroup.MINIMAL, R.string.card_graphite, listOf(Color(0xFF26272E), Color(0xFF26272E)), outlined = true),
    PAPER(CardGroup.MINIMAL, R.string.card_paper, listOf(Color(0xFFF7F4EC), Color(0xFFF7F4EC)), ink = darkInk, outlined = true),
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

    CAT(
        CardGroup.MEMES, R.string.card_cat, listOf(Color(0xFF6D3B9E), Color(0xFFD9578A)), sticker = "😼",
        mood = Mood(R.string.mood_cat_good, R.string.mood_cat_bad, R.string.mood_cat_empty),
    ),
    ROCKET(
        CardGroup.MEMES, R.string.card_rocket, listOf(Color(0xFF090C2B), Color(0xFF2B2E83)), sticker = "🚀",
        mood = Mood(R.string.mood_rocket_good, R.string.mood_rocket_bad, R.string.mood_rocket_empty),
        art = { stars() },
    ),
    ZEN(
        CardGroup.MEMES, R.string.card_zen, listOf(Color(0xFF3F4A4F), Color(0xFF6B7A72)), sticker = "🗿",
        mood = Mood(R.string.mood_zen_good, R.string.mood_zen_bad, R.string.mood_zen_empty),
    ),
    NOODLES(
        CardGroup.MEMES, R.string.card_noodles, listOf(Color(0xFF8F2D14), Color(0xFFC96A12)), sticker = "🍜",
        mood = Mood(R.string.mood_noodles_good, R.string.mood_noodles_bad, R.string.mood_noodles_empty),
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
    });

    /** Цвета стрелок подобраны под светлый или тёмный фон. */
    val incomeTint: Color get() = if (ink == darkInk) Color(0xFF0B7A53) else Color(0xFF86F0C8)
    val expenseTint: Color get() = if (ink == darkInk) Color(0xFFC0303D) else Color(0xFFFFB4BA)

    fun background(scope: DrawScope) = with(scope) {
        drawRect(Brush.linearGradient(colors))
        art()
    }

    @StringRes
    fun caption(data: BalanceData): Int? {
        val m = mood ?: return null
        return when {
            data.total < 0 || data.expense > data.income && data.expense > 0 -> m.bad
            data.total == 0L -> m.empty
            else -> m.good
        }
    }

    companion object {
        fun byName(name: String?): CardStyle = entries.firstOrNull { it.name == name } ?: VIOLET
    }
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
