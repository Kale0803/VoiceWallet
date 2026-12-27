package com.example.voicewallet.ui

import kotlinx.coroutines.delay
import android.os.SystemClock
import com.example.voicewallet.domain.SecretTapCounter
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Pets
import com.example.voicewallet.domain.NoodleMood
import com.example.voicewallet.voice.checkLanguageSupport
import com.example.voicewallet.voice.VoiceLang
import com.example.voicewallet.voice.LanguageSupport
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.IconButton
import androidx.compose.foundation.layout.heightIn
import android.app.Activity
import androidx.compose.ui.platform.LocalContext
import com.example.voicewallet.data.AppLanguage
import com.example.voicewallet.data.ThemeMode
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.voicewallet.BuildConfig
import com.example.voicewallet.R
import com.example.voicewallet.domain.AchievementCatalog
import com.example.voicewallet.security.AutoLockOption
import com.example.voicewallet.security.BiometricAvailability
import com.example.voicewallet.security.BiometricSupport
import com.example.voicewallet.security.PinHasher

@Composable
fun SettingsScreen(vm: MainViewModel, padding: PaddingValues, onSecretRoom: () -> Unit, onAchievements: () -> Unit, onBack: () -> Unit) {
    val lang by vm.lang.collectAsStateWithLifecycle()
    val voiceReplies by vm.voiceReplies.collectAsStateWithLifecycle()
    val cs = MaterialTheme.colorScheme
    var showCategories by remember { mutableStateOf(false) }
    if (showCategories) CategoriesSheet(vm, onDismiss = { showCategories = false })

    // Системные окна выбора файла: разрешения на память не нужны, файл выбирает сам пользователь.
    val stamp = java.time.LocalDate.now().toString()
    val backupSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.exportBackup(uri)
    }
    val csvSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) vm.exportCsv(uri)
    }
    val restorePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.prepareRestore(uri)
    }
    val restorePrompt by vm.restorePrompt.collectAsStateWithLifecycle()
    restorePrompt?.let { prompt ->
        val date = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT)
            .format(java.util.Date(prompt.summary.exportedAt))
        AlertDialog(
            onDismissRequest = vm::cancelRestore,
            title = { Text(stringResource(R.string.restore_confirm_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.restore_confirm_body,
                        date, prompt.summary.accounts, prompt.summary.transactions, prompt.summary.transfers,
                    ),
                )
            },
            confirmButton = { TextButton(onClick = vm::confirmRestore) { Text(stringResource(R.string.restore_confirm_yes), color = cs.error) } },
            dismissButton = { TextButton(onClick = vm::cancelRestore) { Text(stringResource(R.string.cancel)) } },
        )
    }

    // Счётчик живёт вместе с экраном: уход из настроек сбрасывает серию.
    val secretTaps = remember { SecretTapCounter() }
    var secretHint by remember { mutableStateOf<Pair<Int, Long>?>(null) } // сколько осталось и когда нажали
    LaunchedEffect(secretHint) {
        if (secretHint != null) {
            delay(1_500)
            secretHint = null
        }
    }

    Box(Modifier.fillMaxSize()) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 24.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.back))
            }
            ScreenHeader(stringResource(R.string.settings_title), modifier = Modifier.padding(start = 4.dp))
        }

        SectionLabel(stringResource(R.string.section_appearance))
        SettingsCard {
            // Язык и тема меняются пересозданием экрана: приложение не перезапускается, ViewModel и вкладка остаются.
            val activity = LocalContext.current as? Activity
            val appLanguage by vm.appLanguage.collectAsStateWithLifecycle()
            val themeMode by vm.themeMode.collectAsStateWithLifecycle()
            ChoiceRow(stringResource(R.string.app_language)) {
                // Две равные колонки: ровно на любой ширине и при длинных подписях.
                AppLanguage.entries.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { l ->
                            val label = when (l) {
                                AppLanguage.SYSTEM -> stringResource(R.string.option_system)
                                AppLanguage.RU -> "Русский"
                                AppLanguage.EN -> "English"
                                AppLanguage.KY -> "Кыргызча"
                            }
                            Pill(label, selected = l == appLanguage, modifier = Modifier.weight(1f), onClick = {
                                if (l != appLanguage) { vm.setAppLanguage(l); activity?.recreate() }
                            })
                        }
                    }
                }
            }
            RowDivider()
            ChoiceRow(stringResource(R.string.theme)) {
                val labels = ThemeMode.entries.map { m ->
                    stringResource(
                        when (m) {
                            ThemeMode.SYSTEM -> R.string.theme_system
                            ThemeMode.LIGHT -> R.string.theme_light
                            ThemeMode.DARK -> R.string.theme_dark
                        },
                    )
                }
                SegmentedControl(labels, selected = themeMode.ordinal, onSelect = { i ->
                    val m = ThemeMode.entries[i]
                    if (m != themeMode) { vm.setThemeMode(m); activity?.recreate() }
                })
            }
        }

        SecuritySettingsSection(vm)

        SectionLabel(stringResource(R.string.section_voice_ai))
        SettingsCard {
            ChoiceRow(stringResource(R.string.voice_language)) { LangPill(lang, vm::setLang) }
            if (lang == VoiceLang.KY) KyrgyzSupportNote()
            RowDivider()
            SettingRow(
                stringResource(R.string.voice_replies),
                icon = Icons.AutoMirrored.Rounded.VolumeUp,
                subtitle = stringResource(R.string.voice_replies_desc),
            ) { Switch(checked = voiceReplies, onCheckedChange = vm::setVoiceReplies) }
            RowDivider()
            val aiEnabled by vm.aiEnabled.collectAsStateWithLifecycle()
            SettingRow(
                stringResource(R.string.ai_status),
                icon = Icons.Rounded.AutoAwesome,
                subtitle = stringResource(
                    when {
                        !vm.aiConfigured -> R.string.ai_off
                        aiEnabled -> R.string.ai_privacy_on
                        else -> R.string.ai_user_off
                    },
                ),
            ) {
                if (vm.aiConfigured) Switch(checked = aiEnabled, onCheckedChange = vm::setAiEnabled)
            }
        }

        SectionLabel(stringResource(R.string.section_finance))
        SettingsCard {
            SettingRow(
                stringResource(R.string.categories_title),
                icon = Icons.Rounded.Sell,
                chevron = true,
                onClick = { showCategories = true },
            ) { Text(stringResource(R.string.edit_category), color = cs.primary) }
            RowDivider()
            SettingRow(stringResource(R.string.currency), icon = Icons.Rounded.AccountBalanceWallet) {
                Text(stringResource(R.string.currency_value), color = cs.onSurfaceVariant)
            }
        }

        SectionLabel(stringResource(R.string.section_data))
        SettingsCard {
            SettingRow(
                stringResource(R.string.backup_title),
                icon = Icons.Rounded.Backup,
                subtitle = stringResource(R.string.backup_desc),
                chevron = true,
                onClick = { backupSaver.launch("voicewallet-backup-$stamp.json") },
            ) {}
            RowDivider()
            SettingRow(
                stringResource(R.string.restore_title),
                icon = Icons.Rounded.Restore,
                subtitle = stringResource(R.string.restore_desc),
                chevron = true,
                onClick = { restorePicker.launch(arrayOf("*/*")) },
            ) {}
            RowDivider()
            SettingRow(
                stringResource(R.string.csv_title),
                icon = Icons.Rounded.TableChart,
                subtitle = stringResource(R.string.csv_desc),
                chevron = true,
                onClick = { csvSaver.launch("voicewallet-operations-$stamp.csv") },
            ) {}
        }

        SettingsCard {
            val achievements by vm.achievements.collectAsStateWithLifecycle()
            SettingRow(
                stringResource(R.string.ach_screen_title),
                icon = Icons.Rounded.EmojiEvents,
                subtitle = stringResource(R.string.ach_progress_counter, achievements.count { it.isUnlocked }, AchievementCatalog.ALL.size),
                chevron = true,
                onClick = onAchievements,
            ) {}
        }

        SectionLabel(stringResource(R.string.noodle_name))
        SettingsCard {
            val noodleOn by vm.noodle.enabled.collectAsStateWithLifecycle()
            val noodleAnimations by vm.noodle.animations.collectAsStateWithLifecycle()
            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                // Выключенный Noodle спит.
                NoodleImage(if (noodleOn) NoodleMood.NEUTRAL else NoodleMood.SLEEP, size = 96.dp)
                Spacer(Modifier.width(14.dp))
                Text(stringResource(R.string.noodle_about), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            }
            RowDivider()
            SettingRow(
                stringResource(R.string.noodle_show),
                icon = Icons.Rounded.Pets,
                subtitle = stringResource(R.string.noodle_show_desc),
            ) { Switch(checked = noodleOn, onCheckedChange = vm.noodle::setEnabled) }
            RowDivider()
            SettingRow(
                stringResource(R.string.noodle_animations),
                icon = Icons.Rounded.Animation,
                subtitle = stringResource(R.string.noodle_animations_desc),
            ) { Switch(checked = noodleAnimations, enabled = noodleOn, onCheckedChange = vm.noodle::setAnimations) }
        }

        SectionLabel(stringResource(R.string.section_about))
        SettingsCard {
            SettingRow(
                stringResource(R.string.version),
                icon = Icons.Rounded.Info,
                onClick = {
                    val now = SystemClock.elapsedRealtime()
                    when (val result = secretTaps.tap(now)) {
                        is SecretTapCounter.Result.Hint -> secretHint = result.left to now
                        SecretTapCounter.Result.Open -> {
                            secretHint = null
                            onSecretRoom()
                        }
                        SecretTapCounter.Result.Nothing -> Unit
                    }
                },
            ) {
                Text("${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", color = cs.onSurfaceVariant)
            }
            val uri = LocalUriHandler.current
            SettingRow(
                stringResource(R.string.fx_sources),
                icon = Icons.Rounded.CurrencyExchange,
                subtitle = stringResource(R.string.fx_sources_desc),
                chevron = true,
                onClick = { runCatching { uri.openUri("https://www.exchangerate-api.com") } },
            ) {}
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp), verticalAlignment = Alignment.Top) {
            Icon(Icons.Rounded.Shield, null, tint = cs.onSurfaceVariant, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Text(
                stringResource(R.string.offline_note) + "\n" + stringResource(R.string.manual_note),
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
            )
        }
    }
    // Подсказка сверху, чтобы не закрывать строку версии внизу списка.
    secretHint?.let { (left, _) ->
        SecretHint(left, Modifier.align(Alignment.TopCenter).padding(top = padding.calculateTopPadding() + 8.dp))
    }
    }
}

