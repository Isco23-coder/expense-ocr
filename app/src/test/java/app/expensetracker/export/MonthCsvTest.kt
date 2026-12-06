package app.expensetracker.export

import app.expensetracker.data.Expense
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MonthCsvTest {
    private val day = LocalDate.of(2026, 12, 4).toEpochDay()
    private fun e(satang: Long, cat: String = "FOOD", note: String = "", at: Long = 0, epoch: Long = day) =
        Expense(amountSatang = satang, category = cat, epochDay = epoch, note = note, createdAt = at)

    @Test fun amountsAreExactNumbers() {
        assertEquals("0.05", amountText(5))
        assertEquals("1250.50", amountText(125_050))
        assertEquals("89.00", amountText(8_900))
    }

    @Test fun startsWithByteOrderMarkAndHeader() {
        val csv = monthCsv(emptyList())
        assertEquals("﻿Date,Time,Category,Note,Amount (THB)\r\n", csv)
    }

    @Test fun oldestFirstWithCategoryNames() {
        val lines = monthCsv(listOf(e(100, "FOOD", "b", epoch = day + 1), e(200, "TRANSPORT", "a"))).trim().split("\r\n")
        assertEquals(3, lines.size)
        assertTrue(lines[1].startsWith("2026-12-04,") && lines[1].endsWith(",Transport,a,2.00"))
        assertTrue(lines[2].startsWith("2026-12-05,") && lines[2].endsWith(",Food,b,1.00"))
    }

    @Test fun commasQuotesAndLineBreaksAreQuoted() {
        assertEquals("\"a, b\"", cell("a, b"))
        assertEquals("\"say \"\"hi\"\"\"", cell("say \"hi\""))
        assertEquals("\"two\nlines\"", cell("two\nlines"))
        assertEquals("plain", cell("plain"))
        assertEquals("", cell(""))
    }

    @Test fun thaiTextIsKeptAsIs() = assertEquals("ร้านกาแฟ", cell("ร้านกาแฟ"))

    @Test fun formulasAreDefused() {
        assertEquals("'=SUM(A1:A9)", cell("=SUM(A1:A9)"))
        assertEquals("'+1", cell("+1"))
        assertEquals("'@cmd", cell("@cmd"))
        assertEquals("'-5", cell("-5"))
    }
}
