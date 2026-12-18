package com.example.voicewallet.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.voicewallet.R
import com.example.voicewallet.data.Category
import com.example.voicewallet.data.TransactionEntity
import com.example.voicewallet.data.TxType
import com.example.voicewallet.domain.CategoryGuess
import com.example.voicewallet.domain.Money
import com.example.voicewallet.voice.VoiceLang
import com.example.voicewallet.voice.VoiceRecognizer
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(vm: MainViewModel = viewModel()) {
    val context = LocalContext.current
    val transactions by vm.transactions.collectAsStateWithLifecycle()
    val summary by vm.summary.collectAsStateWithLifecycle()
    val draft by vm.draft.collectAsStateWithLifecycle()
    val processing by vm.processing.collectAsStateWithLifecycle()
    val lang by vm.lang.collectAsStateWithLifecycle()
    val voiceState by vm.voice.state.collectAsStateWithLifecycle()

    var permissionDenied by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionDenied = !granted
        if (granted) vm.startListening()
    }

    val listening = voiceState is VoiceRecognizer.State.Listening ||
        voiceState is VoiceRecognizer.State.Partial

    fun onMicClick() {
        if (listening) {
            vm.stopListening()
            return
        }
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) vm.startListening() else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    DisposableEffect(Unit) { onDispose { vm.voice.stop() } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    VoiceLang.entries.forEach { l ->
                        FilterChip(
                            selected = lang == l,
                            onClick = { vm.setLang(l) },
                            label = { Text(l.label) },
                            modifier = Modifier.padding(end = 8.dp),
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SmallFloatingActionButton(onClick = vm::newManualDraft) {
                    Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.add_manually))
                }
                FloatingActionButton(onClick = ::onMicClick) {
                    Icon(
                        if (listening) Icons.Filled.Stop else Icons.Filled.Mic,
                        contentDescription = stringResource(R.string.voice_input),
                    )
                }
            }
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SummaryCard(summary)

            VoiceBanner(
                voiceState = voiceState,
                processing = processing,
                permissionDenied = permissionDenied,
                available = vm.voice.isAvailable(),
            )

            if (transactions.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(R.string.empty_state),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 160.dp),
                ) {
                    items(transactions, key = { it.id }) { tx ->
                        TransactionRow(tx, onClick = { vm.edit(tx) })
                    }
                }
            }
        }
    }

    draft?.let { d ->
        DraftDialog(
            draft = d,
            onChange = vm::updateDraft,
            onTypeChange = vm::setDraftType,
            onSave = vm::confirmDraft,
            onCancel = vm::dismissDraft,
            onDelete = if (d.id != 0L) vm::deleteDraft else null,
        )
    }
}

@Composable
private fun SummaryCard(summary: Summary) {
    val currency = stringResource(R.string.currency_symbol)
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.this_month), style = MaterialTheme.typography.labelLarge)
            Text(
                "${Money.format(summary.balance)} $currency",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text(stringResource(R.string.income), style = MaterialTheme.typography.labelMedium)
                    Text("+${Money.format(summary.income)}", color = MaterialTheme.colorScheme.primary)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(stringResource(R.string.expense), style = MaterialTheme.typography.labelMedium)
                    Text("−${Money.format(summary.expense)}", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun VoiceBanner(
    voiceState: VoiceRecognizer.State,
    processing: Boolean,
    permissionDenied: Boolean,
    available: Boolean,
) {
    val text: String? = when {
        processing -> stringResource(R.string.processing)
        voiceState is VoiceRecognizer.State.Partial -> voiceState.text
        voiceState is VoiceRecognizer.State.Listening -> stringResource(R.string.listening)
        voiceState is VoiceRecognizer.State.Error -> stringResource(R.string.recognition_error, voiceState.code)
        permissionDenied -> stringResource(R.string.mic_permission_denied)
        !available -> stringResource(R.string.voice_unavailable)
        else -> null
    }
    if (text == null) return

    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (processing || voiceState is VoiceRecognizer.State.Listening) {
                CircularProgressIndicator(Modifier.padding(end = 4.dp), strokeWidth = 2.dp)
            }
            Text(text, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun TransactionRow(tx: TransactionEntity, onClick: () -> Unit) {
    val currency = stringResource(R.string.currency_symbol)
    val isIncome = tx.type == TxType.INCOME
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    tx.note.ifBlank { stringResource(tx.category.label) },
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                )
                Text(
                    "${stringResource(tx.category.label)} · " +
                        DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(tx.timestamp)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                (if (isIncome) "+" else "−") + Money.format(tx.amountMinor) + " $currency",
                color = if (isIncome) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DraftDialog(
    draft: Draft,
    onChange: ((Draft) -> Draft) -> Unit,
    onTypeChange: (TxType) -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
    onDelete: (() -> Unit)?,
) {
    val amountValid = (Money.toMinor(draft.amount) ?: 0) > 0

    AlertDialog(
        onDismissRequest = onCancel,
        title = {
            Text(stringResource(if (draft.id == 0L) R.string.new_transaction else R.string.edit_transaction))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = draft.type == TxType.EXPENSE,
                        onClick = { onTypeChange(TxType.EXPENSE) },
                        label = { Text(stringResource(R.string.expense)) },
                    )
                    FilterChip(
                        selected = draft.type == TxType.INCOME,
                        onClick = { onTypeChange(TxType.INCOME) },
                        label = { Text(stringResource(R.string.income)) },
                    )
                }
                OutlinedTextField(
                    value = draft.amount,
                    onValueChange = { v -> onChange { it.copy(amount = v.filter { c -> c.isDigit() || c == '.' || c == ',' }) } },
                    label = { Text(stringResource(R.string.amount)) },
                    isError = draft.amount.isNotEmpty() && !amountValid,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = draft.note,
                    onValueChange = { v -> onChange { it.copy(note = v, autoSource = it.autoSource) } },
                    label = { Text(stringResource(R.string.note)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(stringResource(R.string.category), style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Category.forType(draft.type).forEach { cat ->
                        FilterChip(
                            selected = draft.category == cat,
                            onClick = { onChange { it.copy(category = cat, autoSource = null) } },
                            label = { Text(stringResource(cat.label)) },
                        )
                    }
                }
                when (draft.autoSource) {
                    CategoryGuess.Source.RULES -> Hint(R.string.auto_rules)
                    CategoryGuess.Source.LLM -> Hint(R.string.auto_llm)
                    CategoryGuess.Source.DEFAULT -> Hint(R.string.auto_default)
                    null -> Unit
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onSave, enabled = amountValid) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
            }
        },
    )
}

@Composable
private fun Hint(res: Int) {
    Text(
        stringResource(res),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
