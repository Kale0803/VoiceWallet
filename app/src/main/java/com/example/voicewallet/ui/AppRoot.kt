package com.example.voicewallet.ui

import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.activity.compose.BackHandler
import android.Manifest
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Snackbar
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.voicewallet.R
import com.example.voicewallet.domain.DuplicateCheck
import com.example.voicewallet.domain.Money
import com.example.voicewallet.domain.ReportSection
import com.example.voicewallet.voice.VoiceRecognizer
import kotlinx.coroutines.launch

@Composable
fun AppRoot(vm: MainViewModel = viewModel(), covered: Boolean = false) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var tab by rememberSaveable { mutableIntStateOf(0) }
    var statsSection by rememberSaveable { mutableIntStateOf(0) }
    // Планшеты и широкие окна: боковая навигация и ограниченная ширина содержимого.
    val wide = LocalConfiguration.current.screenWidthDp >= 600
    val tabs = listOf(
        TabItem(Icons.Rounded.Home, R.string.tab_home, 0),
        TabItem(Icons.Rounded.History, R.string.tab_history, 1),
        TabItem(Icons.Rounded.PieChart, R.string.tab_stats, 2),
        TabItem(Icons.Rounded.AccountBalanceWallet, R.string.tab_accounts, 3),
        TabItem(Icons.Rounded.Settings, R.string.tab_settings, 4),
    )
    // Перевод: null — диалог закрыт; иначе предвыбранный счёт-отправитель (внутри — id или null).
    var transferFrom by remember { mutableStateOf<Long?>(null) }
    var showTransfer by remember { mutableStateOf(false) }
    var showAssistant by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    var showSecretRoom by rememberSaveable { mutableStateOf(false) }
    // Страница 0 — «Домой», страница 1 — достижения; она слева от главной, на неё переходят свайпом вправо или кнопкой в шапке.
    val homePager = rememberPagerState(initialPage = 0) { 2 }
    val onAchievementsPage = homePager.currentPage == 1 || homePager.targetPage == 1
    // Уход со вкладки «Домой» и возврат на неё всегда показывает саму главную, а не оставшиеся достижения.
    LaunchedEffect(tab) { if (tab == 0 && homePager.currentPage != 0) homePager.scrollToPage(0) }
    val viewingReport = tab == 2 && statsSection == 1 && !covered
    LaunchedEffect(viewingReport) { if (viewingReport) vm.recordReportViewed() }

    val draft by vm.draft.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val catalog = remember(categories) { CategoryCatalog(categories) }
    val processing by vm.processing.collectAsStateWithLifecycle()
    val voiceState by vm.voice.state.collectAsStateWithLifecycle()
    val reply by vm.reply.collectAsStateWithLifecycle()
    val pending by vm.pending.collectAsStateWithLifecycle()
    val action by vm.action.collectAsStateWithLifecycle()
    val saveState by vm.saveState.collectAsStateWithLifecycle()
    val savedMsg = stringResource(R.string.ans_saved)

    // Пока открыт помощник, snackbar не виден под ним: сообщение пишется в диалог.
    fun voiceProblem(message: String) {
        if (showAssistant) vm.assistantNotice(message) else scope.launch { snackbar.showSnackbar(message) }
    }

    val deletedMsg = stringResource(R.string.deleted)
    val undoLabel = stringResource(R.string.undo)
    val deniedMsg = stringResource(R.string.mic_permission_denied)
    val unavailableMsg = stringResource(R.string.voice_unavailable)

    val listening = voiceState is VoiceRecognizer.State.Listening ||
        voiceState is VoiceRecognizer.State.Partial
    val busy = listening || processing

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) vm.startListening() else voiceProblem(deniedMsg)
    }

    fun onMicClick() {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        if (!vm.voice.isAvailable()) {
            voiceProblem(unavailableMsg)
            return
        }
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) vm.startListening() else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    fun openAssistant() {
        showAssistant = true
        onMicClick()
    }

    val coins by vm.coinQueue.collectAsStateWithLifecycle()

    BackHandler(enabled = tab != 0) { tab = 0 }
    BackHandler(enabled = tab == 0 && homePager.currentPage != 0) { scope.launch { homePager.animateScrollToPage(0) } }

    // «Операция удалена · Отменить»
    LaunchedEffect(Unit) {
        vm.events.collect { event ->
            when (event) {
                UiEvent.Saved -> {
                    // Операция в БД: возвращаем пользователя туда, откуда он открыл помощника.
                    if (showAssistant) {
                        showAssistant = false
                        vm.voice.stop()
                    }
                    scope.launch {
                        snackbar.currentSnackbarData?.dismiss()
                        snackbar.showSnackbar(savedMsg)
                    }
                }
                is UiEvent.Deleted -> scope.launch {
                    snackbar.currentSnackbarData?.dismiss()
                    val result = snackbar.showSnackbar(
                        message = deletedMsg,
                        actionLabel = undoLabel,
                        duration = SnackbarDuration.Short,
                    )
                    if (result == SnackbarResult.ActionPerformed) vm.restore(event.tx)
                }
                UiEvent.Failure -> scope.launch {
                    snackbar.currentSnackbarData?.dismiss()
                    snackbar.showSnackbar(context.getString(R.string.err_generic))
                }
                is UiEvent.Open -> {
                    showAssistant = false
                    vm.abandonAssistant()
                    statsSection = when (event.section) {
                        ReportSection.OVERVIEW -> 0
                        ReportSection.ANALYTICS -> 1
                        ReportSection.BUDGETS -> 2
                        ReportSection.GOALS -> 3
                        ReportSection.FORECAST, ReportSection.PAYMENTS -> 4
                    }
                    tab = 2
                }
                is UiEvent.Notice -> scope.launch {
                    snackbar.currentSnackbarData?.dismiss()
                    snackbar.showSnackbar(event.text, duration = SnackbarDuration.Long)
                }
                is UiEvent.BudgetWarning -> scope.launch {
                    val name = vm.categoryName(event.categoryId)
                    snackbar.currentSnackbarData?.dismiss()
                    snackbar.showSnackbar(
                        context.getString(
                            when {
                                event.exhausted -> R.string.budget_full_warn
                                event.level == com.example.voicewallet.domain.BudgetLevel.OVER -> R.string.budget_over_warn
                                else -> R.string.budget_warn
                            },
                            name, event.percent,
                        ),
                        duration = SnackbarDuration.Long,
                    )
                }
            }
        }
    }

    // Ошибки распознавания речи
    LaunchedEffect(voiceState) {
        val s = voiceState
        if (s is VoiceRecognizer.State.Error) {
            val msg = context.getString(speechErrorMessage(s.code), s.code)
            vm.voice.stop()
            voiceProblem(msg)
        }
    }

    DisposableEffect(Unit) { onDispose { vm.voice.stop() } }
    // Приложение свернули или выключили экран: микрофон не должен слушать в фоне.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.voice.stop() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshToday(); vm.checkNoodleBudgets() }

    val accountList by vm.accounts.collectAsStateWithLifecycle()
    val accountNames = accountList.associate { it.account.id to it.account.displayName() }
    val noodleEnabled by vm.noodle.enabled.collectAsStateWithLifecycle()
    CompositionLocalProvider(
        LocalCategories provides catalog,
        LocalAccountNames provides accountNames,
        LocalNoodleEnabled provides noodleEnabled,
    ) {
        Scaffold(
            // Под комнатой экран не должен читаться диктором.
            modifier = if (showSecretRoom) Modifier.clearAndSetSemantics {} else Modifier,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = {
                SnackbarHost(snackbar) { data ->
                    Snackbar(
                        data,
                        shape = RoundedCornerShape(18.dp),
                        containerColor = MaterialTheme.colorScheme.inverseSurface,
                        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                        actionColor = MaterialTheme.colorScheme.inversePrimary,
                    )
                }
            },
            bottomBar = {
                // Настройки на телефоне открываются значком на главной: в панели четыре раздела и микрофон.
                if (!wide) AppNavBar(tabs.filter { it.index != 4 }, selected = tab, onSelect = { tab = it }, onMic = ::openAssistant)
            },
        ) { padding ->
            Box(Modifier.fillMaxSize()) {
            if (wide) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.align(Alignment.TopStart).padding(top = padding.calculateTopPadding()),
                ) {
                    MicButton(::openAssistant)
                    Spacer(Modifier.height(8.dp))
                    tabs.forEach { (icon, label, index) ->
                        NavigationRailItem(
                            selected = tab == index,
                            onClick = { tab = index },
                            icon = { Icon(icon, contentDescription = null) },
                            label = { Text(stringResource(label), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium) },
                        )
                    }
                }
            }
            // Ширина NavigationRail по умолчанию — 80dp.
            Box(Modifier.fillMaxSize().padding(start = if (wide) 80.dp else 0.dp), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.widthIn(max = 840.dp).fillMaxHeight()) {
                AnimatedContent(
                    targetState = tab,
                    modifier = Modifier.fillMaxSize(),
                    transitionSpec = {
                        (fadeIn(tween(220, delayMillis = 60)) + slideInVertically(tween(280)) { it / 40 }) togetherWith
                            fadeOut(tween(90))
                    },
                    label = "tab",
                ) { current ->
                    when (current) {
                        0 -> {
                            val achievements by vm.achievements.collectAsStateWithLifecycle()
                            Box(Modifier.fillMaxSize()) {
                                // reverseLayout: страница 1 лежит слева, поэтому открывается свайпом вправо.
                        HorizontalPager(state = homePager, modifier = Modifier.fillMaxSize(), reverseLayout = true) { page ->
                                    when (page) {
                                        0 -> HomeScreen(
                                            vm = vm,
                                            padding = padding,
                                            achievements = achievements,
                                            onOpenHistory = { tab = 1 },
                                            onOpenAccounts = { tab = 3 },
                                            onTransfer = { transferFrom = null; showTransfer = true },
                                            onOpenSettings = { tab = 4 },
                                            onOpenBudgets = { statsSection = 2; tab = 2 },
                                            onOpenPlans = { statsSection = 4; tab = 2 },
                                            onOpenAchievements = { scope.launch { homePager.animateScrollToPage(1) } },
                                        )
                                        else -> AchievementsScreen(achievements, padding)
                                    }
                                }
                                HomePageDots(
                                    page = homePager.currentPage,
                                    modifier = Modifier.align(Alignment.TopCenter).padding(top = padding.calculateTopPadding() + 1.dp),
                                )
                            }
                        }
                        1 -> HistoryScreen(vm, padding)
                        2 -> StatsScreen(vm, padding, statsSection, onSection = { statsSection = it })
                        3 -> AccountsScreen(vm, padding, onTransfer = { from -> transferFrom = from; showTransfer = true })
                        else -> SettingsScreen(
                            vm, padding,
                            onSecretRoom = { showSecretRoom = true },
                            onBack = { tab = 0 },
                        )
                    }
                }

                AnimatedVisibility(
                    visible = tab == 0 && !onAchievementsPage && !busy && reply != null && !showAssistant,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(start = 16.dp, end = 16.dp, bottom = padding.calculateBottomPadding() + 16.dp),
                    enter = slideInVertically { it } + fadeIn(),
                    exit = slideOutVertically { it } + fadeOut(),
                ) {
                    ReplyCard(text = reply?.text.orEmpty(), onDismiss = vm::dismissReply)
                }

                AnimatedVisibility(
                    visible = tab == 0 && !onAchievementsPage && busy && !showAssistant,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(start = 16.dp, end = 16.dp, bottom = padding.calculateBottomPadding() + 16.dp),
                    enter = slideInVertically { it } + fadeIn(),
                    exit = slideOutVertically { it } + fadeOut(),
                ) {
                    VoicePanel(
                        partial = (voiceState as? VoiceRecognizer.State.Partial)?.text,
                        processing = processing,
                        onStop = vm::stopListening,
                    )
                }

                // Не поверх заставки, форм, диалогов и записи голоса: реакция ждёт, пока они закроются.
                NoodleReactionHost(
                    noodle = vm.noodle,
                    blocked = coins.isNotEmpty() || covered || showSecretRoom || onAchievementsPage || busy || showAssistant || showTransfer || pending != null || action != null || draft != null,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp),
                )
            }
            }
            }
        }

        if (showSecretRoom) {
            val openedAt by vm.secretRoomOpenedAt.collectAsStateWithLifecycle()
            val noodleAnimations by vm.noodle.animations.collectAsStateWithLifecycle()
            LaunchedEffect(Unit) { vm.unlockSecretRoom() }
            SecretRoomScreen(openedAt, noodleEnabled, noodleAnimations, onBack = { showSecretRoom = false })
        }

        if (showAssistant) {
            AssistantSheet(
                vm = vm,
                listening = listening,
                partial = (voiceState as? VoiceRecognizer.State.Partial)?.text,
                processing = processing,
                onMic = ::onMicClick,
                onStop = vm::stopListening,
                // Закрытие отменяет запись: поздний результат не должен открыть форму.
                onDismiss = { showAssistant = false; vm.abandonAssistant() },
            )
        }

        // Монета — только над главной и когда ничего не открыто; иначе ждёт своей очереди.
        val coin = coins.firstOrNull()
        if (coin != null && tab == 0 && !onAchievementsPage && !covered && !showSecretRoom &&
            !busy && !showAssistant && !showTransfer && pending == null && action == null && draft == null
        ) {
            key(coin) { CoinTossOverlay(coin, onDismiss = vm::dismissCoin) }
        }

        val activeAccounts = accounts.filter { !it.account.isArchived }
        if (showTransfer && activeAccounts.size >= 2) {
            TransferDialog(
                accounts = activeAccounts,
                preselectedFromId = transferFrom,
                saveState = saveState,
                onDismiss = { if (!saveState.saving) { vm.clearSaveError(); showTransfer = false } },
                onConfirm = { from, to, amount, note ->
                    vm.confirmTransfer(from, to, amount, note) { showTransfer = false }
                },
            )
        }

        // Голосовые переводы и корректировки: помощник ничего не выполняет сам, только открывает диалог.
        when (val p = pending) {
            is PendingAction.Transfer -> if (activeAccounts.size >= 2) {
                TransferDialog(
                    accounts = activeAccounts,
                    preselectedFromId = p.fromId,
                    preselectedToId = p.toId,
                    initialAmountMinor = p.amountMinor,
                    initialFx = p.fx,
                    requireExplicit = true,
                    saveState = saveState,
                    onDismiss = vm::clearPending,
                    onConfirm = { from, to, amount, note -> vm.confirmTransfer(from, to, amount, note) {} },
                )
            }
            is PendingAction.Adjust -> activeAccounts.firstOrNull { it.account.id == p.accountId }?.let { item ->
                AdjustBalanceDialog(
                    item = item,
                    initialNewBalanceMinor = p.newBalanceMinor,
                    initialFx = p.fx,
                    initialReason = p.reason,
                    saveState = saveState,
                    onDismiss = vm::clearPending,
                    onConfirm = { newBalance, reason -> vm.confirmAdjust(item.account.id, newBalance, reason) {} },
                )
            }
            null -> Unit
        }

        // Изменения из помощника: только после подтверждения в этой форме.
        action?.let { a ->
            key(a) {
                AssistantActionForm(a, activeAccounts, saveState, onDismiss = vm::dismissAction, onConfirm = vm::confirmAction)
            }
        }

        draft?.let { d ->
            val transactions by vm.transactions.collectAsStateWithLifecycle()
            val amount = Money.toMinor(d.amount)
            DraftSheet(
                repeat = d.id == 0L && amount != null &&
                    DuplicateCheck.isRepeat(transactions, d.type, amount, d.accountId, d.timestamp),
                draft = d,
                accounts = accounts,
                onChange = vm::updateDraft,
                onTypeChange = vm::setDraftType,
                onSave = vm::confirmDraft,
                onCancel = vm::dismissDraft,
                onDelete = if (d.id != 0L) vm::deleteDraft else null,
                saveState = saveState,
            )
        }
    }
}

