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
        val rows = StatementParser.parse(table(), LocalDate.of(2026, 12, 25))
        // 6 payments out, minus the 201.00 that came straight back = 6 rows
        assertEquals(listOf(6000L, 36725L, 12700L, 6900L, 42500L), rows.map { it.amountSatang })
        assertEquals(listOf("14:12", "14:48", "18:06", "18:11", "01:35"), rows.map { it.time })
        assertEquals(LocalDate.of(2026, 12, 24), rows[0].date) // not the 1 Dec in the statement range
        assertEquals(LocalDate.of(2026, 12, 25), rows[4].date)
        assertEquals(listOf("Online payment", "Online payment", "PromptPay transfer", "Card payment", "Online payment"), rows.map { it.name })
        assertTrue(rows.none { it.incoming })
    }

    @Test fun aRefundThatCameBackCancelsTheOriginal() {
        val rows = StatementParser.parse(table(), LocalDate.of(2026, 12, 25))
        assertTrue(rows.none { it.amountSatang == 20100L })
    }

    @Test fun overlappingScreenshotsGiveTheSameRows() {
        val a = StatementParser.parse(table(), LocalDate.of(2026, 12, 25))
        val b = StatementParser.parse(table().map { it.copy(top = it.top + 28, bottom = it.bottom + 28) }, LocalDate.of(2026, 12, 25))
        assertEquals(a, b)
    }
}
