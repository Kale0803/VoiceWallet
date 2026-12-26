package com.example.voicewallet.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.example.voicewallet.R
import com.example.voicewallet.data.AccountEntity

/** Имя счёта для показа: своё название пользователя либо локализованное имя встроенного счёта. */
@Composable
fun AccountEntity.displayName(): String {
    customName?.let { return it }
    return when (systemKey) {
        "cash" -> stringResource(R.string.acct_cash)
        "simbank" -> stringResource(R.string.acct_simbank)
        "optima" -> stringResource(R.string.acct_optima)
        "mbank" -> stringResource(R.string.acct_mbank)
        else -> stringResource(R.string.account)
    }
}
