package app.expensetracker.statement

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Runs the real PDF library over statement files made by scripts/make-test-statements.py. */
class PdfStatementTest {
    /** Only for its Android runtime, which the PDF library needs. */
    @get:Rule val android = Paparazzi()

    private fun bytes(name: String) = javaClass.getResource("/$name")!!.readBytes()
    private fun pages(name: String, password: String = "") = PdfText.read(android.context, bytes(name), password)
    private fun ledger(name: String, password: String = "") = PdfLedger.parse(pages(name, password))
    private fun dec(d: Int) = LocalDate.of(2026, 12, d)
    private fun saved(day: Int, amount: Long, time: String?, note: String = "") = LedgerMatcher.Saved(amount, dec(day).toEpochDay(), time, note)

    /** 40 rows over three pages, with totals worked out by hand. */
    private fun checkReal(l: Ledger) {
        assertEquals(emptyList<String>(), l.problems)
        assertEquals(40, l.rows.size)
        assertEquals(212305L, l.rows.first().before)
        assertEquals(41050L, l.rows.last().after)
        val r = PdfReview.of(l, emptyList(), "THB")
        val byDay = r.missing.groupBy { it.item.date }.mapValues { (_, v) -> v.size to v.sumOf { it.item.amountSatang } }
        assertEquals(17 to 328650L, byDay[dec(24)])
        assertEquals(6 to 115440L, byDay[dec(25)])
        assertEquals(2, r.paidBack)
        assertEquals(4, r.moneyIn)
        assertEquals(r.rows, r.missing.size + r.check.size + r.saved + r.paidBack + r.moneyIn)
        val late = r.check.single()
        assertEquals("00:56", late.item.time)
        assertEquals("Maybe refunded: ฿234 came back 25 Dec 03:34", late.hint)
    }

    @Test fun openFile() = checkReal(ledger("stm-real.pdf"))
    @Test fun lockedAes128() = checkReal(ledger("stm-aes128.pdf", "01011990"))
    @Test fun lockedAes256() = checkReal(ledger("stm-aes256.pdf", "01011990"))
    @Test fun lockedRc4() = checkReal(ledger("stm-rc4.pdf", "01011990"))
    @Test fun newestFirst() = checkReal(ledger("stm-newest-first.pdf"))

    @Test fun aWrongOrMissingPasswordAsks() {
        for (f in listOf("stm-aes128.pdf", "stm-aes256.pdf", "stm-rc4.pdf")) for (p in listOf("", "wrong"))
            assertThrows(PdfText.PasswordNeeded::class.java) { pages(f, p) }
    }

    @Test fun aWholeMonthMatchesTheTruthRowByRow() {
        val l = ledger("stm-month.pdf", "01011990")
        assertEquals(15, l.pages)
        assertEquals(emptyList<String>(), l.problems)
        val f = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss")
        assertEquals(String(bytes("stm-month.txt")).lines(), l.rows.map { "${it.at.format(f)}|${it.signed}|${it.after}" })
    }

    /** Take any one row out of the middle, or damage any one number: it must be reported, not hidden. */
    @Test fun everyMissingOrDamagedRowIsReported() {
        val p = pages("stm-real.pdf")
        val dates = Regex("""\d\d/12/2026""")
        var tried = 0
        p.forEachIndexed { pi, words ->
            words.filter { w -> dates.matches(w.text) && words.any { it.y == w.y && it.text.matches(Regex("""\d\d:\d\d:\d\d""")) } }.forEach { d ->
                val line = words.filter { it.y == d.y }
                val edge = (pi == 0 && d.y == words.filter { dates.matches(it.text) && it.left < 100 }.minOf { it.y }) ||
                    (pi == p.lastIndex && d.y == words.filter { dates.matches(it.text) && it.left < 100 }.maxOf { it.y })
                if (!edge) {
                    val without = p.toMutableList().also { it[pi] = words - line.toSet() }
                    assertTrue("row ${d.text} removed", PdfLedger.parse(without).problems.isNotEmpty())
                }
                // A date nobody understands leaves amounts behind, even on the first and last row.
                val badDate = p.toMutableList().also { it[pi] = words.map { w -> if (w === d) w.copy(text = "??") else w } }
                assertTrue("date ${d.text} damaged", PdfLedger.parse(badDate).problems.isNotEmpty())
                line.filter { it.text.matches(Regex("""-?[\d,]+\.\d\d""")) }.forEach { n ->
                    val wrong = n.text.dropLast(1) + if (n.text.last() == '9') '8' else '9'
                    val bad = p.toMutableList().also { it[pi] = words.map { w -> if (w === n) w.copy(text = wrong) else w } }
                    val l = PdfLedger.parse(bad)
                    assertTrue("${n.text} -> $wrong", l.problems.isNotEmpty())
                    assertTrue(l.rows.all { it.before + it.signed == it.after })
                    tried++
                }
            }
        }
        assertEquals(120, tried)
    }

