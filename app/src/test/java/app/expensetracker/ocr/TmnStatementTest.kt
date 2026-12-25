package app.expensetracker.ocr

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A TrueMoney "Statement of Account" PDF: one table row per transaction, date and time in the first column. */
class TmnStatementTest {
    private fun l(t: String, left: Int, right: Int, y: Int) = OcrLine(t, left, y - 10, right, y + 10)

    // date+time, type, out, in, detail (1 or 2 lines), before, after
    private class R(val dt: String, val out: String?, val inn: String?, val detail: List<String>, val before: String, val after: String)

    private val data = listOf(
        R("24/12/2026 14:12:27", "-60.00", null, listOf("im_onlinepayment_010000000001", "057447779"), "3,767.61", "3,707.61"),
        R("24/12/2026 14:48:04", "-367.25", null, listOf("im_onlinepayment_010000000001", "057447779"), "3,707.61", "3,340.36"),
        R("24/12/2026 18:06:33", "-127.00", null, listOf("promptpay_bay_fundout"), "2,423.36", "2,296.36"),
        R("24/12/2026 18:11:33", "-69.00", null, listOf("prepaidcard_master"), "2,266.36", "2,197.36"),
        R("24/12/2026 22:39:06", "-201.00", null, listOf("im_onlinepayment_010000000000", "416306186"), "1,568.36", "1,367.36"),
        R("24/12/2026 22:39:31", null, "201.00", listOf("im_onlinepayment_010000000000", "416306186"), "1,367.36", "1,568.36"),
        R("25/12/2026 01:35:29", "-425.00", null, listOf("im_disablesettle_01000000000029", "5204282"), "1,180.36", "755.36"),
    )

    private fun table(): List<OcrLine> {
        val out = mutableListOf(
            l("(Statement date)", 560, 675, 283), l("01/12/2026 - 25/12/2026", 714, 888, 265),
        )
        var y = 407
        for (r in data) {
            val tall = r.detail.size > 1
            out += l(r.dt, 30, 177, y); out += l(if (r.out != null) "เงินออก" else "เงินเข้า", 202, 246, y)
            r.out?.let { out += l(it, 307, 360, y) }; r.inn?.let { out += l(it, 400, 453, y) }
            r.detail.forEachIndexed { i, d -> out += l(d, 465, 700, y + i * 24) }
            out += l(r.before, 740, 800, y); out += l(r.after, 830, 892, y)
            y += if (tall) 58 else 39
        }
        return out
    }

    @Test fun readsTheTableRowByRow() {
        val rows = StatementParser.parse(table(), LocalDate.of(2026, 12, 25)).filter { !it.refunded }
        // 6 payments out, minus the 201.00 that came straight back = 6 rows
        assertEquals(listOf(6000L, 36725L, 12700L, 6900L, 42500L), rows.map { it.amountSatang })
        assertEquals(listOf("14:12", "14:48", "18:06", "18:11", "01:35"), rows.map { it.time })
        assertEquals(LocalDate.of(2026, 12, 24), rows[0].date) // not the 1 Dec in the statement range
        assertEquals(LocalDate.of(2026, 12, 25), rows[4].date)
        assertEquals(listOf("Online payment", "Online payment", "PromptPay transfer", "Card payment", "Online payment"), rows.map { it.name })
        assertTrue(rows.none { it.incoming })
    }

    @Test fun aRefundThatCameBackCancelsTheOriginal() {
        val rows = StatementParser.parse(table(), LocalDate.of(2026, 12, 25)).filter { !it.refunded }
        assertTrue(rows.none { it.amountSatang == 20100L })
    }

    @Test fun overlappingScreenshotsGiveTheSameRows() {
        val a = StatementParser.parse(table(), LocalDate.of(2026, 12, 25))
        val b = StatementParser.parse(table().map { it.copy(top = it.top + 28, bottom = it.bottom + 28) }, LocalDate.of(2026, 12, 25))
        assertEquals(a, b)
    }

