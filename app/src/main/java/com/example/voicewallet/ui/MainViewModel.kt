package com.example.voicewallet.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.voicewallet.VoiceWalletApp
import com.example.voicewallet.data.AccountBalance
import com.example.voicewallet.data.AccountType
import com.example.voicewallet.data.Category
import com.example.voicewallet.data.CategoryEntity
import com.example.voicewallet.data.TransactionEntity
import com.example.voicewallet.data.TxSource
import com.example.voicewallet.data.TxType
import com.example.voicewallet.domain.BalanceCalculator
import com.example.voicewallet.domain.CategoryGuess
import com.example.voicewallet.domain.DatePreset
import com.example.voicewallet.domain.TxFilter
import com.example.voicewallet.domain.TxSort
import com.example.voicewallet.domain.OpResult
import com.example.voicewallet.domain.MonthStats
import com.example.voicewallet.domain.Money
import com.example.voicewallet.domain.PhraseParser
import com.example.voicewallet.domain.StatsCalculator
import com.example.voicewallet.voice.VoiceLang
import com.example.voicewallet.voice.VoiceRecognizer
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.Calendar
import java.util.Locale

const val DAY_MS = 24L * 60 * 60 * 1000

/** Черновик операции в форме подтверждения (новая или редактируемая). */
data class Draft(
    val id: Long = 0,
    val type: TxType = TxType.EXPENSE,
    val amount: String = "",
    val note: String = "",
    val categoryKey: String = Category.OTHER_EXPENSE.key,
    /** 0 — счёт не выбран; при сохранении подставится первый активный счёт. */
    val accountId: Long = 0,
    val source: TxSource = TxSource.MANUAL,
    val timestamp: Long = System.currentTimeMillis(),
    /** Кто выбрал категорию; null — пользователь вручную / редактирование. */
    val autoSource: CategoryGuess.Source? = null,
)

data class Summary(val income: Long = 0, val expense: Long = 0) {
    val balance: Long get() = income - expense
}

