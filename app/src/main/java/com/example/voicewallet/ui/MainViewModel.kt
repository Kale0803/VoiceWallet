package com.example.voicewallet.ui

import com.example.voicewallet.domain.ActionPlanner
import com.example.voicewallet.domain.ActionProposal
import com.example.voicewallet.domain.Answer
import com.example.voicewallet.domain.AnswerRow
import com.example.voicewallet.domain.CategoryFinder
import com.example.voicewallet.domain.DialogContext
import com.example.voicewallet.domain.FinanceParser
import com.example.voicewallet.domain.FinanceReports
import com.example.voicewallet.domain.FinanceRequest
import com.example.voicewallet.domain.FinanceSnapshot
import com.example.voicewallet.domain.Plan
import com.example.voicewallet.domain.ReportSection
import com.example.voicewallet.domain.Texts
import com.example.voicewallet.domain.Topic
import com.example.voicewallet.data.OccurrenceStatus
import com.example.voicewallet.data.RepeatPeriod
import com.example.voicewallet.domain.Forecasting
import com.example.voicewallet.domain.ForecastHorizon
import com.example.voicewallet.domain.Forecast
import com.example.voicewallet.data.RecurringInput
import com.example.voicewallet.data.OccurrenceEntity
import com.example.voicewallet.data.RecurringEntity
import kotlinx.coroutines.withTimeoutOrNull
import com.example.voicewallet.domain.FxQuote
import com.example.voicewallet.domain.Fx
import com.example.voicewallet.domain.ForeignCurrency
import com.example.voicewallet.domain.ForeignAmount
import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.voicewallet.VoiceWalletApp
import com.example.voicewallet.data.AccountBalance
import com.example.voicewallet.data.AccountEntity
import com.example.voicewallet.data.AccountUsage
import com.example.voicewallet.data.AccountType
import com.example.voicewallet.data.BackupCodec
import com.example.voicewallet.data.BackupData
import com.example.voicewallet.data.BackupDecode
import com.example.voicewallet.data.BackupError
import com.example.voicewallet.data.BackupSummary
import com.example.voicewallet.data.BudgetEntity
import com.example.voicewallet.data.CsvExport
import com.example.voicewallet.data.GoalProgress
import com.example.voicewallet.data.Category
import com.example.voicewallet.data.CategoryEntity
import com.example.voicewallet.data.TransactionEntity
import com.example.voicewallet.data.TxSource
import com.example.voicewallet.data.TxType
import com.example.voicewallet.R
import com.example.voicewallet.domain.AccountAliases
import com.example.voicewallet.domain.AchievementCatalog
import com.example.voicewallet.domain.AchievementInput
import com.example.voicewallet.domain.AchievementProgress
import com.example.voicewallet.domain.AchievementRules
import com.example.voicewallet.domain.NoodleReaction
import com.example.voicewallet.domain.NoodleTrigger
import com.example.voicewallet.domain.AiAccount
import com.example.voicewallet.domain.AmountIssue
import com.example.voicewallet.domain.DateIssue
import com.example.voicewallet.domain.PhraseGuard
import com.example.voicewallet.domain.SpokenDate
import com.example.voicewallet.domain.AccountMatch
import com.example.voicewallet.domain.AccountRef
import com.example.voicewallet.domain.AnalysisReport
import com.example.voicewallet.domain.Analytics
import com.example.voicewallet.domain.AnalyticsPeriod
import com.example.voicewallet.domain.GoalActivity
import com.example.voicewallet.domain.GoalRules
import com.example.voicewallet.domain.PeriodComparison
import com.example.voicewallet.domain.AnalyticsResult
import com.example.voicewallet.domain.BalanceCalculator
import com.example.voicewallet.domain.BudgetLevel
import com.example.voicewallet.domain.BudgetRules
import com.example.voicewallet.domain.CardLive
import com.example.voicewallet.domain.CardLiveRules
import com.example.voicewallet.domain.BudgetStatus
import com.example.voicewallet.domain.CategoryMatcher
import com.example.voicewallet.domain.CategoryRules
import com.example.voicewallet.domain.NEW_CATEGORY_KEY
import com.example.voicewallet.domain.NewCategory
import com.example.voicewallet.domain.IntentParser
import com.example.voicewallet.domain.Period
import com.example.voicewallet.domain.QueryEngine
import com.example.voicewallet.domain.VoiceIntent
import com.example.voicewallet.voice.Speaker
import com.example.voicewallet.domain.CategoryGuess
import com.example.voicewallet.domain.CategoryChoice
import com.example.voicewallet.domain.RecipientRef
import com.example.voicewallet.domain.DatePreset
import com.example.voicewallet.domain.FinanceError
import com.example.voicewallet.domain.RuleCategorizer
import com.example.voicewallet.domain.FinanceRules
import com.example.voicewallet.domain.TxFilter
import com.example.voicewallet.domain.TxSort
import com.example.voicewallet.domain.OpResult
import com.example.voicewallet.domain.MonthStats
import com.example.voicewallet.domain.Money
import com.example.voicewallet.domain.PhraseParser
import com.example.voicewallet.domain.SpendingAnalysis
import com.example.voicewallet.domain.StatsCalculator
import com.example.voicewallet.voice.VoiceLang
import com.example.voicewallet.voice.VoiceRecognizer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import com.example.voicewallet.Appearance
import com.example.voicewallet.data.AppLanguage
import com.example.voicewallet.data.ThemeMode
import com.example.voicewallet.domain.CategoryConcepts
import com.example.voicewallet.domain.GeminiAssistant
import com.example.voicewallet.security.AppLockLogic
import com.example.voicewallet.security.AutoLockOption

const val DAY_MS = 24L * 60 * 60 * 1000
private const val RATE_WAIT_MS = 5_000L

/** Копия весит килобайты или единицы мегабайт; всё, что больше, точно не она. */
private const val MAX_BACKUP_BYTES = 64 * 1024 * 1024

/** Черновик операции в форме подтверждения (новая или редактируемая). */
data class Draft(
    val id: Long = 0,
    val type: TxType = TxType.EXPENSE,
    val amount: String = "",
    val note: String = "",
    val categoryKey: String = Category.OTHER_EXPENSE.key,
    /** 0 — счёт не выбран; сохранить без выбора счёта нельзя. */
    val accountId: Long = 0,
    val source: TxSource = TxSource.MANUAL,
    val timestamp: Long = System.currentTimeMillis(),
    /** Кто выбрал категорию; null — пользователь вручную / редактирование. */
    val autoSource: CategoryGuess.Source? = null,
    /** Предложенная новая категория; выбрана, когда [categoryKey] = [NEW_CATEGORY_KEY]. */
    val newCategory: NewCategory? = null,
    /** Пользователь выбрал категорию сам: подсказки по описанию её больше не меняют. */
    val categoryPicked: Boolean = false,
    /** Сумма названа в другой валюте: что и по какому курсу пересчитано. */
    val fx: FxQuote? = null,
    /** Фраза, из которой заполнена форма: чтобы было с чем сверить. */
    val heard: String? = null,
    /** Что уточнить по сумме; показывается, пока поле суммы пустое. */
    val amountQuestion: String? = null,
    /** Что уточнить по дате; пока не null, сохранить нельзя. */
    val dateQuestion: String? = null,
)

data class Summary(val income: Long = 0, val expense: Long = 0) {
    val balance: Long get() = income - expense
}

/** Ответ помощника на вопрос или уточнение; показывается карточкой и, по настройке, озвучивается. */
data class AssistantReply(val text: String, val ai: Boolean = false)

/** Реплика в диалоге с помощником. [ai] — ответ получен с помощью ИИ, а не локальных правил. */
data class ChatMessage(
    val id: Long,
    val fromUser: Boolean,
    val text: String,
    val ai: Boolean = false,
    /** Компактная карточка с цифрами и раздел, который можно открыть из ответа. */
    val rows: List<AnswerRow> = emptyList(),
    val section: ReportSection? = null,
)

/** Денежное действие, которое помощник разобрал, но выполнит только после подтверждения в диалоге. */
sealed interface PendingAction {
    data class Transfer(val fromId: Long?, val toId: Long?, val amountMinor: Long?, val fx: FxQuote? = null) : PendingAction
    data class Adjust(
        val accountId: Long,
        val newBalanceMinor: Long?,
        val fx: FxQuote? = null,
        /** Подставляется в поле причины: «Голосом: +250». */
        val reason: String = "",
    ) : PendingAction
}

/** Бюджет категории за текущий месяц. */
data class BudgetItem(val categoryId: String, val status: BudgetStatus)

/** Аналитика за период и, если есть с чем сравнивать, за предыдущий такой же период. */
data class AnalyticsUi(
    val current: AnalyticsResult = AnalyticsResult(),
    /** null — сравнивать не с чем (период «за всё время»). */
    val previous: AnalyticsResult? = null,
    /** Та часть текущего периода, что сравнивается с [previous]. */
    val compared: AnalyticsResult = current,
    val previousSpan: Pair<LocalDate, LocalDate>? = null,
    val comparison: PeriodComparison = PeriodComparison.NO_RECORDS,
    val firstRecordDay: LocalDate? = null,
)

sealed interface UiEvent {
    data class Deleted(val tx: TransactionEntity) : UiEvent
    /** Денежное действие из формы записано в БД. Только после этого закрываются формы и помощник. */
    data object Saved : UiEvent