/** Две точки над главной страницей: ненавязчивый намёк, что рядом есть страница достижений. */
@Composable
private fun HomePageDots(page: Int, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        repeat(2) { i ->
            val active = i == 1 - page // левая точка — достижения, правая — «Домой»
            val width by animateDpAsState(if (active) 16.dp else 6.dp, label = "dotWidth")
            val color by animateColorAsState(if (active) cs.primary else cs.outlineVariant, label = "dotColor")
            Box(Modifier.height(6.dp).width(width).clip(CircleShape).background(color))
        }
    }
}

private data class TabItem(val icon: ImageVector, val label: Int, val index: Int)

/** Плавающая нижняя панель: значок в «таблетке» и подпись, содержимое уходит под неё с растворением. */
@Composable
private fun AppNavBar(tabs: List<TabItem>, selected: Int, onSelect: (Int) -> Unit, onMic: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Box(
        Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(cs.background.copy(alpha = 0f), cs.background)))
            .navigationBarsPadding()
            .padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 8.dp),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .appCard(RoundedCornerShape(28.dp))
                .padding(horizontal = 4.dp, vertical = 6.dp)
                .selectableGroup(),
        ) {
            tabs.forEachIndexed { i, item ->
                if (i == tabs.size / 2) {
                    Box(Modifier.weight(1f).align(Alignment.CenterVertically), contentAlignment = Alignment.Center) { MicButton(onMic) }
                }
                NavItem(item, selected == item.index) { onSelect(item.index) }
            }
        }
    }
}