    /** The same table when the recogniser joins neighbouring cells into one line. */
    private fun mergedTable(): List<OcrLine> {
        val out = mutableListOf(l("01/12/2026 - 25/12/2026", 714, 888, 265))
        var y = 407
        for (r in data) {
            val tall = r.detail.size > 1
            val type = if (r.out != null) "เงินออก" else "เงินเข้า"
            out += l("${r.dt} $type", 30, 246, y)
            out += l(r.out ?: r.inn!!, if (r.out != null) 307 else 400, if (r.out != null) 360 else 453, y)
            r.detail.forEachIndexed { i, d -> out += l(d, 465, 700, y + i * 24) }
            out += l("${r.before} ${r.after}", 740, 892, y)
            y += if (tall) 58 else 39
        }
        return out
    }

    @Test fun cellsJoinedIntoOneLineStillGiveEveryRow() {
        val rows = StatementParser.parse(mergedTable(), LocalDate.of(2026, 12, 25)).filter { !it.refunded }
        assertEquals(listOf(6000L, 36725L, 12700L, 6900L, 42500L), rows.map { it.amountSatang })
        assertEquals(listOf("14:12", "14:48", "18:06", "18:11", "01:35"), rows.map { it.time })
    }

    @Test fun aSignOnItsOwnIsJoinedToItsNumber() {
        val lines = table().map { if (it.text == "-60.00") it.copy(text = "- 60.00") else it }
        assertEquals(6000L, StatementParser.parse(lines, LocalDate.of(2026, 12, 25)).first().amountSatang)
    }

    // Every row of the two screenshots (19 on page 14, 3 on page 15)
    private val full = listOf(
        "24/12/2026 14:12:27|-60.00|im_onlinepayment_010000000001 057447779", "24/12/2026 14:48:04|-367.25|im_onlinepayment_010000000001 057447779",
        "24/12/2026 15:34:50|-917.00|im_onlinepayment_010000000001 057447779", "24/12/2026 18:06:33|-127.00|promptpay_bay_fundout",
        "24/12/2026 18:07:32|-30.00|promptpay_bay_fundout", "24/12/2026 18:11:33|-69.00|prepaidcard_master",
        "24/12/2026 18:54:56|-207.00|im_onlinepayment_010000000001 057447779", "24/12/2026 19:49:49|-223.00|im_onlinepayment_010000000000 416306186",
        "24/12/2026 22:38:21|-199.00|prepaidcard_master", "24/12/2026 22:39:06|-201.00|im_onlinepayment_010000000000 416306186",
        "24/12/2026 22:39:31|201.00|im_onlinepayment_010000000000 416306186", "24/12/2026 23:26:33|-129.00|prepaidcard_master",
        "25/12/2026 00:22:20|-40.00|promptpay_bay_fundout", "25/12/2026 00:48:10|-105.00|im_onlinepayment_010000000000 416306186",
        "25/12/2026 00:48:15|105.00|im_onlinepayment_010000000000 416306186", "25/12/2026 00:49:17|-219.00|prepaidcard_master",
        "25/12/2026 01:35:29|-425.00|im_disablesettle_01000000000029 5204282", "25/12/2026 03:26:53|-259.00|prepaidcard_master",
        "25/12/2026 03:27:03|219.00|prepaidcard_master", "25/12/2026 10:08:32|-292.13|im_onlinepayment_010000000000 415387979",
        "25/12/2026 19:17:36|-20.00|im_disablesettle_01000000000029 5204282", "25/12/2026 21:53:31|-142.00|im_onlinepayment_010000000000 416306186",
    )

    private fun fullTable(merged: Boolean): List<OcrLine> {
        val out = mutableListOf<OcrLine>()
        var y = 407
        for (row in full) {
            val (dt, amt, detail) = row.split("|")
            val parts = detail.split(" ")
            val type = if (amt.startsWith("-")) "เงินออก" else "เงินเข้า"
            val left = if (amt.startsWith("-")) 307 else 400
            val right = if (amt.startsWith("-")) 360 else 453
            if (merged) { out += l("$dt $type", 30, 246, y); out += l("1,000.00 900.00", 740, 892, y) }
            else { out += l(dt, 30, 177, y); out += l(type, 202, 246, y); out += l("1,000.00", 740, 800, y); out += l("900.00", 830, 892, y) }
            out += l(amt, left, right, y)
            parts.forEachIndexed { i, d -> out += l(d, 465, 700, y + i * 24) }
            y += if (parts.size > 1) 58 else 39
        }
        return out
    }

