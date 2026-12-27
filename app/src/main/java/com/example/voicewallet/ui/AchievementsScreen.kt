package com.example.voicewallet.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.voicewallet.R
import com.example.voicewallet.domain.AchievementCatalog
import com.example.voicewallet.domain.AchievementCategory
import com.example.voicewallet.domain.AchievementProgress
import java.text.DateFormat
import java.util.Date

/** Все 24 значка по категориям. Открывается поверх настроек. */
@Composable
fun AchievementsScreen(items: List<AchievementProgress>, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    var filter by rememberSaveable { mutableIntStateOf(0) }
    // Храним id, а не объект: прогресс в открытом диалоге обновляется, и диалог переживает поворот.
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val cs = MaterialTheme.colorScheme
    val visible = items.filter { filter == 0 || it.isUnlocked == (filter == 1) }

    Surface(Modifier.fillMaxSize(), color = cs.background) {
        Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 840.dp).fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                    ScreenHeader(stringResource(R.string.ach_screen_title), modifier = Modifier.padding(start = 4.dp))
                }
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(150.dp),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item(key = "summary", span = { GridItemSpan(maxLineSpan) }) {
                        SummaryCard(items.count { it.isUnlocked }, items.size)
                    }
                    item(key = "filter", span = { GridItemSpan(maxLineSpan) }) {
                        SegmentedControl(
                            labels = listOf(
                                stringResource(R.string.ach_filter_all),
                                stringResource(R.string.ach_filter_unlocked),
                                stringResource(R.string.ach_filter_locked),
                            ),
                            selected = filter,
                            onSelect = { filter = it },
                        )
                    }
                    if (visible.isEmpty() && items.isNotEmpty()) {
                        item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                stringResource(if (filter == 1) R.string.ach_empty_unlocked else R.string.ach_empty_locked),
                                modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                                style = MaterialTheme.typography.bodyLarge,
                                color = cs.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                    AchievementCategory.entries.forEach { category ->
                        val list = visible.filter { it.def.category == category }
                        if (list.isEmpty()) return@forEach
                        item(key = category.name, span = { GridItemSpan(maxLineSpan) }) {
                            val all = items.filter { it.def.category == category }
                            SectionHeader(
                                stringResource(category.titleRes),
                                trailingText = "${all.count { it.isUnlocked }} / ${all.size}",
                            )
                        }
                        items(list, key = { it.def.id }) { AchievementCard(it, onClick = { selected = it.def.id }) }
                    }
                }
            }
        }
    }

    items.firstOrNull { it.def.id == selected }?.let { AchievementDialog(it, onDismiss = { selected = null }) }
}

@Composable
private fun SummaryCard(unlocked: Int, total: Int) {
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().appCard(CardShape).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Rounded.EmojiEvents, cs.primary)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.ach_progress_counter, unlocked, total),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(stringResource(R.string.ach_progress_subtitle), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
        }
        ProgressBar(if (total == 0) 0f else unlocked.toFloat() / total, cs.primary)
    }
}

@Composable
private fun AchievementCard(progress: AchievementProgress, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val unlocked = progress.isUnlocked
    val status = stringResource(if (unlocked) R.string.ach_status_unlocked else R.string.ach_filter_locked)
    Column(
        Modifier
            .fillMaxWidth()
            .appCard(CardShape)
            .clip(CardShape)
            .clickable(onClick = onClick)
            .semantics { stateDescription = status }
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AchievementBadge(progress.def.id, unlocked, 96.dp)
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(progress.def.id.achievementTitleRes),
            style = MaterialTheme.typography.titleSmall,
            color = if (unlocked) cs.onSurface else cs.onSurfaceVariant,
            textAlign = TextAlign.Center,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            if (unlocked) progress.unlockedAt?.let { formatUnlockDate(it) } ?: status else "${progress.shown} / ${progress.def.target}",
            style = MaterialTheme.typography.labelMedium,
            color = if (unlocked) cs.primary else cs.onSurfaceVariant,
        )
    }
}