@Composable
private fun RowScope.NavItem(item: TabItem, selected: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val indication = LocalIndication.current
    val pill by animateColorAsState(if (selected) cs.primaryContainer else Color.Transparent, label = "navPill")
    val tint by animateColorAsState(if (selected) cs.primary else cs.onSurfaceVariant, label = "navTint")
    val pillWidth by animateDpAsState(if (selected) 56.dp else 40.dp, label = "navWidth")
    Column(
        Modifier
            .weight(1f)
            .pressScale(source, 0.92f)
            .clip(RoundedCornerShape(20.dp))
            .selectable(selected = selected, interactionSource = source, indication = indication, role = Role.Tab, onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.width(pillWidth).height(30.dp).clip(CircleShape).background(pill), contentAlignment = Alignment.Center) {
            Icon(item.icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(3.dp))
        Text(
            stringResource(item.label),
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Главное действие приложения: сказать операцию голосом. Ничего не перекрывает: живёт в панели навигации. */
@Composable
private fun MicButton(onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val indication = LocalIndication.current
    Box(
        Modifier
            .pressScale(source, 0.9f)
            .size(52.dp)
            .clip(CircleShape)
            .background(Brush.linearGradient(appColors.accent))
            .clickable(source, indication, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.Mic, contentDescription = stringResource(R.string.voice_input), tint = Color.White, modifier = Modifier.size(26.dp))
    }
}

/** Всплывающая панель над кнопкой: ответ помощника или идущая запись. */
@Composable
private fun FloatingPanel(content: @Composable RowScope.() -> Unit) {
    val shape = RoundedCornerShape(26.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .shadow(20.dp, shape, ambientColor = Color(0x661B1C3A), spotColor = Color(0x661B1C3A))
            .appCard(shape)
            .padding(start = 18.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
private fun ReplyCard(text: String, onDismiss: () -> Unit) {
    FloatingPanel {
        Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        IconButton(onClick = onDismiss) {
            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.close))
        }
    }
}

@Composable
private fun VoicePanel(partial: String?, processing: Boolean, onStop: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    FloatingPanel {
        PulsingMic(active = !processing)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(if (processing) R.string.processing else R.string.listening),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                partial ?: stringResource(R.string.say_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(12.dp))
        if (processing) {
            CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
            Spacer(Modifier.width(8.dp))
        } else {
            FilledTonalIconButton(onClick = onStop) {
                Icon(Icons.Rounded.Stop, contentDescription = stringResource(R.string.stop))
            }
        }
    }
}

@Composable
private fun PulsingMic(active: Boolean) {
    val primary = MaterialTheme.colorScheme.primary
    val transition = rememberInfiniteTransition(label = "pulse")
    val scale = transition.animateFloat(
        initialValue = 1f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(tween(1200, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "pulseScale",
    )
    val alpha = transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(1200, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "pulseAlpha",
    )

    Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
        if (active) {
            Box(
                Modifier
                    .size(44.dp)
                    .graphicsLayer { scaleX = scale.value; scaleY = scale.value; this.alpha = alpha.value }
                    .background(primary, CircleShape),
            )
        }
        Box(
            Modifier
                .size(44.dp)
                .background(primary, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.Mic,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
            )
        }
    }
}