@Composable
private fun ChoiceRow(label: String, choices: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = MaterialTheme.typography.titleMedium)
        choices()
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 6.dp, top = 8.dp),
    )
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().appCard(CardShape).clip(CardShape)) { content() }
}

/** Разделитель начинается там же, где текст строки: значки образуют отдельную колонку. */
@Composable
private fun RowDivider() {
    HorizontalDivider(modifier = Modifier.padding(start = 66.dp), color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun SettingRow(
    label: String,
    icon: ImageVector? = null,
    subtitle: String? = null,
    chevron: Boolean = false,
    onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 64.dp)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            IconBadge(icon, cs.primary, size = 38.dp)
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(label, style = MaterialTheme.typography.titleMedium)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
        }
        trailing()
        if (chevron) Icon(Icons.Rounded.ChevronRight, null, tint = cs.onSurfaceVariant)
    }
}

/**
 * Раздел «Безопасность»: биометрия, PIN, автоблокировка, скрытие в недавних, скрытие баланса.
 * Ничего не включено по умолчанию — старые настройки и поведение не меняются, пока пользователь сам
 * не зайдёт сюда. Защищает только экран входа и не отправляет ничего из данных наружу.
 */
@Composable
private fun SecuritySettingsSection(vm: MainViewModel) {
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current
    val biometricEnabled by vm.biometricEnabled.collectAsStateWithLifecycle()
    val hasPin by vm.hasPin.collectAsStateWithLifecycle()
    val autoLockOption by vm.autoLockOption.collectAsStateWithLifecycle()
    val hideInRecents by vm.hideInRecents.collectAsStateWithLifecycle()
    val hideBalances by vm.hideBalances.collectAsStateWithLifecycle()
    // Проверяется заново при каждом входе на экран: пользователь мог включить/выключить биометрию в системе.
    val availability = remember { BiometricSupport.availability(context) }
    val biometricReady = availability == BiometricAvailability.READY

    var showPinSetup by remember { mutableStateOf(false) }
    var showPinRemove by remember { mutableStateOf(false) }
    var showAutoLock by remember { mutableStateOf(false) }

    if (showPinSetup) PinSetupDialog(vm, isChange = hasPin, onDismiss = { showPinSetup = false })
    if (showPinRemove) PinRemoveConfirmDialog(vm, onDismiss = { showPinRemove = false })
    if (showAutoLock) {
        AutoLockDialog(selected = autoLockOption, onSelect = vm::setAutoLockOption, onDismiss = { showAutoLock = false })
    }

    SectionLabel(stringResource(R.string.section_security))
    SettingsCard {
        SettingRow(
            stringResource(R.string.security_biometric),
            icon = Icons.Rounded.Fingerprint,
            subtitle = stringResource(
                when {
                    !biometricReady -> R.string.security_biometric_unavailable
                    !hasPin -> R.string.security_need_pin
                    else -> R.string.security_biometric_desc
                },
            ),
        ) {
            Switch(checked = biometricEnabled && biometricReady, enabled = biometricReady && hasPin, onCheckedChange = vm::setBiometricEnabled)
        }
        RowDivider()
        SettingRow(
            stringResource(R.string.security_pin),
            icon = Icons.Rounded.Dialpad,
            subtitle = stringResource(
                when {
                    !vm.canUsePin -> R.string.security_pin_unavailable
                    hasPin -> R.string.security_pin_status_set
                    else -> R.string.security_pin_status_none
                },
            ),
            chevron = vm.canUsePin,
            onClick = if (vm.canUsePin) ({ showPinSetup = true }) else null,
        ) {
            if (hasPin) {
                TextButton(onClick = { showPinRemove = true }) {
                    Text(stringResource(R.string.security_pin_remove_action), color = cs.error)
                }
            }
        }
        RowDivider()
        SettingRow(
            stringResource(R.string.security_autolock),
            icon = Icons.Rounded.Timer,
            subtitle = if (hasPin) autoLockLabel(autoLockOption) else stringResource(R.string.security_need_pin),
            chevron = hasPin,
            onClick = if (hasPin) ({ showAutoLock = true }) else null,
        ) {}
        RowDivider()
        SettingRow(
            stringResource(R.string.security_hide_recents),
            icon = Icons.Rounded.Apps,
            subtitle = stringResource(R.string.security_hide_recents_desc),
        ) {
            Switch(checked = hideInRecents, onCheckedChange = vm::setHideInRecents)
        }
        RowDivider()
        SettingRow(
            stringResource(R.string.security_hide_balances),
            icon = Icons.Rounded.VisibilityOff,
            subtitle = stringResource(R.string.security_hide_balances_desc),
        ) {
            Switch(checked = hideBalances, onCheckedChange = vm::setHideBalances)
        }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.Top) {
        Icon(Icons.Rounded.Shield, null, tint = cs.onSurfaceVariant, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(stringResource(R.string.security_note), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
    }
}

@Composable
private fun autoLockLabel(option: AutoLockOption): String = stringResource(
    when (option) {
        AutoLockOption.IMMEDIATELY -> R.string.security_autolock_immediately
        AutoLockOption.MIN_1 -> R.string.security_autolock_1m
        AutoLockOption.MIN_5 -> R.string.security_autolock_5m
        AutoLockOption.MIN_15 -> R.string.security_autolock_15m
        AutoLockOption.NEVER -> R.string.security_autolock_never
    },
)

@Composable
private fun AutoLockDialog(selected: AutoLockOption, onSelect: (AutoLockOption) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.security_autolock)) },
        text = {
            Column {
                AutoLockOption.entries.forEach { option ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(option); onDismiss() }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = option == selected, onClick = { onSelect(option); onDismiss() })
                        Spacer(Modifier.width(8.dp))
                        Text(autoLockLabel(option))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
}