    /** Неожиданная ошибка при выполнении действия; данные не изменены или откатились транзакцией. */
    data object Failure : UiEvent
    data class BudgetWarning(
        val categoryId: String,
        val level: BudgetLevel,
        val percent: Int,
        /** Потрачено ровно столько, сколько лимит: это ещё не превышение. */
        val exhausted: Boolean = false,
    ) : UiEvent
    /** Короткое сообщение пользователю (результат экспорта, восстановления). */
    data class Notice(val text: String) : UiEvent
    data class Open(val section: ReportSection) : UiEvent
}

/** Проверенная копия, ждущая подтверждения: до него текущие данные не трогаются. */
data class RestorePrompt(val data: BackupData, val summary: BackupSummary)

/** Состояние записи из открытой формы. */
data class SaveState(val saving: Boolean = false, val error: String? = null)

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val container = (app as VoiceWalletApp).container
    private val repo = container.repository
    private val accountRepo = container.accountRepository
    private val categoryRepo = container.categoryRepository
    private val budgetRepo = container.budgetRepository
    private val goalRepo = container.goalRepository

    val noodle = container.noodle

    /** null, пока секретную комнату ни разу не открывали. */
    val secretRoomOpenedAt: StateFlow<Long?> = container.secretRoom.openedAt

    fun unlockSecretRoom() = container.secretRoom.unlock()

    val voice = VoiceRecognizer(app)
    private val speaker = Speaker(app)
    private val settings = container.settings
    private val security = container.security

    val transactions: StateFlow<List<TransactionEntity>> = repo.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Сегодняшняя дата; обновляется при возврате в приложение, чтобы после полуночи сроки были верными. */
    private val _today = MutableStateFlow(LocalDate.now())
    val today: StateFlow<LocalDate> = _today.asStateFlow()

    fun refreshToday() { _today.value = LocalDate.now() }

    val summary: StateFlow<Summary> = combine(transactions, _today) { list, day ->
            val (from, to) = AnalyticsPeriod.THIS_MONTH.range(day, ZoneId.systemDefault())
            val month = list.filter { it.timestamp >= from!! && it.timestamp < to!! }
            Summary(
                income = month.filter { it.type == TxType.INCOME }.sumOf { it.amountMinor },
                expense = month.filter { it.type == TxType.EXPENSE }.sumOf { it.amountMinor },
            )
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Summary())

    /** true, когда база прочитана: до этого экраны показывают заглушки, а не «пусто». */
    val ready: StateFlow<Boolean> = flow {
        // Один раз: дальше за изменениями следят потоки экранов, повторно перечитывать базу ради флага незачем.
        repo.observeAll().first()
        accountRepo.observeBalances().first()
        emit(true)
    }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    // ---- категории ----

    val categories: StateFlow<List<CategoryEntity>> = categoryRepo.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Имя категории без Compose — для поиска. */
    /** Спросить «сколько на продукты» можно на любом из трёх языков, какой бы ни был у интерфейса. */
    private fun anyLanguageNames(ids: Collection<String>): Map<String, String> {
        val contexts = listOf("ru", "en", "ky").map { it to Appearance.inLanguage(getApplication(), it) }
        val byId = categories.value.associateBy { it.id }
        return ids.associateWith { id ->
            val custom = byId[id]?.customName
            contexts.joinToString(" ") { (language, context) ->
                CategoryConcepts.localizedName(id, custom, language)
                    ?: Category.fromKeyOrNull(id)?.let { context.getString(it.label) } ?: id
            }
        }
    }

    fun categoryName(id: String): String {
        val custom = categories.value.firstOrNull { it.id == id }?.customName
        return CategoryConcepts.localizedName(id, custom, Appearance.language(getApplication()))
            ?: Category.fromKeyOrNull(id)?.let { str(it.label) } ?: id
    }

    private fun categoryType(id: String): TxType? =
        categories.value.firstOrNull { it.id == id }?.type ?: Category.fromKeyOrNull(id)?.type

    private fun namesOfType(type: TxType, exceptId: String? = null): List<String> =
        categories.value.filter { it.type == type && it.id != exceptId }.map { categoryName(it.id) }

    fun createCategory(name: String, type: TxType, iconKey: String, colorArgb: Long, onResult: (OpResult<String>) -> Unit = {}) {
        launchSafe { onResult(categoryRepo.create(name, type, iconKey, colorArgb, namesOfType(type))) }
    }

    fun editCategory(cat: CategoryEntity, name: String?, iconKey: String, colorArgb: Long, onResult: (OpResult<Unit>) -> Unit = {}) {
        launchSafe {
            onResult(categoryRepo.edit(cat.id, name, iconKey, colorArgb, namesOfType(cat.type, exceptId = cat.id)))
        }
    }

    fun setCategoryHidden(id: String, hidden: Boolean, onResult: (OpResult<Unit>) -> Unit = {}) {
        launchSafe { onResult(categoryRepo.setHidden(id, hidden)) }
    }

    fun deleteCategory(id: String, moveToId: String, onResult: (OpResult<Int>) -> Unit = {}) {
        launchSafe {
            val result = categoryRepo.delete(id, moveToId)
            if (result is OpResult.Ok && _filter.value.categoryKey == id) updateFilter { it.copy(categoryKey = null) }
            onResult(result)
        }
    }

    // ---- бюджеты и цели ----

    val budgets: StateFlow<List<BudgetEntity>> = budgetRepo.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Бюджеты с расходом за текущий месяц; самые «горячие» первыми. */
    val budgetItems: StateFlow<List<BudgetItem>> = combine(budgets, transactions, _today) { list, txs, day ->
        budgetItemsOf(list, txs, day)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private fun budgetItemsOf(
        list: List<BudgetEntity>,
        txs: List<TransactionEntity>,
        day: LocalDate = LocalDate.now(),
    ): List<BudgetItem> {
        val month = YearMonth.from(day)
        val zone = ZoneId.systemDefault()
        return list.map { b ->
            BudgetItem(b.categoryId, BudgetRules.status(BudgetRules.spentInMonth(txs, b.categoryId, month, zone), b.limitMinor))
        }.sortedByDescending { it.status.percent }
    }

    fun setCardCaptions(value: Boolean) {
        settings.cardCaptions = value
        _cardCaptions.value = value
    }

    private val _cardCaptions = MutableStateFlow(settings.cardCaptions)
    val cardCaptions: StateFlow<Boolean> = _cardCaptions.asStateFlow()

    private val _cardTilt = MutableStateFlow(settings.cardTilt)
    val cardTilt: StateFlow<Boolean> = _cardTilt.asStateFlow()

    fun setCardTilt(value: Boolean) {
        settings.cardTilt = value
        _cardTilt.value = value
    }

    fun setBudget(categoryId: String, limitMinor: Long, onResult: (OpResult<Unit>) -> Unit = {}) {
        launchSafe { onResult(budgetRepo.setLimit(categoryId, limitMinor)) }
    }

    fun removeBudget(categoryId: String) {
        launchSafe { budgetRepo.remove(categoryId) }
    }

    val goals: StateFlow<List<GoalProgress>> = goalRepo.observeProgress()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Что видят живые карточки: серия записей, траты недели, самый заполненный бюджет и цели. */
    /** Пополнения целей за этот месяц и даты последних — по записанным операциям цели. */
    val goalActivity: StateFlow<Map<Long, GoalActivity>> =
        combine(goalRepo.observeContributions(), _today) { list, day ->
            GoalRules.activity(list, YearMonth.from(day), ZoneId.systemDefault())
        }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val cardLive: StateFlow<CardLive> = combine(transactions, budgetItems, goals, categories, _today) { txs, items, goalList, _, day ->
        val top = items.firstOrNull()
        CardLiveRules.build(
            txs, goalList, top?.status?.percent, top?.let { categoryName(it.categoryId) }.orEmpty(),
            day, ZoneId.systemDefault(),
            budgetCategoryOver = items.any { it.status.isOver },
            budgetLimit = items.sumOf { it.status.limitMinor },
            budgetSpent = items.sumOf { it.status.spentMinor },
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CardLive())

    fun createGoal(name: String, targetMinor: Long, onResult: (OpResult<Long>) -> Unit = {}) {
        launchSafe { onResult(goalRepo.create(name, targetMinor)) }
    }

    /** [amountMinor] > 0 — пополнить цель со счёта, < 0 — вернуть деньги на счёт. */
    fun contributeToGoal(goalId: Long, accountId: Long, amountMinor: Long, onResult: (OpResult<Long>) -> Unit = {}) {
        launchSafe { onResult(goalRepo.contribute(goalId, accountId, amountMinor)) }
    }

    /** [returnToAccountId] == null — удалить без изменения балансов. */
    fun deleteGoal(goalId: Long, returnToAccountId: Long?, onResult: (OpResult<Unit>) -> Unit) {
        launchSafe { onResult(goalRepo.delete(goalId, returnToAccountId)) }
    }

    // ---- регулярные платежи и прогноз ----

    private val recurringRepo = container.recurringRepository

    val recurring: StateFlow<List<RecurringEntity>> = recurringRepo.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val occurrences: StateFlow<List<OccurrenceEntity>> = recurringRepo.observeOccurrences()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _horizon = MutableStateFlow(ForecastHorizon.MONTH_END)
    val horizon: StateFlow<ForecastHorizon> = _horizon.asStateFlow()

    fun setHorizon(value: ForecastHorizon) { _horizon.value = value }

    /** null, пока база не прочитана. Строится прямо из потоков базы, чтобы не показать прогноз по пустым спискам. */
    val forecast: StateFlow<Forecast?> = combine(
        combine(_today, _horizon, ::Pair),
        recurringRepo.observeAll(),
        recurringRepo.observeOccurrences(),
        accountRepo.observeBalances(),
        repo.observeAll(),
    ) { (day, horizon), schedules, done, balances, txs ->
        val active = balances.filter { !it.account.isArchived }
        Forecasting.build(
            today = day,
            horizon = horizon,
            balanceMinor = active.sumOf { it.balanceMinor },
            schedules = schedules,
            activeAccounts = active.map { it.account.id }.toSet(),
            transactions = txs,
            fromSchedules = done.mapNotNull { it.transactionId }.toSet(),
            zone = ZoneId.systemDefault(),
            finished = schedules.filter { s ->
                s.period == RepeatPeriod.ONCE && done.any { o ->
                    o.scheduleId == s.id && o.dueDay == s.nextDay &&
                        (o.status == OccurrenceStatus.SKIPPED || txs.any { it.id == o.transactionId })
                }
            }.map { it.id }.toSet(),
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /**
     * Умный обзор расходов. Считается только на устройстве, по истории операций; наружу ничего не отправляется.
     * null, пока база не прочитана: пустой список показал бы «данных нет» ещё до загрузки.
     */
    val insights: StateFlow<AnalysisReport?> = combine(
        _today,
        repo.observeAll(),
        recurringRepo.observeAll(),
        budgetRepo.observeAll(),
    ) { day, txs, schedules, budgetList ->
        SpendingAnalysis.build(
            txs = txs,
            schedules = schedules,
            categoriesWithBudget = budgetList.map { it.categoryId }.toSet(),
            today = day,
            zone = ZoneId.systemDefault(),
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun saveRecurring(input: RecurringInput, onResult: (OpResult<Long>) -> Unit) {
        launchSafe { onResult(recurringRepo.save(input)) }
    }

    fun setRecurringEnabled(id: Long, enabled: Boolean) {
        launchSafe { recurringRepo.setEnabled(id, enabled) }
    }

    fun deleteRecurring(id: Long) {
        launchSafe { recurringRepo.delete(id) }
    }

    fun recordRecurring(id: Long, dueDay: Long, amountMinor: Long, accountId: Long, onResult: (OpResult<Long>) -> Unit) {
        launchSafe { onResult(recurringRepo.record(id, dueDay, amountMinor, accountId)) }
    }

    fun skipRecurring(id: Long, dueDay: Long, onResult: (OpResult<Unit>) -> Unit) {
        launchSafe { onResult(recurringRepo.skip(id, dueDay)) }
    }

    // ---- аналитика ----

    private val _analyticsPeriod = MutableStateFlow(AnalyticsPeriod.THIS_MONTH)
    val analyticsPeriod: StateFlow<AnalyticsPeriod> = _analyticsPeriod.asStateFlow()

    /** null — все счета. */
    private val _analyticsAccount = MutableStateFlow<Long?>(null)
    val analyticsAccount: StateFlow<Long?> = _analyticsAccount.asStateFlow()

    fun setAnalyticsPeriod(p: AnalyticsPeriod) { _analyticsPeriod.value = p }
    fun setAnalyticsAccount(id: Long?) { _analyticsAccount.value = id }

    val analytics: StateFlow<AnalyticsUi> = combine(
        transactions, accountRepo.observeAdjustments(), _analyticsPeriod, _analyticsAccount, _today,
    ) { txs, adjustments, period, account, today ->
        val zone = ZoneId.systemDefault()
        val (from, to) = period.range(today, zone)
        val current = Analytics.compute(txs, adjustments, account, from, to, zone)
        val range = period.previousRange(today, zone) ?: return@combine AnalyticsUi(current)
        // Сравниваются равные отрезки: текущий по сегодня и те же дни прошлого.
        val (comparedFrom, comparedTo) = period.comparedRange(today, zone)
        val first = txs.filter { account == null || it.accountId == account }.minOfOrNull { it.timestamp }
        fun day(millis: Long) = java.time.Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
        AnalyticsUi(
            current = current,
            previous = Analytics.compute(txs, adjustments, account, range.first, range.second, zone),
            compared = Analytics.compute(txs, adjustments, account, comparedFrom, comparedTo, zone),
            previousSpan = day(range.first) to day(range.second).minusDays(1),
            comparison = Analytics.comparison(first, range.first, range.second),
            firstRecordDay = first?.let(::day),
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AnalyticsUi())

    // ---- поиск и фильтры истории ----

    private val _filter = MutableStateFlow(TxFilter())
    val filter: StateFlow<TxFilter> = _filter.asStateFlow()

    private val _datePreset = MutableStateFlow(DatePreset.ALL)
    val datePreset: StateFlow<DatePreset> = _datePreset.asStateFlow()

    val filteredTransactions: StateFlow<List<TransactionEntity>> =
        combine(transactions, _filter, categories) { list, f, _ -> f.apply(list, ::categoryName) }
            .flowOn(Dispatchers.Default)
            // Eagerly: при открытии истории список уже готов и не мигает «ничего не найдено».
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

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
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    fun createAccount(name: String, type: AccountType, initialBalanceMinor: Long, onResult: (OpResult<Long>) -> Unit = {}) {
        launchSafe { onResult(accountRepo.createAccount(name, type, initialBalanceMinor)) }
    }

    fun renameAccount(id: Long, name: String, onResult: (OpResult<Unit>) -> Unit = {}) {
        launchSafe { onResult(accountRepo.renameAccount(id, name)) }
    }

    fun archiveAccount(id: Long, archived: Boolean = true) {
        launchSafe { accountRepo.setArchived(id, archived) }
    }

    /** Что будет удалено вместе со счётом — для окна подтверждения. */
    suspend fun accountUsage(id: Long): AccountUsage = accountRepo.usage(id)

    /** Удаляет счёт без возможности отмены. [onResult] получает false, если это последний счёт. */
    fun deleteAccount(id: Long, onResult: (Boolean) -> Unit = {}) {
        launchSafe {
            val account = accountRepo.observeAccounts().first().firstOrNull { it.id == id } ?: return@launchSafe
            val name = accountName(account)
            val result = accountRepo.deleteAccount(id, str(R.string.deleted_account_note, name))
            if (result is OpResult.Ok) {
                // Всё в памяти, что ссылалось на удалённый счёт, сбрасываем.
                if (_analyticsAccount.value == id) _analyticsAccount.value = null
                if (_filter.value.accountId == id) updateFilter { it.copy(accountId = null) }
                _draft.value?.let { if (it.accountId == id) _draft.value = it.copy(accountId = 0) }
                _pending.value = null
                notice(R.string.account_deleted, name)
            }
            onResult(result is OpResult.Ok)
        }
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
        }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MonthStats())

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
        VoiceLang.entries.firstOrNull { it.tag == settings.voiceLangTag } ?: when (Locale.getDefault().language) {
            "ru", "ky" -> VoiceLang.RU // по умолчанию русский: он распознаётся надёжнее; кыргызский включается вручную
            else -> VoiceLang.EN
        }
    )
    val lang: StateFlow<VoiceLang> = _lang.asStateFlow()

    // Канал, а не SharedFlow: если экран в этот момент пересоздаётся (поворот, смена языка),
    // «сохранено» дождётся нового подписчика и помощник всё равно закроется.
    private val _events = Channel<UiEvent>(Channel.BUFFERED)
    val events: Flow<UiEvent> = _events.receiveAsFlow()

    init {
        // Курсы обновляются заранее, чтобы были под рукой и без интернета. Неудача ничего не ломает.
        viewModelScope.launch { runCatching { container.exchangeRates.refreshIfStale() } }
        launchSafe {
            voice.finalResults.collect { submitPhrase(it, TxSource.VOICE) }
        }
        launchQuietly { noodle.watch(repo.observeAll(), goalRepo.observeProgress()) }
    }

    /** Соблюдение бюджета за прошлый месяц; повторная проверка того же месяца ничего не показывает. */
    fun checkNoodleBudgets() {
        launchQuietly { noodle.checkBudgets(budgetRepo.observeAll().first(), repo.observeAll().first()) }
    }

    /** Сбой маскота не должен выглядеть как ошибка приложения. */
    private fun launchQuietly(block: suspend () -> Unit): Job =
        viewModelScope.launch {
            try {
                block()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("Noodle", e)
            }
        }

    private val _appLanguage = MutableStateFlow(settings.appLanguage)
    val appLanguage: StateFlow<AppLanguage> = _appLanguage.asStateFlow()

    private val _themeMode = MutableStateFlow(settings.themeMode)
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _cardStyle = MutableStateFlow(savedCardStyle())
    val cardStyle: StateFlow<CardStyle> = _cardStyle.asStateFlow()

    /** Выбор удалённого скина заменяется на действующий и сразу записывается обратно. */
    private fun savedCardStyle(): CardStyle {
        val saved = settings.cardStyle
        val style = CardStyle.byName(saved)
        if (saved != null && saved != style.name) settings.cardStyle = style.name
        return style
    }

    /** Выбранный вручную скин закрепляется: авто-режим выключается. */
    fun setCardStyle(value: CardStyle) {
        settings.cardStyle = value.name
        _cardStyle.value = value
        setCardAutoNoodle(false)
    }

    private val _cardAutoNoodle = MutableStateFlow(settings.cardAutoNoodle)
    val cardAutoNoodle: StateFlow<Boolean> = _cardAutoNoodle.asStateFlow()

    fun setCardAutoNoodle(value: Boolean) {
        settings.cardAutoNoodle = value
        _cardAutoNoodle.value = value
    }

    /** Экран после вызова пересоздаётся. Уже готовые тексты на прежнем языке убираются. */
    fun setAppLanguage(value: AppLanguage) {
        settings.appLanguage = value
        _appLanguage.value = value
        clearChat()
        clearSaveError()
        // Кыргызское распознавание есть не на всех телефонах, поэтому само не включается.
        when (value) {
            AppLanguage.RU -> setLang(VoiceLang.RU)
            AppLanguage.EN -> setLang(VoiceLang.EN)
            else -> Unit
        }
    }

    fun setThemeMode(value: ThemeMode) {
        settings.themeMode = value
        _themeMode.value = value
    }

    // ---- безопасность: блокировка входа и скрытие баланса ----

    private val _hideBalances = MutableStateFlow(settings.hideBalances)
    val hideBalances: StateFlow<Boolean> = _hideBalances.asStateFlow()

    fun toggleHideBalances() = setHideBalances(!_hideBalances.value)

    fun setHideBalances(value: Boolean) {
        settings.hideBalances = value
        _hideBalances.value = value
    }

    private val _biometricEnabled = MutableStateFlow(security.biometricEnabled)
    val biometricEnabled: StateFlow<Boolean> = _biometricEnabled.asStateFlow()

    fun setBiometricEnabled(value: Boolean) {
        security.biometricEnabled = value
        _biometricEnabled.value = security.biometricEnabled
    }

    private val _hasPin = MutableStateFlow(security.hasPin())
    val hasPin: StateFlow<Boolean> = _hasPin.asStateFlow()

    /** Хранилище не зашифровано (редкий сбой Keystore): PIN предлагать нельзя — он лежал бы открытым текстом. */
    val canUsePin: Boolean get() = security.encryptedStorageAvailable

    /** false — не удалось сохранить (например, неверный формат); состояние не меняется. */
    fun setPin(pin: String): Boolean {
        val ok = security.setPin(pin)
        if (ok) _hasPin.value = true
        return ok
    }

    fun removePin() {
        security.clearPin()
        _hasPin.value = false
        _biometricEnabled.value = false
    }

    fun tryPin(pin: String): Boolean = security.tryPin(pin, System.currentTimeMillis())

    fun pinLockoutRemainingMillis(): Long = security.pinLockoutRemainingMillis(System.currentTimeMillis())

    private val _autoLockOption = MutableStateFlow(security.autoLockOption)
    val autoLockOption: StateFlow<AutoLockOption> = _autoLockOption.asStateFlow()

    fun setAutoLockOption(value: AutoLockOption) {
        security.autoLockOption = value
        _autoLockOption.value = value
    }

    private val _hideInRecents = MutableStateFlow(security.hideInRecents)
    val hideInRecents: StateFlow<Boolean> = _hideInRecents.asStateFlow()

    fun setHideInRecents(value: Boolean) {
        security.hideInRecents = value
        _hideInRecents.value = value
    }

    // ---- достижения ----
    // Объявлены после полей безопасности и со своим init: свойства инициализируются по порядку.

    private val achievementStore = container.achievements

    val achievements: StateFlow<List<AchievementProgress>> = combine(
        combine(
            repo.observeAll(), accountRepo.observeAdjustments(), goalRepo.observeProgress(),
            budgetRepo.observeAll(), container.recurringRepository.observeAll(),
        ) { txs, adjustments, goals, budgets, recurring ->
            AchievementInput(txs, adjustments.size, goals, budgets, recurring)
        },
        achievementStore.state, _biometricEnabled, _hasPin,
        // Дата секретной комнаты приходит из её собственного хранилища.
        combine(container.secretRoom.openedAt, _today, ::Pair),
    ) { data, state, biometric, pin, (secretAt, today) ->
        val unlocked = if (secretAt == null) state.unlocked else state.unlocked + (AchievementCatalog.SECRET_ROOM to secretAt)
        AchievementRules.evaluate(
            data.copy(
                weeklyReviewStreak = AchievementRules.currentWeeklyStreak(state.weeklyStreak, state.lastReviewWeek, today),
                reportDays = state.reportDays,
                csvExported = state.csvExported,
                backupCreated = state.backupCreated,
                securityEnabled = biometric || pin,
                secretRoomOpened = secretAt != null,
                today = today,
            ),
            unlocked,
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // Только что полученные значки, которые ещё не показали подбрасыванием монеты.
    private val _coinQueue = MutableStateFlow<List<String>>(emptyList())
    val coinQueue: StateFlow<List<String>> = _coinQueue.asStateFlow()

    fun dismissCoin() = _coinQueue.update { it.drop(1) }

    init {
        launchQuietly {
            achievements.collect { list ->
                if (list.isEmpty()) return@collect // ещё не загрузились
                val fresh = achievementStore.unlock(list.filter { it.isUnlocked }.map { it.def.id })
                if (fresh.isNotEmpty()) _coinQueue.update { it + fresh }
            }
        }
    }

    /** Открыт экран аналитики. Пустой отчёт за просмотр не считается. */
    fun recordReportViewed() {
        launchQuietly {
            if (repo.observeAll().first().isNotEmpty()) achievementStore.recordReportViewed(LocalDate.now())
        }
    }

    // Блокировка экрана приложения. Новый ViewModel (запуск приложения) начинает запертым, если задан PIN.
    private var pausedAtMillis: Long? = null

    private val _locked = MutableStateFlow(security.isAppLockConfigured())
    val locked: StateFlow<Boolean> = _locked.asStateFlow()

    fun onAppBackgrounded() {
        pausedAtMillis = System.currentTimeMillis()
    }

    fun onAppForegrounded() {
        val shouldLock = AppLockLogic.shouldLockOnForeground(
            configured = security.isAppLockConfigured(),
            cold = false,
            option = security.autoLockOption,
            pausedAtMillis = pausedAtMillis,
            nowMillis = System.currentTimeMillis(),
        )
        // Один уход в фон учитывается один раз: иначе поворот экрана позже запер бы по старой отметке.
        pausedAtMillis = null
        if (shouldLock) _locked.value = true
    }

    /** Экран блокировки подтвердил вход: биометрия или PIN. */
    fun unlock() {
        _locked.value = false
    }

    private fun aiReason(raw: String): String = when {
        raw == GeminiAssistant.ERR_OFFLINE -> str(R.string.ai_err_offline)
        raw.startsWith(GeminiAssistant.ERR_TIMEOUT) -> str(R.string.ai_err_timeout) + raw.removePrefix(GeminiAssistant.ERR_TIMEOUT)
        raw.startsWith(GeminiAssistant.ERR_NOT_JSON) -> str(R.string.ai_err_bad)
        else -> raw
    }

    fun setLang(value: VoiceLang) {
        settings.voiceLangTag = value.tag
        _lang.value = value
    }

    /** Сообщение помощника о проблеме с микрофоном или распознаванием. */
    fun assistantNotice(text: String) {
        lastViaAi = false
        addChat(fromUser = false, text = text)
    }

    /** Пользователь закрыл помощника: ни запись, ни незаконченный разбор не должны потом открыть форму. */
    fun abandonAssistant() {
        voice.stop()
        cancelAssistant()
    }

    fun startListening() {
        resetAssistant()
        voice.start(_lang.value)
    }

    fun stopListening() = voice.stopListening()

    // ---- помощник ----

    private val _reply = MutableStateFlow<AssistantReply?>(null)
    val reply: StateFlow<AssistantReply?> = _reply.asStateFlow()

    private val _pending = MutableStateFlow<PendingAction?>(null)
    val pending: StateFlow<PendingAction?> = _pending.asStateFlow()

    private val _voiceReplies = MutableStateFlow(settings.voiceReplies)
    val voiceReplies: StateFlow<Boolean> = _voiceReplies.asStateFlow()

    fun setVoiceReplies(on: Boolean) {
        settings.voiceReplies = on
        _voiceReplies.value = on
        if (!on) speaker.stop()
    }

    fun dismissReply() {
        _reply.value = null
        speaker.stop()
    }

    fun clearPending() {
        if (_saveState.value.saving) return
        clearSaveError()
        _pending.value = null
    }

    /**
     * Запуск с защитой: сбой БД или другая ошибка не роняет приложение, а показывается сообщением.
     * Отмена корутины пробрасывается как обычно.
     */
    private fun launchSafe(block: suspend CoroutineScope.() -> Unit): Job =
        viewModelScope.launch {
            try {
                block()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(UiEvent.Failure)
            }
        }

    // ---------- резервная копия и экспорт ----------

    private val backupRepo = container.backupRepository
    private val _restorePrompt = MutableStateFlow<RestorePrompt?>(null)
    val restorePrompt: StateFlow<RestorePrompt?> = _restorePrompt.asStateFlow()

    private fun notice(resId: Int, vararg args: Any) {
        viewModelScope.launch { _events.send(UiEvent.Notice(str(resId, *args))) }
    }

    private fun writeTo(uri: Uri, bytes: ByteArray) {
        val out = getApplication<Application>().contentResolver.openOutputStream(uri, "wt") ?: throw java.io.IOException("no stream")
        out.use { it.write(bytes) }
    }

    /** Читает не больше [MAX_BACKUP_BYTES]; больший файл точно не наша копия. null — слишком большой. */
    private fun readFrom(uri: Uri): ByteArray? {
        val input = getApplication<Application>().contentResolver.openInputStream(uri) ?: throw java.io.IOException("no stream")
        return input.use {
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = it.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                if (out.size() > MAX_BACKUP_BYTES) return@use null
            }
            out.toByteArray()
        }
    }

    fun exportBackup(uri: Uri) {
        launchSafe {
            val count = try {
                withContext(Dispatchers.IO) {
                    val data = backupRepo.snapshot()
                    val json = BackupCodec.encode(data, System.currentTimeMillis(), backupRepo.dbVersion())
                    // Копия, которую нельзя восстановить, хуже, чем её отсутствие: проверяем до сообщения об успехе.
                    if (BackupCodec.decode(json) !is BackupDecode.Ok) throw java.io.IOException("backup self-check failed")
                    writeTo(uri, json.toByteArray(Charsets.UTF_8))
                    data.transactions.size
                }
            } catch (e: java.io.IOException) {
                notice(R.string.backup_export_failed)
                return@launchSafe
            }
            achievementStore.recordBackupCreated()
            notice(R.string.backup_export_done, count)
        }
    }

    fun exportCsv(uri: Uri) {
        launchSafe {
            val rows = try {
                withContext(Dispatchers.IO) {
                    val data = backupRepo.snapshot()
                    val names = data.categories.associate { c ->
                        c.id to container.categoryName(c)
                    }
                    val csv = CsvExport.build(
                        data = data,
                        zone = ZoneId.systemDefault(),
                        accountName = { a -> accountName(a) },
                        categoryName = { key -> names[key] ?: key },
                    )
                    writeTo(uri, (CsvExport.BOM + csv).toByteArray(Charsets.UTF_8))
                    data.transactions.size + data.transfers.size + data.adjustments.size + data.contributions.size
                }
            } catch (e: java.io.IOException) {
                notice(R.string.backup_export_failed)
                return@launchSafe
            }
            if (rows > 0) achievementStore.recordCsvExported()
            notice(R.string.csv_export_done, rows)
        }
    }

    /** Шаг 1 восстановления: читаем и полностью проверяем файл. Данные не меняются, пока пользователь не подтвердит. */
    fun prepareRestore(uri: Uri) {
        launchSafe {
            val bytes = try {
                withContext(Dispatchers.IO) { readFrom(uri) }
            } catch (e: java.io.IOException) {
                notice(R.string.restore_read_failed)
                return@launchSafe
            }
            val decoded = if (bytes == null) BackupDecode.Err(BackupError.NOT_A_BACKUP)
            else withContext(Dispatchers.Default) { BackupCodec.decode(bytes.toString(Charsets.UTF_8)) }
            when (decoded) {
                is BackupDecode.Ok -> _restorePrompt.value = RestorePrompt(decoded.data, decoded.summary)
                is BackupDecode.Err -> notice(
                    when (decoded.error) {
                        BackupError.NOT_A_BACKUP -> R.string.restore_err_not_backup
                        BackupError.NEWER_FORMAT -> R.string.restore_err_newer
                        BackupError.CORRUPT -> R.string.restore_err_corrupt
                    },
                )
            }
        }
    }

    fun cancelRestore() {
        _restorePrompt.value = null
    }

    /** Шаг 2: заменяем все данные. Одна транзакция: при любой ошибке прежние данные остаются. */
    fun confirmRestore() {
        val prompt = _restorePrompt.value ?: return
        _restorePrompt.value = null
        cancelAssistant()
        launchSafe {
            try {
                withContext(Dispatchers.IO) { backupRepo.restore(prompt.data) }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                notice(R.string.restore_failed)
                return@launchSafe
            }
            // Всё, что в памяти ссылалось на старые данные, сбрасываем.
            _draft.value = null
            _pending.value = null
            _action.value = null
            _filter.value = TxFilter()
            _datePreset.value = DatePreset.ALL
            _analyticsAccount.value = null
            clearChat()
            notice(R.string.restore_done, prompt.summary.transactions)
        }
    }

    /** Тексты на языке приложения: у Application конфигурация системная. */
    private fun str(id: Int, vararg args: Any): String = Appearance.wrap(getApplication()).getString(id, *args)

    private fun accountName(a: AccountEntity): String = a.customName ?: when (a.systemKey) {
        "cash" -> str(R.string.acct_cash)
        "simbank" -> str(R.string.acct_simbank)
        "optima" -> str(R.string.acct_optima)
        "mbank" -> str(R.string.acct_mbank)
        else -> str(R.string.account)
    }

    /** Ответы помощника написаны на языке приложения, значит и читать их надо на нём. */
    private fun speechLocale(): Locale = Locale.forLanguageTag(Appearance.language(getApplication()))

    private val _chat = MutableStateFlow<List<ChatMessage>>(emptyList())
    val chat: StateFlow<List<ChatMessage>> = _chat.asStateFlow()
    private var chatId = 0L
    private var lastViaAi = false

    fun clearChat() {
        _chat.value = emptyList()
        dialog = DialogContext()
        _action.value = null
        resetAssistant()
    }

    private fun addChat(fromUser: Boolean, text: String, ai: Boolean = false, answer: Answer? = null) {
        // Историю диалога держим в памяти, не в базе, и не длиннее 40 реплик.
        _chat.value = (_chat.value + ChatMessage(++chatId, fromUser, text, ai, answer?.rows.orEmpty(), answer?.section)).takeLast(40)
    }

    /** Есть ли у приложения настроенный ИИ-прокси (адрес и токен заданы при сборке). */
    val aiConfigured: Boolean = container.assistant != null

    private val _aiEnabled = MutableStateFlow(settings.aiAssistant)
    val aiEnabled: StateFlow<Boolean> = _aiEnabled.asStateFlow()

    fun setAiEnabled(on: Boolean) {
        settings.aiAssistant = on
        _aiEnabled.value = on
    }

    private fun say(text: String, source: TxSource, answer: Answer? = null) {
        addChat(fromUser = false, text = text, ai = lastViaAi, answer = answer)
        _reply.value = AssistantReply(text, lastViaAi)
        if (source == TxSource.VOICE && settings.voiceReplies) speaker.speak(text, speechLocale())
    }

    private fun periodPhrase(p: Period): String = str(
        when (p) {
            Period.TODAY -> R.string.phrase_today
            Period.YESTERDAY -> R.string.phrase_yesterday
            Period.THIS_YEAR -> R.string.phrase_year
            Period.THIS_WEEK -> R.string.phrase_week
            Period.THIS_MONTH -> R.string.phrase_month
            Period.LAST_MONTH -> R.string.phrase_last_month
            Period.ALL -> R.string.phrase_all
        }
    )

    /**
     * Разбирает фразу (голосовую или из примера) в намерение и выполняет его.
     * Разбор только локальный и работает без интернета. Приложение проверяет намерение и
     * не сохраняет денежные операции без подтверждения пользователем.
     */
    fun submitPhrase(text: String, source: TxSource = TxSource.MANUAL) {
        // Пока записывается предыдущая операция, новая фраза не должна подменить форму.
        if (_saveState.value.saving) return
        clearSaveError()
        if (text.isNotBlank()) addChat(fromUser = true, text = text.trim())
        cancelAssistant()
        handleJob = launchSafe {
            _processing.value = true
            try {
                handle(text, source)
            } finally {
                // Отменённый разбор не трогает индикатор: им уже управляет тот, кто отменил.
                if (coroutineContext.isActive) _processing.value = false
            }
        }
    }

    private var handleJob: Job? = null

    /** Отменяет незаконченный разбор: запоздавший ответ ИИ не должен подменить форму, которую заполняет пользователь. */
    private fun cancelAssistant() {
        handleJob?.cancel()
        handleJob = null
        _processing.value = false
    }

    private suspend fun handle(text: String, source: TxSource) {
        val all = accountRepo.observeBalances().first()
        val active = all.filter { !it.account.isArchived }
        val refs = active.map {
            AccountRef(it.account.id, AccountAliases.forSystemKey(it.account.systemKey), listOfNotNull(it.account.customName))
        }
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now()
        // Вопросы об отчётах и изменения разбираются на устройстве: внешнему ИИ такую фразу не отправляем.
        val local = FinanceParser.parse(text, dialog)
        val recipients = categoryRepo.observeAll().first()
            .filter { it.type == TxType.EXPENSE && !it.isHidden }
            .mapNotNull { c -> c.customName?.let { RecipientRef(c.id, it) } }
        var parsed: VoiceIntent = local?.let { VoiceIntent.Finance(it) }
            ?: IntentParser.parse(text, refs, today, recipients)
        lastViaAi = false
        // Если ИИ включён и настроен, каждую фразу разбирает он; локальный разбор остаётся запасным.
        // Если ИИ не ответил (нет сети, таймаут, ошибка прокси), остаётся локальный результат, и мы прямо говорим об этом.
        val assistant = container.assistant
        // «Плюс/минус на счёт» локальный разбор понимает сам: внешний ИИ такого намерения не знает.
        // Расход человеку из категорий и перевод вам тоже решаются на устройстве: ИИ мог бы принять его за перевод.
        val toPerson = (parsed as? VoiceIntent.AddTransaction)?.categoryId != null
        if (assistant != null && settings.aiAssistant && local == null && !toPerson && parsed !is VoiceIntent.ChangeBalance) {
            val ai = assistant.interpret(
                text = text,
                lang = Appearance.language(getApplication()),
                today = today,
                categories = categories.value.filter { !it.isHidden && CategoryRules.canHide(it.id) }.map { categoryName(it.id) },
                accounts = active.map { AiAccount(it.account.id, listOf(accountName(it.account)) + refs.first { r -> r.id == it.account.id }.aliases.take(4)) },
            )
            when {
                ai == null -> addChat(
                    fromUser = false,
                    text = str(R.string.ans_ai_unavailable) + (assistant.lastError?.let { "\n" + str(R.string.ans_ai_reason, aiReason(it)) } ?: ""),
                    ai = false,
                )
                ai !is VoiceIntent.Unknown -> {
                    parsed = IntentParser.complete(ai, parsed)
                    lastViaAi = true
                }
            }
        }
        // «А в прошлом?» после вопроса о тратах или доходах идёт прежним путём ответа.
        (parsed as? VoiceIntent.Finance)?.request?.let { r ->
            val period = r.period ?: Period.THIS_MONTH
            if (r.topic == Topic.SPENT) parsed = VoiceIntent.QuerySpent(period, r.categoryText)
            if (r.topic == Topic.INCOME) parsed = VoiceIntent.QueryIncome(period)
        }
        remember(parsed)
        var fx: FxQuote? = null
        // Неоднозначную фразу не превращаем в операцию молча, даже если ИИ уверен в ответе.
        val check = PhraseGuard.check(text)
        val changesMoney = parsed is VoiceIntent.AddTransaction || parsed is VoiceIntent.Transfer ||
            parsed is VoiceIntent.AdjustBalance || parsed is VoiceIntent.ChangeBalance
        val movesBalance = parsed is VoiceIntent.Transfer || parsed is VoiceIntent.AdjustBalance || parsed is VoiceIntent.ChangeBalance
        if (changesMoney && check.negated) return say(str(R.string.ask_negated), source)
        val amountQuestion = check.amount?.let {
            str(
                when (it) {
                    AmountIssue.SEVERAL -> R.string.ask_amount_several
                    AmountIssue.EITHER -> R.string.ask_amount_either
                    AmountIssue.UNCLEAR -> R.string.ask_amount_unclear
                }
            )
        }
        // Перевод и корректировку без точной суммы не открываем вовсе: просим повторить.
        if (amountQuestion != null && movesBalance) {
            return say(amountQuestion, source)
        }
        // У переводов и корректировок нет даты: будущую нельзя молча провести сегодняшней.
        if (movesBalance &&
            SpokenDate.find(PhraseGuard.splitComment(text).first.lowercase(), today).issue == DateIssue.FUTURE
        ) {
            return say(str(R.string.ask_date_future), source)
        }
        val spoken = if (changesMoney) ForeignCurrency.detect(PhraseGuard.splitComment(text).first) else null
        // Сумма неоднозначна и названа в другой валюте: пересчитывать нечего, но о валюте надо сказать.
        val foreign = spoken.takeIf { amountQuestion == null }
        val intent = if (foreign == null) parsed else {
            val quote = quoteFor(foreign)
            fx = quote
            // Число в чужой валюте никогда не попадает в сумму как сомы: без курса поле остаётся пустым.
            when (val p = parsed) {
                is VoiceIntent.AddTransaction -> p.copy(amountMinor = quote.somMinor, note = ForeignCurrency.cleanNote(p.note))
                is VoiceIntent.Transfer -> p.copy(amountMinor = quote.somMinor)
                is VoiceIntent.AdjustBalance -> p.copy(newBalanceMinor = quote.somMinor)
                is VoiceIntent.ChangeBalance -> p.copy(deltaMinor = quote.somMinor?.let { if (p.decrease) -it else it })
                else -> p
            }
        }
        if (fx != null && fx.somMinor == null) say(str(R.string.fx_no_rate), source)
        fun nameOf(id: Long) = active.firstOrNull { it.account.id == id }?.let { accountName(it.account) }.orEmpty()
        fun namesOf(ids: List<Long>) = ids.joinToString(", ") { nameOf(it) }

        when (intent) {
            is VoiceIntent.AddTransaction -> {
                val accountId = when (val m = intent.account) {
                    is AccountMatch.Found -> m.id
                    AccountMatch.NotMentioned -> active.singleOrNull()?.account?.id ?: 0L
                    is AccountMatch.Ambiguous -> 0L
                }
                if (accountId == 0L) {
                    val m = intent.account
                    say(
                        if (m is AccountMatch.Ambiguous) str(R.string.ask_account_ambiguous, namesOf(m.ids)) else str(R.string.ask_account),
                        source,
                    )
                }
                val note = intent.note.ifBlank { text }
                val amountMinor = intent.amountMinor.takeIf { amountQuestion == null }
                val dateQuestion = when (SpokenDate.find(PhraseGuard.splitComment(text).first.lowercase(), today).issue) {
                    DateIssue.FUTURE -> str(R.string.ask_date_future)
                    DateIssue.VAGUE -> str(R.string.ask_date_vague)
                    null -> null
                }
                val choice = intent.categoryId?.let { CategoryChoice(it, CategoryGuess.Source.RULES) }
                    ?: container.categorizer.choose(note, intent.type, intent.category)
                _draft.value = Draft(
                    type = intent.type,
                    amount = amountMinor?.let { Money.plain(it) }.orEmpty(),
                    note = note,
                    categoryKey = choice.key,
                    newCategory = choice.new,
                    accountId = accountId,
                    source = source,
                    timestamp = System.currentTimeMillis() - intent.daysAgo * DAY_MS,
                    autoSource = choice.source,
                    fx = fx,
                    heard = text.trim(),
                    // Без курса поле пустое по другой причине: это объясняет карточка валюты.
                    amountQuestion = amountQuestion
                        ?.let { q -> spoken?.let { q + " " + str(R.string.ask_amount_in_som, it.code) } ?: q }
                        ?: str(R.string.ask_amount_missing).takeIf { amountMinor == null && fx == null },
                    dateQuestion = dateQuestion,
                )
                val question = listOfNotNull(_draft.value?.amountQuestion, dateQuestion).joinToString(" ")
                if (question.isNotEmpty()) say(question, source)
                else if (accountId != 0L) say(str(R.string.ans_draft_ready), source)
            }

            is VoiceIntent.Transfer -> {
                if (active.size < 2) {
                    say(str(R.string.ans_need_two_accounts), source)
                } else {
                    val from = (intent.from as? AccountMatch.Found)?.id
                    val to = (intent.to as? AccountMatch.Found)?.id
                    if (from == null || to == null) say(str(R.string.ask_transfer_accounts), source)
                    _pending.value = PendingAction.Transfer(from, to, intent.amountMinor, fx)
                }
            }

            is VoiceIntent.AdjustBalance -> when (val m = intent.account) {
                is AccountMatch.Found -> _pending.value = PendingAction.Adjust(m.id, intent.newBalanceMinor, fx)
                is AccountMatch.Ambiguous -> say(str(R.string.ask_adjust_account_ambiguous, namesOf(m.ids)), source)
                AccountMatch.NotMentioned -> say(str(R.string.ask_adjust_account), source)
            }

            is VoiceIntent.ChangeBalance -> when (val m = intent.account) {
                is AccountMatch.Found -> {
                    val item = active.first { it.account.id == m.id }
                    val delta = intent.deltaMinor
                    if (delta == null) {
                        // Без курса причину уже объяснили выше.
                        if (fx == null) say(str(R.string.ask_change_amount, accountName(item.account)), source)
                    } else {
                        // Тот же путь, что и «установи баланс»: пользователь видит итог и подтверждает.
                        _pending.value = PendingAction.Adjust(
                            m.id,
                            item.balanceMinor + delta,
                            fx,
                            reason = str(R.string.voice_change_reason, (if (delta < 0) "−" else "+") + Money.format(kotlin.math.abs(delta))),
                        )
                    }
                }
                is AccountMatch.Ambiguous -> say(str(R.string.ask_adjust_account_ambiguous, namesOf(m.ids)), source)
                AccountMatch.NotMentioned -> say(str(R.string.ask_change_account, active.joinToString(", ") { accountName(it.account) }), source)
            }

            VoiceIntent.QueryTotalBalance -> {
                val total = active.sumOf { it.balanceMinor }
                val parts = active.joinToString(", ") { "${accountName(it.account)} — ${Money.format(it.balanceMinor)}" }
                say(str(R.string.ans_total, Money.format(total), parts), source)
            }

            is VoiceIntent.QueryAccountBalance -> when (val m = intent.account) {
                is AccountMatch.Found -> {
                    val item = active.first { it.account.id == m.id }
                    say(str(R.string.ans_account, accountName(item.account), Money.format(item.balanceMinor)), source)
                }
                is AccountMatch.Ambiguous -> say(str(R.string.ask_account_ambiguous, namesOf(m.ids)), source)
                AccountMatch.NotMentioned -> say(str(R.string.ask_account), source)
            }

            is VoiceIntent.QuerySpent -> {
                val txs = repo.observeAll().first()
                val phrase = intent.categoryText
                if (phrase == null) {
                    say(str(R.string.ans_spent, periodPhrase(intent.period), Money.format(QueryEngine.spent(txs, intent.period, today, zone))), source)
                } else {
                    val names = categories.value.filter { it.type == TxType.EXPENSE }.associate { it.id to categoryName(it.id) }
                    val known = anyLanguageNames(names.keys)
                    val keys = CategoryMatcher.match(phrase, known).ifEmpty { setOfNotNull(CategoryFinder.find(phrase, known)) }.ifEmpty {
                        setOfNotNull(RuleCategorizer().categorize(phrase, TxType.EXPENSE)?.key?.takeIf { it in names })
                    }
                    if (keys.isEmpty()) {
                        say(str(R.string.ans_no_category, phrase), source)
                    } else {
                        val label = keys.joinToString(", ") { names.getValue(it) }
                        val sum = QueryEngine.spent(txs, intent.period, today, zone, keys)
                        say(str(R.string.ans_spent_cat, label, periodPhrase(intent.period), Money.format(sum)), source)
                    }
                }
            }

            is VoiceIntent.QueryTopExpenses -> {
                val top = QueryEngine.topExpenses(repo.observeAll().first(), intent.period, today, zone)
                if (top.isEmpty()) {
                    say(str(R.string.ans_none_expenses, periodPhrase(intent.period)), source)
                } else {
                    val lines = top.joinToString("\n") { tx ->
                        "• ${Money.format(tx.amountMinor)} — ${tx.note.ifBlank { categoryName(tx.categoryKey) }}"
                    }
                    say(str(R.string.ans_top, periodPhrase(intent.period), lines), source)
                }
            }

            is VoiceIntent.CompareMonths -> {
                val txs = repo.observeAll().first()
                val a = QueryEngine.monthExpense(txs, intent.first, zone)
                val b = QueryEngine.monthExpense(txs, intent.second, zone)
                val loc = speechLocale()
                val n1 = intent.first.month.getDisplayName(TextStyle.FULL_STANDALONE, loc)
                val n2 = intent.second.month.getDisplayName(TextStyle.FULL_STANDALONE, loc)
                say(
                    when {
                        a > b -> str(R.string.ans_compare_more, n1, Money.format(a), n2, Money.format(b), Money.format(a - b))
                        a < b -> str(R.string.ans_compare_less, n1, Money.format(a), n2, Money.format(b), Money.format(b - a))
                        else -> str(R.string.ans_compare_same, n1, Money.format(a), n2, Money.format(b))
                    },
                    source,
                )
            }

            VoiceIntent.QueryBudgetLeft -> {
                val items = budgetItemsOf(budgetRepo.observeAll().first(), repo.observeAll().first())
                if (items.isEmpty()) {
                    say(str(R.string.ans_budget_none), source)
                } else {
                    val left = BudgetRules.summary(items.map { it.status }).remainingMinor
                    val over = items.filter { it.status.isOver }
                    val base = str(R.string.ans_budget_left, Money.format(left))
                    say(
                        if (over.isEmpty()) base
                        else base + " " + str(R.string.ans_budget_over, over.joinToString(", ") { categoryName(it.categoryId) }),
                        source,
                    )
                }
            }
            is VoiceIntent.QueryIncome -> {
                val income = repo.observeAll().first().filter { it.type == TxType.INCOME }.map { it.copy(type = TxType.EXPENSE) }
                val sum = QueryEngine.spent(income, intent.period, today, zone)
                say(str(R.string.ans_income, periodPhrase(intent.period), Money.format(sum)), source)
            }
            is VoiceIntent.Reply -> say(intent.text, source)
            is VoiceIntent.Finance -> handleFinance(intent.request, today, zone, source)
            VoiceIntent.Unknown -> say(str(R.string.ans_unknown), source)
        }
    }

    // ---- отчёты и действия помощника ----

    /** Тема и параметры последнего вопроса. Только в памяти, сбрасывается вместе с чатом. */
    private var dialog = DialogContext()

    private val _action = MutableStateFlow<ActionProposal?>(null)
    /** Изменение, которое ждёт подтверждения пользователя. */
    val action: StateFlow<ActionProposal?> = _action.asStateFlow()

    private val _plansPage = MutableStateFlow(0)
    /** 0 — прогноз, 1 — регулярные платежи. */
    val plansPage: StateFlow<Int> = _plansPage.asStateFlow()

    fun setPlansPage(page: Int) { _plansPage.value = page }

    private fun remember(intent: VoiceIntent) {
        val request = when (intent) {
            is VoiceIntent.QuerySpent -> FinanceRequest(Topic.SPENT, intent.period, intent.categoryText)
            is VoiceIntent.QueryIncome -> FinanceRequest(Topic.INCOME, intent.period)
            is VoiceIntent.QueryTopExpenses -> FinanceRequest(Topic.TOP_CATEGORIES, intent.period)
            is VoiceIntent.QueryBudgetLeft -> FinanceRequest(Topic.BUDGETS)
            // Переход на другое дело обрывает ожидание ответа на уточнение.
            else -> null
        }
        dialog = if (request != null) dialog.remember(request) else dialog.copy(pending = null)
    }

    private suspend fun snapshot(today: LocalDate, zone: ZoneId): FinanceSnapshot {
        val balances = accountRepo.observeBalances().first().filter { !it.account.isArchived }
        return FinanceSnapshot(
            today = today,
            zone = zone,
            balanceMinor = balances.sumOf { it.balanceMinor },
            activeAccounts = balances.map { it.account.id }.toSet(),
            transactions = repo.observeAll().first(),
            adjustments = accountRepo.observeAdjustments().first(),
            budgets = budgetRepo.observeAll().first(),
            goals = goalRepo.observeProgress().first(),
            contributions = goalRepo.observeContributions().first(),
            schedules = recurringRepo.observeAll().first(),
            occurrences = recurringRepo.observeOccurrences().first(),
        )
    }

    private suspend fun handleFinance(request: FinanceRequest, today: LocalDate, zone: ZoneId, source: TxSource) {
        val previous = dialog.last
        val expenseIds = categories.value.ifEmpty { categoryRepo.observeAll().first() }
            .filter { it.type == TxType.EXPENSE }.map { it.id }
        val known = anyLanguageNames(expenseIds)
        val named = request.categoryText?.let { CategoryFinder.find(it, known) }
        // Категорию из предыдущего вопроса берём, только если речь о том же разделе или это просьба изменить.
        val inherited = previous?.takeIf { it.target == request.target || request.topic.changes || request.topic == Topic.SCENARIO }
            ?.categoryText?.let { CategoryFinder.find(it, known) }
        val category = named ?: inherited
        val texts = Texts { msg, args -> str(AssistantText.resource(msg), *args) }
        val data = snapshot(today, zone)
        val reports = FinanceReports(data, texts, ::categoryName)
        // Запоминаем найденную категорию, чтобы «а на такси?» и «а если меньше?» знали, о чём речь.
        val kept = request.copy(categoryText = named?.let { request.categoryText } ?: previous?.categoryText?.takeIf { inherited != null })

        if (request.topic == Topic.OPEN) {
            val section = request.section ?: previous?.target ?: ReportSection.OVERVIEW
            open(section, request)
            return
        }
        if (request.topic.changes) {
            val contextName = previous?.takeIf { it.target == request.target }?.name
            when (val plan = ActionPlanner.plan(request, data, reports, category, contextName)) {
                is Plan.Clarify -> {
                    dialog = dialog.copy(pending = request.takeIf { plan.ask in AssistantText.awaitsAnswer })
                    say(str(AssistantText.question(plan.ask)), source)
                }
                is Plan.Propose -> {
                    dialog = dialog.remember(kept.copy(name = plan.action.name.ifBlank { null }))
                    val tx = plan.action.oldTransaction
                    if (request.topic == Topic.EDIT_LAST_TX && tx != null) {
                        // Обычная форма операции и есть подтверждение.
                        edit(tx.copy(amountMinor = request.amountMinor ?: tx.amountMinor))
                        say(str(R.string.ans_draft_ready), source)
                    } else {
                        say(str(R.string.as_confirm_hint), source)
                        _action.value = plan.action
                    }
                }
            }
            return
        }
        val needsCategory = request.topic in setOf(Topic.AVERAGE, Topic.TREND, Topic.COMPARE, Topic.SCENARIO, Topic.BUDGETS)
        val answer = reports.answer(request, category.takeIf { needsCategory })
        dialog = dialog.remember(kept)
        say(answer.text, source, answer)
    }

    private fun open(section: ReportSection, request: FinanceRequest? = null) {
        when {
            request?.months == 3 -> setAnalyticsPeriod(AnalyticsPeriod.LAST_3_MONTHS)
            request?.period == Period.LAST_MONTH -> setAnalyticsPeriod(AnalyticsPeriod.LAST_MONTH)
            request?.period == Period.THIS_MONTH -> setAnalyticsPeriod(AnalyticsPeriod.THIS_MONTH)
            request?.period == Period.THIS_YEAR -> setAnalyticsPeriod(AnalyticsPeriod.THIS_YEAR)
        }
        if (section == ReportSection.FORECAST) setPlansPage(0)
        if (section == ReportSection.PAYMENTS) setPlansPage(1)
        viewModelScope.launch { _events.send(UiEvent.Open(section)) }
    }

    fun openSection(section: ReportSection) = open(section)

    fun dismissAction() {
        if (_saveState.value.saving) return
        clearSaveError()
        _action.value = null
    }

    /** Выполняет подтверждённое изменение через прежние репозитории. [edited] — то, что пользователь видел и поправил. */
    fun confirmAction(edited: ActionProposal) {
        if (_action.value == null) return
        commit({ execute(edited) }) { _action.value = null }
    }

    private suspend fun execute(a: ActionProposal): OpResult<*> {
        val invalid = OpResult.Err(FinanceError.INVALID_AMOUNT)
        val stale = OpResult.Err(FinanceError.STALE)
        suspend fun currentLimit() = budgetRepo.observeAll().first().firstOrNull { it.categoryId == a.categoryKey }?.limitMinor
        suspend fun unchanged() = recurringRepo.observeAll().first().any { it == a.oldSchedule }
        return when (a.topic) {
            Topic.SET_BUDGET -> when {
                currentLimit() != a.oldAmountMinor -> stale
                else -> budgetRepo.setLimit(a.categoryKey.orEmpty(), a.amountMinor ?: return invalid)
            }
            Topic.DELETE_BUDGET ->
                if (currentLimit() != a.oldAmountMinor) stale else OpResult.Ok(budgetRepo.remove(a.categoryKey.orEmpty()))
            Topic.CREATE_GOAL ->
                if (goalRepo.observeProgress().first().any { it.goal.name.equals(a.name.trim(), ignoreCase = true) }) {
                    OpResult.Err(FinanceError.DUPLICATE_NAME)
                } else goalRepo.create(a.name, a.amountMinor ?: return invalid)
            Topic.EDIT_GOAL -> goalRepo.setTarget(a.goalId, a.amountMinor ?: return invalid, a.oldAmountMinor ?: return stale)
            Topic.ADD_PAYMENT, Topic.EDIT_PAYMENT -> {
                if (a.topic == Topic.EDIT_PAYMENT && !unchanged()) return stale
                val same = recurringRepo.observeAll().first()
                    .any { it.id != a.oldSchedule?.id && it.title.equals(a.name.trim(), ignoreCase = true) && it.period == a.repeat }
                if (a.topic == Topic.ADD_PAYMENT && same) return OpResult.Err(FinanceError.DUPLICATE_NAME)
                recurringRepo.save(
                    RecurringInput(
                        a.oldSchedule?.id ?: 0, a.type, a.amountMinor ?: return invalid, a.categoryKey.orEmpty(), a.name,
                        a.accountId, a.repeat, a.date ?: return stale,
                    ),
                )
            }
            Topic.DELETE_PAYMENT -> if (!unchanged()) stale else OpResult.Ok(recurringRepo.delete(a.oldSchedule!!.id))
            Topic.CREATE_CATEGORY -> categoryRepo.create(a.name, a.type, "star", CATEGORY_COLORS.first(), namesOfType(a.type))
            Topic.DELETE_LAST_TX -> {
                val tx = a.oldTransaction ?: return stale
                if (repo.observeAll().first().none { it == tx }) return stale
                repo.delete(tx)
                _events.send(UiEvent.Deleted(tx))
                OpResult.Ok(Unit)
            }
            else -> OpResult.Err(FinanceError.STALE)
        }
    }

    private suspend fun quoteFor(foreign: ForeignAmount): FxQuote {
        // Свежие курсы ждём недолго: без сети или при медленном ответе берём сохранённые, с их датой.
        val refresh = viewModelScope.launch { runCatching { container.exchangeRates.refreshIfStale() } }
        withTimeoutOrNull(RATE_WAIT_MS) { refresh.join() }
        val rate = container.exchangeRates.rate(foreign.code)
        return FxQuote(foreign.code, foreign.amountMinor, rate?.perUnit.orEmpty(), rate?.date, rate?.source)
    }

    fun reorderAccounts(ids: List<Long>) {
        launchSafe { accountRepo.reorder(ids) }
    }

    fun newManualDraft(type: TxType = TxType.EXPENSE) {
        cancelAssistant()
        clearSaveError()
        launchSafe {
            _draft.value = Draft(
                type = type,
                categoryKey = Category.defaultFor(type).key,
                accountId = accountRepo.defaultAccountId() ?: 0,
            )
        }
    }

    fun edit(tx: TransactionEntity) {
        cancelAssistant()
        clearSaveError()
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
        val old = _draft.value ?: return
        val new = transform(old)
        _draft.value = new
        if (new.id == 0L && !new.categoryPicked && (new.note != old.note || new.type != old.type)) suggestCategory(new)
    }

    private var suggestJob: Job? = null

    /** Подбирает категорию по описанию, пока пользователь не выбрал её сам. */
    private fun suggestCategory(d: Draft) {
        suggestJob?.cancel()
        suggestJob = launchSafe {
            val choice = if (d.note.isBlank()) null else container.categorizer.choose(d.note, d.type)
            val current = _draft.value ?: return@launchSafe
            if (current.id != 0L || current.categoryPicked || current.note != d.note || current.type != d.type) return@launchSafe
            _draft.value = current.copy(
                categoryKey = choice?.key ?: Category.defaultFor(d.type).key,
                newCategory = choice?.new,
                autoSource = choice?.source,
            )
        }
    }

    fun setDraftType(type: TxType) = updateDraft {
        if (it.type == type) it
        else it.copy(
            type = type,
            categoryKey = if (categoryType(it.categoryKey) == type) it.categoryKey else Category.defaultFor(type).key,
            newCategory = null,
            categoryPicked = false,
            autoSource = null,
        )
    }

    fun dismissDraft() {
        if (_saveState.value.saving) return
        clearSaveError()
        _draft.value = null
    }

    /** Новая команда: прерываем озвучку и убираем прошлый ответ. */
    private fun resetAssistant() {
        speaker.stop()
        _reply.value = null
    }

    private val _saveState = MutableStateFlow(SaveState())
    val saveState: StateFlow<SaveState> = _saveState.asStateFlow()

    fun clearSaveError() {
        if (!_saveState.value.saving) _saveState.value = SaveState()
    }

    /**
     * Записывает операцию из формы. Пока идёт запись, повторные вызовы игнорируются.
     * [onSaved] вызывается только после успешной записи; при ошибке форма и введённое остаются.
     */
    private fun commit(write: suspend () -> OpResult<*>, onSaved: () -> Unit) {
        if (_saveState.value.saving) return
        _saveState.value = SaveState(saving = true)
        viewModelScope.launch {
            val result = try {
                write()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            if (result is OpResult.Ok) {
                _saveState.value = SaveState()
                _reply.value = null
                speaker.stop()
                addChat(fromUser = false, text = str(R.string.ans_saved))
                onSaved()
                _events.send(UiEvent.Saved)
            } else {
                _saveState.value = SaveState(error = str(saveError((result as? OpResult.Err)?.error)))
            }
        }
    }

    private fun saveError(e: FinanceError?): Int = when (e) {
        FinanceError.INVALID_AMOUNT -> R.string.err_amount
        FinanceError.SAME_ACCOUNT -> R.string.err_same_account
        FinanceError.ACCOUNT_ARCHIVED -> R.string.err_account_archived
        FinanceError.STALE -> R.string.as_err_stale
        FinanceError.DUPLICATE_NAME -> R.string.as_err_duplicate
        FinanceError.BLANK_NAME -> R.string.name_required
        else -> R.string.err_save_retry
    }

    fun confirmTransfer(fromId: Long, toId: Long, amountMinor: Long, note: String, onSaved: () -> Unit) =
        commit({ accountRepo.transfer(fromId, toId, amountMinor, note) }) {
            _pending.value = null
            onSaved()
        }

    fun confirmAdjust(accountId: Long, newBalanceMinor: Long, reason: String?, onSaved: () -> Unit) =
        commit({ accountRepo.adjustBalance(accountId, newBalanceMinor, reason) }) {
            _pending.value = null
            onSaved()
        }

    fun confirmDraft() {
        val d = _draft.value ?: return
        if (d.dateQuestion != null) return
        val minor = Money.toMinor(d.amount)?.takeIf { it > 0 } ?: return
        // Счёт никогда не подставляется молча: без выбора счёта операция не сохраняется.
        val accountId = d.accountId.takeIf { it != 0L } ?: return
        var warning: UiEvent.BudgetWarning? = null
        commit({
            // Описание только что изменили: дожидаемся подсказки категории, чтобы сохранить то, что на экране.
            suggestJob?.join()
            val chosen = _draft.value ?: d
            val new = chosen.newCategory?.takeIf { chosen.categoryKey == NEW_CATEGORY_KEY && it.name.isNotBlank() }
            suspend fun save(categoryKey: String) {
                val final = d.copy(categoryKey = categoryKey)
                // Не посчиталось предупреждение — это не повод не сохранить операцию.
                warning = runCatching { budgetWarningFor(final, minor) }.getOrNull()
                repo.save(
                    TransactionEntity(
                        id = d.id,
                        type = d.type,
                        amountMinor = minor,
                        categoryKey = categoryKey,
                        note = d.fx?.let { Fx.withTag(d.note, it.noteTag(minor)) } ?: FinanceRules.normalizeNote(d.note),
                        timestamp = d.timestamp,
                        accountId = accountId,
                        source = d.source,
                    )
                )
            }
            if (new != null) {
                categoryRepo.saveWithCategory(new, container.categoryName) { save(it) }
            } else {
                save(chosen.categoryKey.takeIf { it != NEW_CATEGORY_KEY } ?: Category.defaultFor(d.type).key)
            }
            OpResult.Ok(Unit)
        }) {
            _draft.value = null
            warning?.let { viewModelScope.launch { _events.send(it) } }
        }
    }

    /** Предупреждение, если эта операция поднимает расход категории до 80/90/100% месячного лимита. */
    private suspend fun budgetWarningFor(d: Draft, minor: Long): UiEvent.BudgetWarning? {
        if (d.type != TxType.EXPENSE) return null
        val budget = budgetRepo.observeAll().first().firstOrNull { it.categoryId == d.categoryKey } ?: return null
        val zone = ZoneId.systemDefault()
        val month = YearMonth.now()
        val others = repo.observeAll().first().filter { it.id != d.id }
        val before = BudgetRules.spentInMonth(others, d.categoryKey, month, zone)
        val txMonth = YearMonth.from(java.time.Instant.ofEpochMilli(d.timestamp).atZone(zone))
        val after = before + if (txMonth == month) minor else 0L
        val crossed = BudgetRules.crossed(
            BudgetRules.level(before, budget.limitMinor), BudgetRules.level(after, budget.limitMinor),
        ) ?: return null
        val status = BudgetRules.status(after, budget.limitMinor)
        return UiEvent.BudgetWarning(d.categoryKey, crossed, status.percent, status.isExhausted)
    }

    fun deleteDraft() {
        if (_saveState.value.saving) return
        val d = _draft.value ?: return
        val tx = transactions.value.firstOrNull { it.id == d.id } ?: return
        _draft.value = null
        delete(tx)
    }

    // ---- удаление и отмена ----

    fun delete(tx: TransactionEntity) {
        launchSafe {
            repo.delete(tx)
            _events.send(UiEvent.Deleted(tx))
        }
    }

    fun restore(tx: TransactionEntity) {
        launchSafe { repo.restore(tx) }
    }

    override fun onCleared() {
        voice.destroy()
        speaker.shutdown()
    }
}
