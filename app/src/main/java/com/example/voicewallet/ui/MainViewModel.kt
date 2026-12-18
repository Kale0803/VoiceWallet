package com.example.voicewallet.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.voicewallet.VoiceWalletApp
import com.example.voicewallet.data.Category
import com.example.voicewallet.data.TransactionEntity
import com.example.voicewallet.data.TxType
import com.example.voicewallet.domain.CategoryGuess
import com.example.voicewallet.domain.Money
import com.example.voicewallet.domain.PhraseParser
import com.example.voicewallet.voice.VoiceLang
import com.example.voicewallet.voice.VoiceRecognizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

/** Черновик операции в диалоге подтверждения (новая или редактируемая). */
data class Draft(
    val id: Long = 0,
    val type: TxType = TxType.EXPENSE,
    val amount: String = "",
    val note: String = "",
    val category: Category = Category.OTHER_EXPENSE,
    val timestamp: Long = System.currentTimeMillis(),
    /** Кто выбрал категорию; null — пользователь вручную / редактирование. */
    val autoSource: CategoryGuess.Source? = null,
)

data class Summary(val income: Long = 0, val expense: Long = 0) {
    val balance: Long get() = income - expense
}

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val container = (app as VoiceWalletApp).container
    private val repo = container.repository

    val voice = VoiceRecognizer(app)

    val transactions: StateFlow<List<TransactionEntity>> = repo.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val summary: StateFlow<Summary> = transactions
        .map { list ->
            val start = startOfMonth()
            val month = list.filter { it.timestamp >= start }
            Summary(
                income = month.filter { it.type == TxType.INCOME }.sumOf { it.amountMinor },
                expense = month.filter { it.type == TxType.EXPENSE }.sumOf { it.amountMinor },
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Summary())

    private val _draft = MutableStateFlow<Draft?>(null)
    val draft: StateFlow<Draft?> = _draft.asStateFlow()

    private val _processing = MutableStateFlow(false)
    val processing: StateFlow<Boolean> = _processing.asStateFlow()

    private val _lang = MutableStateFlow(
        if (Locale.getDefault().language == "ru") VoiceLang.RU else VoiceLang.EN
    )
    val lang: StateFlow<VoiceLang> = _lang.asStateFlow()

    init {
        viewModelScope.launch {
            voice.finalResults.collect { onPhrase(it) }
        }
    }

    // ---- голос ----

    fun setLang(value: VoiceLang) {
        _lang.value = value
    }

    fun startListening() = voice.start(_lang.value)

    fun stopListening() = voice.stopListening()

    private fun onPhrase(text: String) {
        viewModelScope.launch {
            _processing.value = true
            val parsed = PhraseParser.parse(text)
            val note = parsed.note.ifBlank { text }
            val guess = container.categorizer.categorize(note, parsed.type)
            _draft.value = Draft(
                type = parsed.type,
                amount = parsed.amountMinor?.let { Money.plain(it) }.orEmpty(),
                note = note,
                category = guess.category,
                timestamp = System.currentTimeMillis() - parsed.daysAgo * DAY_MS,
                autoSource = guess.source,
            )
            _processing.value = false
        }
    }

    // ---- диалог ----

    fun newManualDraft() {
        _draft.value = Draft()
    }

    fun edit(tx: TransactionEntity) {
        _draft.value = Draft(
            id = tx.id,
            type = tx.type,
            amount = Money.plain(tx.amountMinor),
            note = tx.note,
            category = tx.category,
            timestamp = tx.timestamp,
        )
    }

    fun updateDraft(transform: (Draft) -> Draft) {
        _draft.value = _draft.value?.let(transform)
    }

    fun setDraftType(type: TxType) = updateDraft {
        it.copy(
            type = type,
            category = if (it.category.type == type) it.category else Category.defaultFor(type),
        )
    }

    fun dismissDraft() {
        _draft.value = null
    }

    fun confirmDraft() {
        val d = _draft.value ?: return
        val minor = Money.toMinor(d.amount)?.takeIf { it > 0 } ?: return
        viewModelScope.launch {
            repo.save(
                TransactionEntity(
                    id = d.id,
                    type = d.type,
                    amountMinor = minor,
                    categoryKey = d.category.key,
                    note = d.note.trim(),
                    timestamp = d.timestamp,
                )
            )
            _draft.value = null
        }
    }

    fun deleteDraft() {
        val d = _draft.value ?: return
        val tx = transactions.value.firstOrNull { it.id == d.id } ?: return
        viewModelScope.launch {
            repo.delete(tx)
            _draft.value = null
        }
    }

    override fun onCleared() {
        voice.destroy()
    }

    private fun startOfMonth(): Long = Calendar.getInstance().apply {
        set(Calendar.DAY_OF_MONTH, 1)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private companion object {
        const val DAY_MS = 24L * 60 * 60 * 1000
    }
}