    @Test fun allTwentyTwoRowsGiveSeventeenExpenses() {
        for (merged in listOf(false, true)) {
            val rows = StatementParser.parse(fullTable(merged), LocalDate.of(2026, 12, 25)).filter { !it.refunded }
            // 19 payments out, 3 coming in; the 201.00 and 105.00 paid straight back cancel their payments (-2 out, -2 in).
            assertEquals("merged=$merged", 17 + 1, rows.size) // the 219.00 coming in hours later is still listed as incoming
            assertEquals(17, rows.count { !it.incoming })
            assertEquals(1, rows.count { it.incoming })
        }
    }

    @Test fun the25thHasSevenExpenses() {
        for (merged in listOf(false, true)) {
            val rows = StatementParser.parse(fullTable(merged), LocalDate.of(2026, 12, 25))
                .filter { it.date == LocalDate.of(2026, 12, 25) && !it.incoming && !it.refunded }
            // 8 payments out; the 105.00 was paid straight back, so 7 remain.
            assertEquals("merged=$merged", listOf(4000L, 21900L, 42500L, 25900L, 29213L, 2000L, 14200L), rows.map { it.amountSatang })
        }
    }

    @Test fun theMatcherCountsPaymentsPaidBackPerDay() {
        val rows = StatementParser.parse(fullTable(false), LocalDate.of(2026, 12, 25))
        val r = kotlinx.coroutines.runBlocking { app.expensetracker.importer.StatementMatcher.match(rows) { emptyList() } }
        assertEquals(7, r.items.count { it.date == LocalDate.of(2026, 12, 25) })
        assertEquals(1, r.refundedByDay[LocalDate.of(2026, 12, 25)])
        assertEquals(1, r.refundedByDay[LocalDate.of(2026, 12, 24)])
    }

    /** One row whose minus sign was lost by the OCR is still a payment, because the balance went down. */
    @Test fun aLostMinusSignStillReadsAsMoneyOut() {
        fun row(y: Int, dt: String, amt: String, before: String, after: String) = listOf(
            l(dt, 30, 177, y), l("เงินออก", 202, 246, y), l(amt, 307, 360, y),
            l("prepaidcard_master", 465, 700, y), l(before, 740, 800, y), l(after, 830, 892, y),
        )
        val lines = row(407, "24/12/2026 22:45:32", "188.00", "1,900.00", "1,712.00") +
            row(446, "24/12/2026 23:33:44", "-124.00", "1,712.00", "1,588.00")
        val rows = StatementParser.parse(lines, LocalDate.of(2026, 12, 25))
        assertEquals(listOf(18800L, 12400L), rows.filter { !it.incoming }.map { it.amountSatang })
    }

    private fun messyScan(): List<OcrLine> = javaClass.getResource("/tmn-messy-scan.txt")!!.readText().lines().filter { it.isNotBlank() }.map { ln ->
        val (box, text) = ln.split("\t", limit = 2)
        val (a, b, c, d) = box.split(",").map { it.toInt() }
        OcrLine(text, a, b, c, d)
    }

    /** Made-up rows with the marks a phone really produced: stray "|" before dates and after numbers, and "2.266.36" for "2,266.36". */
    @Test fun aMessyScanGivesEveryPayment() {
        val rows = StatementParser.parse(messyScan(), LocalDate.of(2026, 12, 25)).filter { !it.refunded && !it.incoming }
        assertEquals(
            listOf(5500L, 34250L, 88900L, 13100L, 3500L, 7200L, 19800L, 21600L, 18800L, 12400L),
            rows.filter { it.date == LocalDate.of(2026, 12, 24) }.map { it.amountSatang },
        )
        assertEquals(
            listOf(4500L, 23400L, 41000L, 26500L, 27140L, 2600L, 13700L),
            rows.filter { it.date == LocalDate.of(2026, 12, 25) }.map { it.amountSatang },
        )
    }
}