    @Test fun onlyTheMissingOnesComeBack() {
        val l = ledger("stm-real.pdf")
        // Save everything except the 188.00 and the 45.00, as the app does.
        val all = PdfReview.of(l, emptyList(), "THB").let { it.missing + it.check }.map { it.item }
        val have = all.filter { it.amountSatang != 18800L && it.amountSatang != 4500L }
            .map { LedgerMatcher.Saved(it.amountSatang, it.date.toEpochDay(), it.time, it.name) }
        val r = PdfReview.of(l, have, "THB")
        assertEquals(listOf(4500L, 18800L), r.missing.map { it.item.amountSatang })
        assertEquals(all.size - 2, r.saved)
        // After adding them, the same file has nothing left.
        val again = PdfReview.of(l, all.map { LedgerMatcher.Saved(it.amountSatang, it.date.toEpochDay(), it.time, it.name) }, "THB")
        assertEquals(0, again.missing.size + again.check.size)
    }

    @Test fun anExpenseWithoutATimeIsAskedAboutNotSkipped() {
        val l = ledger("stm-real.pdf")
        val r = PdfReview.of(l, listOf(saved(25, 4500, null, "Lunch")), "THB")
        assertEquals(4500L, r.check.single { it.item.amountSatang == 4500L }.item.amountSatang)
        assertEquals("Saved 25 Dec: Lunch", r.check.single { it.item.amountSatang == 4500L }.hint)
        // Paid 00:29, written down under the evening before.
        assertEquals(4500L, PdfReview.of(l, listOf(saved(24, 4500, null)), "THB").check.single { it.item.time == "00:29" }.item.amountSatang)
    }

    @Test fun oneSavedExpenseAnswersForOnePayment() {
        val l = ledger("stm-real.pdf")
        // Two payments of 100.00 on the 24th (11:05 and 14:01); only the second is saved.
        val r = PdfReview.of(l, listOf(saved(24, 10000, "14:03")), "THB")
        assertEquals(1, r.saved)
        assertEquals(listOf("11:05"), r.missing.filter { it.item.amountSatang == 10000L }.map { it.item.time })
        // Another time is another payment, but it is pointed out.
        val other = PdfReview.of(l, listOf(saved(25, 4500, "18:00")), "THB").check.single { it.item.amountSatang == 4500L }
        assertEquals("Same amount also saved at 18:00", other.hint)
    }

    @Test fun theReportHidesNamesAndNumbers() {
        val t = PdfLedger.maskedLayout(pages("stm-real.pdf"))
        assertTrue("TEST" !in t && "0800000000" !in t && "3,767" !in t)
        assertTrue("99/99/9999" in t)
    }

    @Test fun aSavedPaymentThatWasRefundedIsOfferedForRemoval() {
        val l = ledger("stm-real.pdf")
        val back = l.paidBack.map { l.rows[it] }
        val have = back.mapIndexed { i, r -> LedgerMatcher.Saved(r.amount, r.at.toLocalDate().toEpochDay(), "%02d:%02d".format(r.at.hour, r.at.minute), "Slip", i + 1L) } +
            LedgerMatcher.Saved(23400, dec(25).toEpochDay(), "00:56", "Bolt", 9)
        val r = PdfReview.of(l, have, "THB")
        assertEquals(setOf(1L, 2L, 9L), r.stillSaved.map { it.id }.toSet())
        assertEquals(1, r.saved)
        assertEquals(r.rows, r.missing.size + r.check.size + r.saved + r.paidBack + r.moneyIn)
    }

    @Test fun moneyBackUnderOtherDetailsIsADoubtAndATransferIsNot() {
        fun row(h: Int, signed: Long, detail: String) = LedgerRow(1, dec(5).atTime(h, 0), signed, 0, signed, detail)
        fun later(detail: String) = Ledger(listOf(row(9, -20700, "Shop_onlinepayment"), row(12, 20700, detail)), 1, emptyList()).returnedLater
        assertEquals(setOf(0), later("Refund_shop").keys)
        assertEquals(setOf(0), later("merchant_adjust").keys)
        assertEquals(emptySet<Int>(), later("promptpay_in").keys)
        assertEquals(emptySet<Int>(), later("bayiibanking").keys)
    }
}
