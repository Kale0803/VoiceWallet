package com.example.voicewallet.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Формат копии: полный круг «данные -> файл -> данные» и отказ на любой испорченный файл. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupCodecTest {
    private val data = BackupFixtures.sample()
    private fun json(): JSONObject = JSONObject(BackupCodec.encode(data, exportedAt = 1_766_000_000_000L, dbVersion = 4))
    private fun decode(o: JSONObject) = BackupCodec.decode(o.toString())
    private fun JSONObject.row(array: String, i: Int = 0): JSONObject = getJSONArray(array).getJSONObject(i)

    private fun assertError(expected: BackupError, r: BackupDecode) {
        assertEquals(BackupDecode.Err(expected), r)
    }

    private fun assertCorrupt(label: String, mutate: (JSONObject) -> Unit) {
        val o = json().also(mutate)
        val r = decode(o)
        assertTrue("$label: expected CORRUPT but got $r", r == BackupDecode.Err(BackupError.CORRUPT))
    }

    @Test fun roundTripKeepsEverythingIncludingTrickyText() {
        val r = BackupCodec.decode(BackupCodec.encode(data, 1_766_000_000_000L, 4)) as BackupDecode.Ok
        assertEquals(data, r.data)
        assertEquals(BackupSummary(1_766_000_000_000L, accounts = 2, transactions = 3, transfers = 1), r.summary)
    }

    @Test fun nullStaysNullAndIsNotTheWordNull() {
        val r = BackupCodec.decode(BackupCodec.encode(data, 0, 4)) as BackupDecode.Ok
        assertNull(r.data.accounts[1].systemKey)
        assertNull(r.data.accounts[0].customName)
        assertNull(r.data.adjustments[0].reason)
    }

    @Test fun deletedGoalMarkSurvivesAndOldBackupsWithoutItStillLoad() {
        val deleted = data.copy(goals = data.goals.map { it.copy(deletedAt = 7_000) })
        val r = BackupCodec.decode(BackupCodec.encode(deleted, 0, 5)) as BackupDecode.Ok
        assertEquals(7_000L, r.data.goals.single().deletedAt)

        val old = json().also { it.row("goals").remove("deletedAt") }
        assertNull((decode(old) as BackupDecode.Ok).data.goals.single().deletedAt)
    }

    @Test fun unknownExtraFieldsAreIgnored() {
        val o = json().put("futureField", 1)
        o.row("transactions").put("futureField", "x")
        assertEquals(data, (decode(o) as BackupDecode.Ok).data)
    }

    @Test fun notABackup() {
        assertError(BackupError.NOT_A_BACKUP, BackupCodec.decode("hello"))
        assertError(BackupError.NOT_A_BACKUP, BackupCodec.decode("[]"))
        assertError(BackupError.NOT_A_BACKUP, BackupCodec.decode(""))
        assertError(BackupError.NOT_A_BACKUP, BackupCodec.decode("""{"app":"Other","format":1}"""))
        assertError(BackupError.NOT_A_BACKUP, BackupCodec.decode("""{"format":1}"""))
        val whole = BackupCodec.encode(data, 0, 4)
        assertError(BackupError.NOT_A_BACKUP, BackupCodec.decode(whole.substring(0, whole.length / 2))) // файл оборван
    }

    @Test fun newerFormatIsReportedNotGuessed() {
        assertError(BackupError.NEWER_FORMAT, decode(json().put("format", 2)))
        assertError(BackupError.NOT_A_BACKUP, decode(json().put("format", 0)))
    }

    @Test fun danglingReferencesAreRejected() {
        assertCorrupt("transaction account") { it.row("transactions").put("accountId", 99) }
        assertCorrupt("transfer from") { it.row("transfers").put("fromAccountId", 99) }
        assertCorrupt("transfer to") { it.row("transfers").put("toAccountId", 99) }
        assertCorrupt("transfer to itself") { it.row("transfers").put("toAccountId", 1) }
        assertCorrupt("adjustment account") { it.row("adjustments").put("accountId", 99) }
        assertCorrupt("contribution goal") { it.row("goalContributions").put("goalId", 99) }
        assertCorrupt("contribution account") { it.row("goalContributions").put("accountId", 99) }
    }

    @Test fun duplicateIdsAreRejected() {
        assertCorrupt("account") { it.row("accounts", 1).put("id", 1) }
        assertCorrupt("transaction") { it.row("transactions", 1).put("id", 1) }
        assertCorrupt("category") { it.row("categories", 1).put("id", "food") }
    }

    @Test fun badValuesAreRejected() {
        assertCorrupt("unknown enum") { it.row("transactions").put("type", "LOAN") }
        assertCorrupt("lowercase enum") { it.row("accounts").put("type", "cash") }
        assertCorrupt("negative amount") { it.row("transactions").put("amountMinor", -5) }
        assertCorrupt("zero amount") { it.row("transactions").put("amountMinor", 0) }
        assertCorrupt("amount as string") { it.row("transactions").put("amountMinor", "100") }
        assertCorrupt("fractional amount") { it.row("transactions").put("amountMinor", 1.5) }
        assertCorrupt("overflowing amount") { it.row("transactions").put("amountMinor", 10_000_000_000_000L) }
        assertCorrupt("zero id") { it.row("goals").put("id", 0) }
        assertCorrupt("zero contribution") { it.row("goalContributions").put("amountMinor", 0) }
        assertCorrupt("negative timestamp") { it.row("transactions").put("timestamp", -1) }
        assertCorrupt("boolean as string") { it.row("accounts").put("isArchived", "false") }
        assertCorrupt("note too long") { it.row("transactions").put("note", "x".repeat(5_000)) }
        assertCorrupt("row is not an object") { it.getJSONArray("transactions").put(0, "oops") }
    }

    @Test fun missingPartsAreRejected() {
        assertCorrupt("no transactions array") { it.remove("transactions") }
        assertCorrupt("missing field") { it.row("transactions").remove("accountId") }
        assertCorrupt("no accounts") { it.put("accounts", JSONArray()) }
        assertCorrupt("no categories") { it.put("categories", JSONArray()) }
        assertCorrupt("array is an object") { it.put("budgets", JSONObject()) }
    }

    @Test fun emptyButValidListsAreFine() {
        val o = json()
        for (k in listOf("transactions", "transfers", "adjustments", "budgets", "goals", "goalContributions")) o.put(k, JSONArray())
        val r = decode(o) as BackupDecode.Ok
        assertEquals(0, r.data.transactions.size)
        assertEquals(2, r.data.accounts.size)
    }
}
