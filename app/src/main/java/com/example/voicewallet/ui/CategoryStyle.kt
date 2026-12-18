package com.example.voicewallet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Laptop
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.voicewallet.data.Category

data class CategoryStyle(val icon: ImageVector, val color: Color)

fun Category.style(): CategoryStyle = when (this) {
    Category.FOOD -> CategoryStyle(Icons.Rounded.Restaurant, Color(0xFFF59E0B))
    Category.TRANSPORT -> CategoryStyle(Icons.Rounded.DirectionsBus, Color(0xFF3B82F6))
    Category.HOME -> CategoryStyle(Icons.Rounded.Home, Color(0xFF8B5CF6))
    Category.HEALTH -> CategoryStyle(Icons.Rounded.MedicalServices, Color(0xFFEF4444))
    Category.FUN -> CategoryStyle(Icons.Rounded.Movie, Color(0xFFEC4899))
    Category.SHOPPING -> CategoryStyle(Icons.Rounded.ShoppingBag, Color(0xFF14B8A6))
    Category.BILLS -> CategoryStyle(Icons.Rounded.ReceiptLong, Color(0xFF64748B))
    Category.EDUCATION -> CategoryStyle(Icons.Rounded.School, Color(0xFF6366F1))
    Category.OTHER_EXPENSE -> CategoryStyle(Icons.Rounded.MoreHoriz, Color(0xFF94A3B8))
    Category.SALARY -> CategoryStyle(Icons.Rounded.Payments, Color(0xFF10B981))
    Category.GIFT -> CategoryStyle(Icons.Rounded.CardGiftcard, Color(0xFFF472B6))
    Category.FREELANCE -> CategoryStyle(Icons.Rounded.Laptop, Color(0xFF06B6D4))
    Category.OTHER_INCOME -> CategoryStyle(Icons.Rounded.Savings, Color(0xFF84CC16))
}

/** Цветной «squircle» с иконкой категории. */
@Composable
fun CategoryIcon(category: Category, modifier: Modifier = Modifier, size: Dp = 48.dp) {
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
