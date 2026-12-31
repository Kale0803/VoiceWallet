package com.example.voicewallet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Laptop
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.LocalLaundryService
import androidx.compose.material.icons.rounded.LocalFlorist
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import com.example.voicewallet.domain.CategoryConcepts
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.voicewallet.data.Category
import com.example.voicewallet.data.CategoryEntity
import com.example.voicewallet.data.TxType

data class CategoryStyle(val icon: ImageVector, val color: Color)

/** Иконки, доступные для категорий. Ключи хранятся в БД, менять нельзя. */
val CATEGORY_ICONS: Map<String, ImageVector> = linkedMapOf(
    "restaurant" to Icons.Rounded.Restaurant,
    "bus" to Icons.Rounded.DirectionsBus,
    "home" to Icons.Rounded.Home,
    "medical" to Icons.Rounded.MedicalServices,
    "movie" to Icons.Rounded.Movie,
    "shopping" to Icons.Rounded.ShoppingBag,
    "receipt" to Icons.Rounded.ReceiptLong,
    "school" to Icons.Rounded.School,
    "more" to Icons.Rounded.MoreHoriz,
    "payments" to Icons.Rounded.Payments,
    "gift" to Icons.Rounded.CardGiftcard,
    "laptop" to Icons.Rounded.Laptop,
    "savings" to Icons.Rounded.Savings,
    "coffee" to Icons.Rounded.LocalCafe,
    "car" to Icons.Rounded.DirectionsCar,
    "flight" to Icons.Rounded.Flight,
    "pets" to Icons.Rounded.Pets,
    "fitness" to Icons.Rounded.FitnessCenter,
    "games" to Icons.Rounded.SportsEsports,
    "kids" to Icons.Rounded.ChildCare,
    "repair" to Icons.Rounded.Build,
    "star" to Icons.Rounded.Star,
    "phone" to Icons.Rounded.PhoneAndroid,
    "scissors" to Icons.Rounded.ContentCut,
    "laundry" to Icons.Rounded.LocalLaundryService,
    "florist" to Icons.Rounded.LocalFlorist,
)

/** Палитра для выбора цвета категории (ARGB). */
val CATEGORY_COLORS: List<Long> = listOf(
    0xFFF59E0BL, 0xFF3B82F6L, 0xFF8B5CF6L, 0xFFEF4444L, 0xFFEC4899L, 0xFF14B8A6L,
    0xFF64748BL, 0xFF6366F1L, 0xFF10B981L, 0xFF06B6D4L, 0xFF84CC16L, 0xFFF97316L,
)

fun CategoryEntity.style(): CategoryStyle =
    CategoryStyle(CATEGORY_ICONS[iconKey] ?: Icons.Rounded.MoreHoriz, Color(colorArgb))

/** Название: своё, иначе локализованное для встроенной. */
@Composable
fun CategoryEntity.title(): String =
    CategoryConcepts.localizedName(id, customName, LocalConfiguration.current.locales[0].language)
        ?: Category.fromKeyOrNull(id)?.let { stringResource(it.label) } ?: id

/**
 * Все категории из БД. Операции хранят только id, поэтому [resolve] всегда возвращает
 * что-то отображаемое, даже если категория скрыта или БД ещё не прочитана.
 */
class CategoryCatalog(val all: List<CategoryEntity>) {
    private val byId = all.associateBy { it.id }

    fun resolve(id: String): CategoryEntity = byId[id] ?: fallback(id)

    /** Категории для выбора: только не скрытые, в порядке сортировки. */
    fun visible(type: TxType, alsoInclude: String? = null): List<CategoryEntity> =
        all.filter { it.type == type && (!it.isHidden || it.id == alsoInclude) }.sortedBy { it.sortOrder }

    private fun fallback(id: String): CategoryEntity {
        val builtIn = Category.fromKeyOrNull(id) ?: Category.OTHER_EXPENSE
        return CategoryEntity(
            id = id, type = builtIn.type, customName = null, iconKey = "more",
            colorArgb = 0xFF94A3B8L, isBuiltIn = true, isHidden = false, sortOrder = 0,
        )
    }
}

val LocalCategories = staticCompositionLocalOf { CategoryCatalog(emptyList()) }

/** Цветной «squircle» с иконкой категории. */
@Composable
fun CategoryIcon(category: CategoryEntity, modifier: Modifier = Modifier, size: Dp = 48.dp) {
    val style = category.style()
    Box(
        modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.32f))
            .background(style.color.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(style.icon, contentDescription = null, tint = style.color, modifier = Modifier.size(size * 0.5f))
    }
}

/** Названия активных и архивных счетов по id, для подписи «Категория · Счёт» в строках операций. */
val LocalAccountNames = staticCompositionLocalOf<Map<Long, String>> { emptyMap() }
