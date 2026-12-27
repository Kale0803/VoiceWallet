package com.example.voicewallet.data

import android.content.SharedPreferences
import com.example.voicewallet.domain.AchievementRules
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AchievementState(
    val unlocked: Map<String, Long> = emptyMap(),
    val backupCreated: Boolean = false,
    val csvExported: Boolean = false,
    val reportDays: Int = 0,
    val weeklyStreak: Int = 0,
    val lastReviewWeek: LocalDate? = null,
)

/** Даты получения достижений и события, которых нет в базе. База и резервная копия не меняются. */
class AchievementStore(private val prefs: SharedPreferences) {
    private val _state = MutableStateFlow(read())
    val state: StateFlow<AchievementState> = _state.asStateFlow()

    fun recordBackupCreated() = edit { putBoolean(KEY_BACKUP, true) }

    fun recordCsvExported() = edit { putBoolean(KEY_CSV, true) }

    fun recordReportViewed(today: LocalDate) {
        val s = _state.value
        val days = prefs.getStringSet(KEY_REPORT_DAYS, emptySet()).orEmpty()
        val week = AchievementRules.weekStart(today)
        edit {
            if (days.size < MAX_REPORT_DAYS) putStringSet(KEY_REPORT_DAYS, days + today.toString())
            // Часы, переведённые назад, серию не сбрасывают.
            if (s.lastReviewWeek == null || week > s.lastReviewWeek) {
                putInt(KEY_WEEKS, AchievementRules.nextWeeklyStreak(s.weeklyStreak, s.lastReviewWeek, today))
                putLong(KEY_WEEK, week.toEpochDay())
            }
        }
    }

    /**
     * Запоминает даты новых достижений и возвращает те, о которых стоит сообщить.
     * Самый первый вызов молчит: заслуженное до появления достижений задним числом не празднуем.
     */
    fun unlock(ids: List<String>, now: Long = System.currentTimeMillis()): List<String> {
        val silent = !prefs.getBoolean(KEY_STARTED, false)
        val fresh = ids.filter { it !in _state.value.unlocked }
        if (!silent && fresh.isEmpty()) return emptyList()
        edit {
            putBoolean(KEY_STARTED, true)
            fresh.forEach { putLong(PREFIX + it, now) }
        }
        return if (silent) emptyList() else fresh
    }

    private fun edit(block: SharedPreferences.Editor.() -> Unit) {
        prefs.edit().apply(block).apply()
        _state.value = read()
    }

    private fun read() = AchievementState(
        unlocked = prefs.all.entries.mapNotNull { (key, value) ->
            if (key.startsWith(PREFIX) && value is Long) key.removePrefix(PREFIX) to value else null
        }.toMap(),
        backupCreated = prefs.getBoolean(KEY_BACKUP, false),
        csvExported = prefs.getBoolean(KEY_CSV, false),
        reportDays = prefs.getStringSet(KEY_REPORT_DAYS, emptySet()).orEmpty().size,
        weeklyStreak = prefs.getInt(KEY_WEEKS, 0),
        lastReviewWeek = if (prefs.contains(KEY_WEEK)) LocalDate.ofEpochDay(prefs.getLong(KEY_WEEK, 0L)) else null,
    )

    private companion object {
        const val PREFIX = "unlocked_"
        const val KEY_STARTED = "started"
        const val KEY_BACKUP = "backup_created"
        const val KEY_CSV = "csv_exported"
        const val KEY_REPORT_DAYS = "report_days"
        const val KEY_WEEKS = "weekly_review_streak"
        const val KEY_WEEK = "weekly_review_last_week"
        const val MAX_REPORT_DAYS = 5
    }
}
