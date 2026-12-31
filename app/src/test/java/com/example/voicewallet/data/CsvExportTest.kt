package com.example.voicewallet.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneOffset

class CsvExportTest {
    private val csv = CsvExport.build(
        data = BackupFixtures.sample(),
        zone = ZoneOffset.UTC,
        accountName = { it.customName ?: it.systemKey ?: "?" },
        categoryName = { "cat:$it" },
    )
    private val lines = csv.split("\r\n").dropLast(1)

    @Test fun headerIsFirstAndFileEndsWithLineBreak() {
        assertEquals("date,type,amount,currency,account,counter_account,category,note,source", lines.first())
        assertEquals(true, csv.endsWith("\r\n"))
    }

    @Test fun oneRowPerEventSortedByTimeWithCorrectSigns() {
        // Заметка с переносом строки занимает две физические строки, поэтому сравниваем целый текст.
        val expected = listOf(
            "2026-12-19 09:00,income,50000.00,KGS,cash,,cat:salary,'=SUM(A1),manual",
            "2026-12-20 10:30,expense,250.00,KGS,cash,,cat:food,\"Кофе, с собой\",voice",
            "2026-12-20 11:00,transfer,1000.00,KGS,cash,Elsom,,,",
            "2026-12-20 12:00,adjustment,-12.50,KGS,Elsom,,,,",
            "2026-12-20 13:00,goal,-300.00,KGS,cash,Отпуск,,,",
            "2026-12-21 01:00,expense,0.01,KGS,Elsom,,cat:food,\"строка\nвторая \\ \"\"кавычки\"\" {\"\"a\"\":1} 😀\",manual",
        ).joinToString("\r\n", postfix = "\r\n")
        assertEquals(CsvExport.HEADER.joinToString(",") + "\r\n" + expected, csv)
    }

    @Test fun amountsHaveTwoDecimalsWithoutLocale() {
        assertEquals("1250.50", CsvExport.amount(125_050))
        assertEquals("0.05", CsvExport.amount(5))
        assertEquals("-0.05", CsvExport.amount(-5))
        assertEquals("0.00", CsvExport.amount(0))
        assertEquals("10000000000.00", CsvExport.amount(1_000_000_000_000))
    }

    @Test fun cellsAreQuotedPerRfc4180() {
        assertEquals("plain", CsvExport.cell("plain"))
        assertEquals("", CsvExport.cell(""))
        assertEquals("\"a,b\"", CsvExport.cell("a,b"))
        assertEquals("\"say \"\"hi\"\"\"", CsvExport.cell("say \"hi\""))
        assertEquals("\"two\nlines\"", CsvExport.cell("two\nlines"))
    }

    @Test fun textThatLooksLikeAFormulaIsNeutralised() {
        for (danger in listOf("=1+1", "+1", "-1", "@SUM(A1)", "\tx")) {
            assertEquals("'$danger", CsvExport.cell(danger).trim('"'))
        }
        assertEquals("a=b", CsvExport.cell("a=b")) // опасен только первый символ
    }

    @Test fun missingAccountDoesNotCrash() {
        val broken = BackupFixtures.sample().copy(accounts = emptyList())
        val out = CsvExport.build(broken, ZoneOffset.UTC, { "x" }, { it })
        assertEquals(true, out.contains("2026-12-19 09:00,income,50000.00,,,,salary,'=SUM(A1),manual\r\n"))
    }
}
