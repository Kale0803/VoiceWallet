package com.example.voicewallet.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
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
fun SettingsScreen(vm: MainViewModel, padding: PaddingValues) {
    val lang by vm.lang.collectAsStateWithLifecycle()
    val voiceReplies by vm.voiceReplies.collectAsStateWithLifecycle()
    val cs = MaterialTheme.colorScheme
    var showCategories by remember { mutableStateOf(false) }
    if (showCategories) CategoriesSheet(vm, onDismiss = { showCategories = false })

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
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.headlineMedium)

        SectionLabel(stringResource(R.string.section_voice_ai))
        SettingsCard {
            SettingRow(stringResource(R.string.voice_language)) { LangPill(lang, vm::setLang) }
            HorizontalDivider(color = cs.outlineVariant)
            SettingRow(
                stringResource(R.string.voice_replies),
                subtitle = stringResource(R.string.voice_replies_desc),
            ) { Switch(checked = voiceReplies, onCheckedChange = vm::setVoiceReplies) }
            HorizontalDivider(color = cs.outlineVariant)
            SettingRow(
                stringResource(R.string.ai_status),
                subtitle = stringResource(
                    if (BuildConfig.AI_PROXY_URL.isNotBlank()) R.string.ai_on else R.string.ai_off,
                ),
            ) {}
        }

        SectionLabel(stringResource(R.string.section_finance))
        SettingsCard {
            SettingRow(stringResource(R.string.categories_title)) {
                TextButton(onClick = { showCategories = true }) { Text(stringResource(R.string.edit_category)) }
            }
            HorizontalDivider(color = cs.outlineVariant)
            SettingRow(stringResource(R.string.currency)) {
                Text(stringResource(R.string.currency_value), color = cs.onSurfaceVariant)
            }
        }

        SectionLabel(stringResource(R.string.section_about))
        SettingsCard {
            SettingRow(stringResource(R.string.version)) {
                Text(BuildConfig.VERSION_NAME, color = cs.onSurfaceVariant)
            }
            HorizontalDivider(color = cs.outlineVariant)
            SettingRow(stringResource(R.string.manual_note), subtitle = stringResource(R.string.offline_note)) {}
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp),
    )
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().appCard(RoundedCornerShape(20.dp))) { content() }
}

@Composable
private fun SettingRow(label: String, subtitle: String? = null, trailing: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(label, style = MaterialTheme.typography.titleMedium)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        trailing()
    }
}