sealed interface UiEvent {
    data class Deleted(val tx: TransactionEntity) : UiEvent
}

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val container = (app as VoiceWalletApp).container
    private val repo = container.repository
    private val accountRepo = container.accountRepository
    private val categoryRepo = container.categoryRepository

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

    // ---- категории ----

    val categories: StateFlow<List<CategoryEntity>> = categoryRepo.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Имя категории без Compose — для поиска. */
    private fun categoryName(id: String): String {
        val cat = categories.value.firstOrNull { it.id == id }
        return cat?.customName
            ?: Category.fromKeyOrNull(id)?.let { getApplication<Application>().getString(it.label) }
            ?: ""
    }

    private fun categoryType(id: String): TxType? =
        categories.value.firstOrNull { it.id == id }?.type ?: Category.fromKeyOrNull(id)?.type

    private fun namesOfType(type: TxType, exceptId: String? = null): List<String> =
        categories.value.filter { it.type == type && it.id != exceptId }.map { categoryName(it.id) }

    fun createCategory(name: String, type: TxType, iconKey: String, colorArgb: Long, onResult: (OpResult<String>) -> Unit = {}) {
        viewModelScope.launch { onResult(categoryRepo.create(name, type, iconKey, colorArgb, namesOfType(type))) }
    }

    fun editCategory(cat: CategoryEntity, name: String?, iconKey: String, colorArgb: Long, onResult: (OpResult<Unit>) -> Unit = {}) {
        viewModelScope.launch {
            onResult(categoryRepo.edit(cat.id, name, iconKey, colorArgb, namesOfType(cat.type, exceptId = cat.id)))
        }
    }

    fun setCategoryHidden(id: String, hidden: Boolean, onResult: (OpResult<Unit>) -> Unit = {}) {
        viewModelScope.launch { onResult(categoryRepo.setHidden(id, hidden)) }
    }

    // ---- поиск и фильтры истории ----

    private val _filter = MutableStateFlow(TxFilter())
    val filter: StateFlow<TxFilter> = _filter.asStateFlow()

    private val _datePreset = MutableStateFlow(DatePreset.ALL)
    val datePreset: StateFlow<DatePreset> = _datePreset.asStateFlow()

    val filteredTransactions: StateFlow<List<TransactionEntity>> =
        combine(transactions, _filter, categories) { list, f, _ -> f.apply(list, ::categoryName) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun updateFilter(transform: (TxFilter) -> TxFilter) {
        _filter.value = transform(_filter.value)
    }

    fun setDatePreset(preset: DatePreset) {
        _datePreset.value = preset
        val (from, to) = preset.range(LocalDate.now(), ZoneId.systemDefault())
        updateFilter { it.copy(fromMillis = from, toMillis = to) }
    }

    fun clearFilter() {
        _datePreset.value = DatePreset.ALL
        _filter.value = TxFilter(sort = _filter.value.sort)
    }

    // ---- счета ----

    val accounts: StateFlow<List<AccountBalance>> = accountRepo.observeBalances()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Общий баланс = сумма балансов всех активных счетов. */
    val totalBalance: StateFlow<Long> = accounts
        .map { list ->
            val active = list.filter { !it.account.isArchived }
            BalanceCalculator.total(
                active.associate { it.account.id to it.balanceMinor },
                active.map { it.account.id }.toSet(),
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    fun createAccount(name: String, type: AccountType, initialBalanceMinor: Long, onResult: (OpResult<Long>) -> Unit = {}) {
        viewModelScope.launch { onResult(accountRepo.createAccount(name, type, initialBalanceMinor)) }
    }

    fun renameAccount(id: Long, name: String, onResult: (OpResult<Unit>) -> Unit = {}) {
        viewModelScope.launch { onResult(accountRepo.renameAccount(id, name)) }
    }

    fun archiveAccount(id: Long, archived: Boolean = true) {
        viewModelScope.launch { accountRepo.setArchived(id, archived) }
    }

    fun adjustBalance(accountId: Long, newBalanceMinor: Long, reason: String?) {
        viewModelScope.launch { accountRepo.adjustBalance(accountId, newBalanceMinor, reason) }
    }

    fun transfer(fromId: Long, toId: Long, amountMinor: Long, note: String = "", onResult: (OpResult<Long>) -> Unit = {}) {
        viewModelScope.launch { onResult(accountRepo.transfer(fromId, toId, amountMinor, note)) }
    }

    /** Журнал изменения баланса счёта (покупки, доходы, переводы, корректировки). */
    fun history(accountId: Long) = accountRepo.observeHistory(accountId)

    fun setDraftAccount(accountId: Long) = updateDraft { it.copy(accountId = accountId) }

    // ---- статистика ----

    private val _statsMonth = MutableStateFlow(YearMonth.now())
    val statsMonth: StateFlow<YearMonth> = _statsMonth.asStateFlow()

    private val _statsType = MutableStateFlow(TxType.EXPENSE)
    val statsType: StateFlow<TxType> = _statsType.asStateFlow()

    val stats: StateFlow<MonthStats> =
        combine(transactions, _statsMonth, _statsType) { txs, month, type ->
            StatsCalculator.forMonth(txs, type, month)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MonthStats())

    fun shiftStatsMonth(delta: Int) {
        val next = _statsMonth.value.plusMonths(delta.toLong())
        if (!next.isAfter(YearMonth.now())) _statsMonth.value = next
    }

    fun setStatsType(type: TxType) {
        _statsType.value = type
    }

    // ---- форма и голос ----

    private val _draft = MutableStateFlow<Draft?>(null)
    val draft: StateFlow<Draft?> = _draft.asStateFlow()

    private val _processing = MutableStateFlow(false)
    val processing: StateFlow<Boolean> = _processing.asStateFlow()

    private val _lang = MutableStateFlow(
        if (Locale.getDefault().language == "ru") VoiceLang.RU else VoiceLang.EN
    )
    val lang: StateFlow<VoiceLang> = _lang.asStateFlow()

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            voice.finalResults.collect { submitPhrase(it, TxSource.VOICE) }
        }
    }

    fun setLang(value: VoiceLang) {
        _lang.value = value
    }

    fun startListening() = voice.start(_lang.value)

    fun stopListening() = voice.stopListening()

    /** Разбирает фразу (голосовую или из примера) и открывает форму подтверждения. */
    fun submitPhrase(text: String, source: TxSource = TxSource.MANUAL) {
        viewModelScope.launch {
            _processing.value = true
            val parsed = PhraseParser.parse(text)
            val note = parsed.note.ifBlank { text }
            val guess = container.categorizer.categorize(note, parsed.type)
            _draft.value = Draft(
                type = parsed.type,
                amount = parsed.amountMinor?.let { Money.plain(it) }.orEmpty(),
                note = note,
                categoryKey = guess.category.key,
                accountId = accountRepo.defaultAccountId() ?: 0,
                source = source,
                timestamp = System.currentTimeMillis() - parsed.daysAgo * DAY_MS,
                autoSource = guess.source,
            )
            _processing.value = false
        }
    }

    fun newManualDraft(type: TxType = TxType.EXPENSE) {
        viewModelScope.launch {
            _draft.value = Draft(
                type = type,
                categoryKey = Category.defaultFor(type).key,
                accountId = accountRepo.defaultAccountId() ?: 0,
            )
        }
    }

    fun edit(tx: TransactionEntity) {
        _draft.value = Draft(
            id = tx.id,
            type = tx.type,
            amount = Money.plain(tx.amountMinor),
            note = tx.note,
            categoryKey = tx.categoryKey,
            accountId = tx.accountId,
            source = tx.source,
            timestamp = tx.timestamp,
        )
    }

    fun updateDraft(transform: (Draft) -> Draft) {
        _draft.value = _draft.value?.let(transform)
    }

    fun setDraftType(type: TxType) = updateDraft {
        it.copy(
            type = type,
            categoryKey = if (categoryType(it.categoryKey) == type) it.categoryKey else Category.defaultFor(type).key,
        )
    }

    fun dismissDraft() {
        _draft.value = null
    }

    fun confirmDraft() {
        val d = _draft.value ?: return
        val minor = Money.toMinor(d.amount)?.takeIf { it > 0 } ?: return
        viewModelScope.launch {
            val accountId = d.accountId.takeIf { it != 0L } ?: accountRepo.defaultAccountId() ?: return@launch
            repo.save(
                TransactionEntity(
                    id = d.id,
                    type = d.type,
                    amountMinor = minor,
                    categoryKey = d.categoryKey,
                    note = d.note.trim(),
                    timestamp = d.timestamp,
                    accountId = accountId,
                    source = d.source,
                )
            )
            _draft.value = null
        }
    }

    fun deleteDraft() {
        val d = _draft.value ?: return
        val tx = transactions.value.firstOrNull { it.id == d.id } ?: return
        _draft.value = null
        delete(tx)
    }

    // ---- удаление и отмена ----

    fun delete(tx: TransactionEntity) {
        viewModelScope.launch {
            repo.delete(tx)
            _events.emit(UiEvent.Deleted(tx))
        }
    }

    fun restore(tx: TransactionEntity) {
        viewModelScope.launch { repo.restore(tx) }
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
}
