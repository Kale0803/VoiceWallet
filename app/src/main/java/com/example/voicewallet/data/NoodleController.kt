package com.example.voicewallet.data

import android.content.SharedPreferences
import com.example.voicewallet.domain.NoodleReaction
import com.example.voicewallet.domain.NoodleRules
import com.example.voicewallet.domain.NoodleTrigger
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Решает, когда показать реакцию Noodle. Только читает операции и цели: на деньги и базу не влияет.
 * Частота: каждая разовая реакция один раз; голосовая не чаще раза в день и не раньше часа после любой другой.
 */
class NoodleController(
    private val prefs: SharedPreferences,
    private val clock: () -> Long = System::currentTimeMillis,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) {
    private val _enabled = MutableStateFlow(prefs.getBoolean(KEY_ENABLED, true))
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private val _animations = MutableStateFlow(prefs.getBoolean(KEY_ANIMATIONS, true))
    val animations: StateFlow<Boolean> = _animations.asStateFlow()

    private val _current = MutableStateFlow<NoodleTrigger?>(null)
    val current: StateFlow<NoodleTrigger?> = _current.asStateFlow()

    fun setEnabled(value: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, value).apply()
        _enabled.value = value
        if (!value) _current.value = null
    }

    fun setAnimations(value: Boolean) {
        prefs.edit().putBoolean(KEY_ANIMATIONS, value).apply()
        _animations.value = value
    }

    fun dismiss() {
        _current.value = null
    }

    fun offer(trigger: NoodleTrigger) {
        val now = clock()
        val today = Instant.ofEpochMilli(now).atZone(zone()).toLocalDate().toString()
        val voice = trigger.reaction == NoodleReaction.VOICE
        if (voice) {
            if (prefs.getString(KEY_VOICE_DAY, null) == today) return
            if (now - prefs.getLong(KEY_SHOWN_AT, 0L) in 0 until VOICE_PAUSE_MILLIS) return
        } else {
            if (trigger.key in seen()) return
            // Отмечаем даже при выключенном Noodle: после включения старые поводы не всплывут.
            markSeen(listOf(trigger.key))
        }
        if (!_enabled.value) return
        val showing = _current.value
        if (showing != null && showing.reaction.priority >= trigger.reaction.priority) return
        _current.value = trigger
        prefs.edit().putLong(KEY_SHOWN_AT, now).apply()
        if (voice) prefs.edit().putString(KEY_VOICE_DAY, today).apply()
    }

    /** Следит за операциями и целями, пока не отменят. */
    suspend fun watch(transactions: Flow<List<TransactionEntity>>, goals: Flow<List<GoalProgress>>): Unit = coroutineScope {
        launch {
            var ids: Set<Long>? = null
            transactions.collect { list ->
                if (ids == null) markSeen(NoodleRules.alreadyPassed(list.size))
                NoodleRules.fromTransactions(ids, list).forEach(::offer)
                ids = list.mapTo(HashSet()) { it.id }
            }
        }
        launch {
            var reached: Map<Long, Boolean>? = null
            goals.collect { list ->
                NoodleRules.fromGoals(reached, list).forEach(::offer)
                reached = NoodleRules.reached(list)
            }
        }
    }

    fun checkBudgets(budgets: List<BudgetEntity>, txs: List<TransactionEntity>) {
        val today: LocalDate = Instant.ofEpochMilli(clock()).atZone(zone()).toLocalDate()
        NoodleRules.budgetKept(budgets, txs, today, zone())?.let(::offer)
    }

    private fun seen(): Set<String> = prefs.getStringSet(KEY_SEEN, emptySet()).orEmpty()

    private fun markSeen(keys: List<String>) {
        if (keys.isNotEmpty()) prefs.edit().putStringSet(KEY_SEEN, seen() + keys).apply()
    }

    private companion object {
        const val VOICE_PAUSE_MILLIS = 60 * 60 * 1000L
        const val KEY_ENABLED = "enabled"
        const val KEY_ANIMATIONS = "animations"
        const val KEY_SEEN = "seen"
        const val KEY_SHOWN_AT = "shown_at"
        const val KEY_VOICE_DAY = "voice_day"
    }
}
