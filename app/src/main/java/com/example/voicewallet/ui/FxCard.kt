package com.example.voicewallet.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.voicewallet.R
import com.example.voicewallet.domain.FxQuote
import com.example.voicewallet.domain.Money
import java.text.DecimalFormatSymbols
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Конвертация, показанная до сохранения: исходная сумма, курс и итог в сомах.
 * Курс можно поправить ([onRate]) или отказаться от конвертации ([onKeepAsSom]).
 */
@Composable
fun FxCard(quote: FxQuote, amountText: String, onRate: (String) -> Unit, onKeepAsSom: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val separator = DecimalFormatSymbols.getInstance(Locale.getDefault()).decimalSeparator
    val som = Money.toMinor(amountText)?.takeIf { it > 0 }?.let { Money.format(it) } ?: "—"
    val rate = quote.rate.replace('.', separator).ifEmpty { "—" }
    AppCard(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(R.string.fx_line, "${Money.format(quote.foreignMinor)} ${quote.code}", som, rate),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            when {
                quote.date != null -> stringResource(R.string.fx_rate_from, quote.source.orEmpty(), shortDate(quote.date))
                quote.rate.isEmpty() -> stringResource(R.string.fx_no_rate)
                else -> stringResource(R.string.fx_rate_manual)
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (quote.rate.isEmpty()) appColors.expense else cs.onSurfaceVariant,
        )
        AppTextField(
            value = quote.rate,
            onValueChange = { onRate(amountInput(it, maxDecimals = 6)) },
            label = stringResource(R.string.fx_rate_label, quote.code),
            keyboardType = KeyboardType.Decimal,
        )
        TextButton(onClick = onKeepAsSom) { Text(stringResource(R.string.fx_keep_som)) }
    }
}

private fun shortDate(iso: String): String = runCatching {
    LocalDate.parse(iso).format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))
}.getOrDefault(iso)

/** Оставляет только цифры и разделитель; [maxDecimals] ограничивает дробную часть. */
internal fun amountInput(value: String, maxDecimals: Int = Int.MAX_VALUE): String {
    val clean = value.filter { it.isDigit() || it == '.' || it == ',' }
    val dot = clean.indexOfFirst { it == '.' || it == ',' }
    return if (dot < 0 || clean.length - dot - 1 <= maxDecimals) clean else clean.take(dot + 1 + maxDecimals)
}