/** Новый PIN: цифры вводятся дважды (не вслепую, без подтверждающего поля ввода). */
@Composable
private fun PinSetupDialog(vm: MainViewModel, isChange: Boolean, onDismiss: () -> Unit) {
    var confirmStep by remember { mutableStateOf(false) }
    var firstPin by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    val tooShort = stringResource(R.string.pin_too_short)
    val mismatch = stringResource(R.string.pin_mismatch)
    val saveFailed = stringResource(R.string.pin_save_failed)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (isChange) R.string.pin_change_title else R.string.pin_set_title)) },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
            ) {
                Text(
                    stringResource(if (!confirmStep) R.string.pin_enter_new else R.string.pin_confirm_new),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(12.dp))
                PinDots(filled = pin.length)
                if (error != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(error.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(16.dp))
                PinPad(
                    canConfirm = pin.length >= 4,
                    onDigit = { d -> if (pin.length < 8) { pin += d; error = null } },
                    onBackspace = { if (pin.isNotEmpty()) pin = pin.dropLast(1) },
                    onConfirm = {
                        if (!confirmStep) {
                            if (!PinHasher.isValidPin(pin)) {
                                error = tooShort
                            } else {
                                firstPin = pin
                                pin = ""
                                confirmStep = true
                            }
                        } else if (pin != firstPin) {
                            error = mismatch
                            pin = ""
                            firstPin = ""
                            confirmStep = false
                        } else if (vm.setPin(pin)) {
                            onDismiss()
                        } else {
                            error = saveFailed
                        }
                    },
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(R.string.pin_forgot_warning),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun PinRemoveConfirmDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.pin_remove_title)) },
        text = { Text(stringResource(R.string.pin_remove_body)) },
        confirmButton = {
            TextButton(onClick = { vm.removePin(); onDismiss() }) {
                Text(stringResource(R.string.security_pin_remove_action), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Ряд точек — сколько цифр уже введено; сколько всего понадобится, заранее не известно. */
@Composable
fun PinDots(filled: Int, modifier: Modifier = Modifier, maxShown: Int = 8) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        repeat(maxShown) { i ->
            val on = i < filled
            Box(
                Modifier
                    .size(if (on) 14.dp else 10.dp)
                    .clip(CircleShape)
                    .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
            )
        }
    }
}

/** Простая цифровая клавиатура: не системная IME, вводится и видна только внутри приложения. */
@Composable
fun PinPad(
    canConfirm: Boolean,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf("123", "456", "789").forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                row.forEach { d -> PinPadKey(d.toString()) { onDigit(d) } }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            PinPadKey("⌫", enabled = true) { onBackspace() }
            PinPadKey("0") { onDigit('0') }
            PinPadKey("✓", enabled = canConfirm) { onConfirm() }
        }
    }
}

@Composable
private fun PinPadKey(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Box(
        Modifier
            .size(64.dp)
            .clip(CircleShape)
            .background(cs.surfaceContainerHighest)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.headlineSmall, color = if (enabled) cs.onSurface else cs.onSurfaceVariant.copy(alpha = 0.4f))
    }
}

/** Показываем только то, что сообщает сама служба речи телефона, без обещаний. */
@Composable
private fun KyrgyzSupportNote() {
    val context = LocalContext.current
    var support by remember { mutableStateOf(LanguageSupport.UNKNOWN) }
    LaunchedEffect(Unit) { checkLanguageSupport(context, VoiceLang.KY.tag) { support = it } }
    Text(
        stringResource(
            when (support) {
                LanguageSupport.LISTED -> R.string.ky_listed
                LanguageSupport.NOT_LISTED -> R.string.ky_not_listed
                LanguageSupport.UNKNOWN -> R.string.ky_unknown
            }
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}
