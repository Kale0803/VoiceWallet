package com.example.voicewallet.ui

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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.material.icons.rounded.Shield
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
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

@Composable
fun SettingsScreen(vm: MainViewModel, padding: PaddingValues, onBack: () -> Unit) {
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

        SectionLabel(stringResource(R.string.section_about))
        SettingsCard {
            SettingRow(stringResource(R.string.version), icon = Icons.Rounded.Info) {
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
