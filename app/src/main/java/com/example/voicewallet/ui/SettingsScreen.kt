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

        SettingRow(stringResource(R.string.voice_language)) { LangPill(lang, vm::setLang) }
        SettingRow(stringResource(R.string.voice_replies)) {
            Switch(checked = voiceReplies, onCheckedChange = vm::setVoiceReplies)
        }
        Text(
            stringResource(R.string.voice_replies_desc),
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
        )
        SettingRow(stringResource(R.string.categories_title)) {
            TextButton(onClick = { showCategories = true }) { Text(stringResource(R.string.edit_category)) }
        }
        SettingRow(stringResource(R.string.currency)) {
            Text(stringResource(R.string.currency_value), color = cs.onSurfaceVariant)
        }
        SettingRow(stringResource(R.string.ai_status)) {
            Text(
                stringResource(if (BuildConfig.AI_PROXY_URL.isNotBlank()) R.string.ai_on else R.string.ai_off),
                color = cs.onSurfaceVariant,
            )
        }
        Text(
            stringResource(R.string.offline_note),
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
        )
        SettingRow(stringResource(R.string.version)) {
            Text(BuildConfig.VERSION_NAME, color = cs.onSurfaceVariant)
        }

        Text(
            stringResource(R.string.manual_note),
            style = MaterialTheme.typography.bodyMedium,
            color = cs.onSurfaceVariant,
        )
    }
}

@Composable
private fun SettingRow(label: String, trailing: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.titleMedium)
        trailing()
    }
}
