package com.example.voicewallet.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BalanceCalculatorTest {

    private val cash = 1L
    private val simbank = 2L
    private val optima = 3L
    private val mbank = 4L
    private val all = setOf(cash, simbank, optima, mbank)

    private fun som(v: Long) = v * 100

    /** Начальные остатки из примера в ТЗ: 15 000 + 20 000 + 30 000 + 20 000 = 85 000. */
    private val initial = mapOf(
        cash to som(15_000),
        simbank to som(20_000),
        optima to som(30_000),
        mbank to som(20_000),
    )

    private fun entry(account: Long, delta: Long, kind: LedgerKind, ref: Long = 1) =
        LedgerEntry(account, delta, kind, timestamp = 0, refId = ref)

    @Test
    fun totalIsSumOfAllAccounts() {
        val b = BalanceCalculator.balances(initial, emptyList())
        assertEquals(som(85_000), BalanceCalculator.total(b, all))
    }

    @Test
    fun incomeAndExpenseChangeOnlyTheirAccount() {
        val b = BalanceCalculator.balances(
            initial,
            listOf(
                entry(cash, som(500), LedgerKind.INCOME),
                entry(cash, -som(1_200), LedgerKind.EXPENSE),
            ),
        )
        assertEquals(som(15_000) + som(500) - som(1_200), b[cash])
        assertEquals(som(20_000), b[mbank])
        assertEquals(som(85_000) - som(700), BalanceCalculator.total(b, all))
    }

    @Test
    fun transferDoesNotChangeTotalBalance() {
        val before = BalanceCalculator.total(BalanceCalculator.balances(initial, emptyList()), all)
        val b = BalanceCalculator.balances(
            initial,
            listOf(
                entry(cash, -som(5_000), LedgerKind.TRANSFER_OUT),
                entry(mbank, som(5_000), LedgerKind.TRANSFER_IN),
            ),
        )
        assertEquals(som(10_000), b[cash])
        assertEquals(som(25_000), b[mbank])
        assertEquals(before, BalanceCalculator.total(b, all))
    }

    @Test
    fun manualAdjustmentChangesTotalByDifference() {
        // В VoiceWallet у MBank 20 000, а по факту 18 500.
        val current = BalanceCalculator.balances(initial, emptyList())[mbank]!!
        val delta = BalanceCalculator.adjustmentDelta(current, som(18_500))
        assertEquals(-som(1_500), delta)

        val b = BalanceCalculator.balances(
            initial,
            listOf(entry(mbank, delta, LedgerKind.ADJUSTMENT)),
        )
        assertEquals(som(18_500), b[mbank])
        assertEquals(som(85_000) - som(1_500), BalanceCalculator.total(b, all))
    }

    @Test
    fun deletingAnEntryRestoresPreviousBalance() {
        val expense = entry(cash, -som(300), LedgerKind.EXPENSE, ref = 7)
        val with = BalanceCalculator.balances(initial, listOf(expense))
        val without = BalanceCalculator.balances(initial, emptyList())
        assertEquals(som(15_000) - som(300), with[cash])
        assertEquals(som(15_000), without[cash])
    }

    @Test
    fun editingAmountRecalculates() {
        val before = BalanceCalculator.balances(initial, listOf(entry(cash, -som(300), LedgerKind.EXPENSE)))
        val after = BalanceCalculator.balances(initial, listOf(entry(cash, -som(450), LedgerKind.EXPENSE)))
        assertEquals(som(14_700), before[cash])
        assertEquals(som(14_550), after[cash])
    }

    @Test
    fun archivedAccountIsExcludedFromTotal() {
        val b = BalanceCalculator.balances(initial, emptyList())
        assertEquals(som(65_000), BalanceCalculator.total(b, all - simbank))
    }

    @Test
    fun newAccountStartsWithInitialBalance() {
        val b = BalanceCalculator.balances(initial + (5L to som(1_000)), emptyList())
        assertEquals(som(1_000), b[5L])
        assertEquals(som(86_000), BalanceCalculator.total(b, all + 5L))
    }

    @Test
    fun entryForUnknownAccountIsIgnored() {
        val b = BalanceCalculator.balances(initial, listOf(entry(99, som(10), LedgerKind.INCOME)))
        assertEquals(initial, b)
    }

    @Test
    fun fromSumsMatchesLedgerBalance() {
        val sums = BalanceCalculator.fromSums(
            initial = som(15_000), income = som(500), expense = som(1_200),
            transfersIn = som(2_000), transfersOut = som(5_000), adjustments = -som(100),
        )
        val ledger = BalanceCalculator.balances(
            mapOf(cash to som(15_000)),
            listOf(
                entry(cash, som(500), LedgerKind.INCOME),
                entry(cash, -som(1_200), LedgerKind.EXPENSE),
                entry(cash, som(2_000), LedgerKind.TRANSFER_IN),
                entry(cash, -som(5_000), LedgerKind.TRANSFER_OUT),
                entry(cash, -som(100), LedgerKind.ADJUSTMENT),
            ),
        )
        assertEquals(ledger[cash], sums)
    }

    @Test
    fun balanceMayGoNegativeWithoutOverflowOrError() {
        val b = BalanceCalculator.balances(mapOf(cash to 0L), listOf(entry(cash, -som(50), LedgerKind.EXPENSE)))
        assertEquals(-som(50), b[cash])
    }

    // ---- правила переводов ----

    @Test
    fun transferValidation() {
        assertNull(FinanceRules.validateTransfer(1, 2, 100, false, false))
        assertEquals(FinanceError.INVALID_AMOUNT, FinanceRules.validateTransfer(1, 2, 0, false, false))
        assertEquals(FinanceError.INVALID_AMOUNT, FinanceRules.validateTransfer(1, 2, -5, false, false))
        assertEquals(FinanceError.SAME_ACCOUNT, FinanceRules.validateTransfer(1, 1, 100, false, false))
        assertEquals(FinanceError.ACCOUNT_ARCHIVED, FinanceRules.validateTransfer(1, 2, 100, true, false))
        assertEquals(FinanceError.ACCOUNT_ARCHIVED, FinanceRules.validateTransfer(1, 2, 100, false, true))
    }

    @Test
    fun accountNameNormalization() {
        assertEquals("Optima Bank", FinanceRules.normalizeName("  Optima   Bank "))
        assertNull(FinanceRules.normalizeName("   "))
    }
}