@Composable
private fun AchievementDialog(progress: AchievementProgress, onDismiss: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        text = {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AchievementBadge(progress.def.id, progress.isUnlocked, 160.dp)
                Text(stringResource(progress.def.id.achievementTitleRes), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                Text(stringResource(progress.def.category.titleRes), style = MaterialTheme.typography.labelMedium, color = cs.primary)
                Text(
                    stringResource(progress.def.id.achievementDescRes),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = cs.onSurfaceVariant,
                )
                if (progress.isUnlocked) {
                    Text(
                        progress.unlockedAt?.let { stringResource(R.string.ach_unlocked_on, formatUnlockDate(it)) }
                            ?: stringResource(R.string.ach_status_unlocked),
                        style = MaterialTheme.typography.labelLarge,
                        color = cs.primary,
                    )
                } else {
                    ProgressBar(progress.fraction, cs.primary)
                    Text(
                        stringResource(R.string.ach_progress_value, progress.shown, progress.def.target),
                        style = MaterialTheme.typography.labelMedium,
                        color = cs.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
}

/** Закрытый значок — серый, полупрозрачный и с замком: один файл на оба состояния. */
@Composable
private fun AchievementBadge(id: String, unlocked: Boolean, size: Dp) {
    val gray = remember { ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) }
    val cs = MaterialTheme.colorScheme
    Box(Modifier.size(size), contentAlignment = Alignment.BottomEnd) {
        Image(
            painter = painterResource(id.achievementDrawableRes),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit,
            colorFilter = if (unlocked) null else gray,
            // Тёмный фон «съедает» полупрозрачное сильнее светлого.
            alpha = if (unlocked) 1f else if (appColors.isDark) 0.45f else 0.4f,
        )
        Icon(
            if (unlocked) Icons.Rounded.CheckCircle else Icons.Rounded.Lock,
            contentDescription = null,
            tint = if (unlocked) cs.primary else cs.onSurfaceVariant,
            modifier = Modifier.size(size * 0.26f).background(cs.surfaceContainerHighest, CircleShape).padding(if (unlocked) 0.dp else 4.dp),
        )
    }
}

@Composable
private fun formatUnlockDate(millis: Long): String =
    DateFormat.getDateInstance(DateFormat.MEDIUM, LocalConfiguration.current.locales[0]).format(Date(millis))

@get:StringRes
private val AchievementCategory.titleRes: Int
    get() = when (this) {
        AchievementCategory.HABIT -> R.string.ach_cat_habit
        AchievementCategory.OPERATIONS -> R.string.ach_cat_operations
        AchievementCategory.BUDGET_GOALS -> R.string.ach_cat_budget_goals
        AchievementCategory.VOICE_AUTO -> R.string.ach_cat_voice_auto
        AchievementCategory.SECURITY -> R.string.ach_cat_security
        AchievementCategory.AI_SECRETS -> R.string.ach_cat_ai_secrets
    }

private class AchievementArt(@DrawableRes val image: Int, @StringRes val title: Int, @StringRes val desc: Int)

/** Значок и тексты каждого достижения; полноту проверяет тест. */
private val ART: Map<String, AchievementArt> = with(AchievementCatalog) {
    mapOf(
        STREAK_7 to AchievementArt(R.drawable.ach_streak_7, R.string.ach_streak_7_title, R.string.ach_streak_7_desc),
        STREAK_30 to AchievementArt(R.drawable.ach_streak_30, R.string.ach_streak_30_title, R.string.ach_streak_30_desc),
        YEAR_TRACKING to AchievementArt(R.drawable.ach_year_tracking, R.string.ach_year_tracking_title, R.string.ach_year_tracking_desc),
        WEEKLY_REVIEW_4 to AchievementArt(R.drawable.ach_weekly_review_4, R.string.ach_weekly_review_4_title, R.string.ach_weekly_review_4_desc),
        FIRST_TX to AchievementArt(R.drawable.ach_first_tx, R.string.ach_first_tx_title, R.string.ach_first_tx_desc),
        TX_100 to AchievementArt(R.drawable.ach_tx_100, R.string.ach_tx_100_title, R.string.ach_tx_100_desc),
        TX_500 to AchievementArt(R.drawable.ach_tx_500, R.string.ach_tx_500_title, R.string.ach_tx_500_desc),
        TX_1000 to AchievementArt(R.drawable.ach_tx_1000, R.string.ach_tx_1000_title, R.string.ach_tx_1000_desc),
        FIRST_RECONCILE to AchievementArt(R.drawable.ach_first_reconcile, R.string.ach_first_reconcile_title, R.string.ach_first_reconcile_desc),
        GOAL_1 to AchievementArt(R.drawable.ach_goal_1, R.string.ach_goal_1_title, R.string.ach_goal_1_desc),
        GOAL_3 to AchievementArt(R.drawable.ach_goal_3, R.string.ach_goal_3_title, R.string.ach_goal_3_desc),
        BUDGET_1 to AchievementArt(R.drawable.ach_budget_1, R.string.ach_budget_1_title, R.string.ach_budget_1_desc),
        BUDGET_3 to AchievementArt(R.drawable.ach_budget_3, R.string.ach_budget_3_title, R.string.ach_budget_3_desc),
        CUSHION_3 to AchievementArt(R.drawable.ach_cushion_3, R.string.ach_cushion_3_title, R.string.ach_cushion_3_desc),
        MINDFUL_7 to AchievementArt(R.drawable.ach_mindful_7, R.string.ach_mindful_7_title, R.string.ach_mindful_7_desc),
        RECURRING_1 to AchievementArt(R.drawable.ach_recurring_1, R.string.ach_recurring_1_title, R.string.ach_recurring_1_desc),
        RECURRING_5 to AchievementArt(R.drawable.ach_recurring_5, R.string.ach_recurring_5_title, R.string.ach_recurring_5_desc),
        VOICE_10 to AchievementArt(R.drawable.ach_voice_10, R.string.ach_voice_10_title, R.string.ach_voice_10_desc),
        VOICE_50 to AchievementArt(R.drawable.ach_voice_50, R.string.ach_voice_50_title, R.string.ach_voice_50_desc),
        CSV_EXPORT to AchievementArt(R.drawable.ach_csv_import, R.string.ach_csv_import_title, R.string.ach_csv_import_desc),
        BACKUP_1 to AchievementArt(R.drawable.ach_backup_1, R.string.ach_backup_1_title, R.string.ach_backup_1_desc),
        SECURITY_ON to AchievementArt(R.drawable.ach_security_on, R.string.ach_security_on_title, R.string.ach_security_on_desc),
        AI_ANALYST_5 to AchievementArt(R.drawable.ach_ai_analyst_5, R.string.ach_ai_analyst_5_title, R.string.ach_ai_analyst_5_desc),
        SECRET_ROOM to AchievementArt(R.drawable.ach_secret_room, R.string.ach_secret_room_title, R.string.ach_secret_room_desc),
    )
}

@get:DrawableRes
val String.achievementDrawableRes: Int get() = ART.getValue(this).image

@get:StringRes
val String.achievementTitleRes: Int get() = ART.getValue(this).title

@get:StringRes
val String.achievementDescRes: Int get() = ART.getValue(this).desc
