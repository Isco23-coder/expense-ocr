package app.expensetracker.ocr

import app.expensetracker.model.Category
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StatementParserTest {
    private val today = LocalDate.of(2026, 12, 5)

    // Text lines as the recogniser returns them for a TrueMoney "Transaction" screenshot
    // (1080 px wide): names on the left, amounts on the right, times under the names.
    private fun line(t: String, x: Int, y: Int, w: Int = 300) = OcrLine(t, x, y, x + w, y + 40)

    private val trueMoney = listOf(
        line("Transaction", 420, 140), line("Share", 930, 140, 100),
        line("All", 90, 290, 60), line("Transfer/Receive", 240, 290),
        line("05 December 2026", 45, 430), line("Today", 930, 430, 100),
        line("Grab", 200, 565, 100), line("-฿ 25.00", 870, 565, 160), line("01:27", 250, 630, 90),
        line("Transfer to NARIN P***", 200, 780, 450), line("-฿ 105.00", 850, 780, 180), line("O 00:40", 210, 845, 130),
        line("04 December 2026", 45, 970), line("Yesterday", 860, 970, 170),
        line("7-ELEVEN", 200, 1110, 160), line("-B 222.00", 850, 1110, 180), line("22:52", 250, 1175, 90),
        line("Transfer to Mr. Anan K***", 200, 1325, 480), line("-฿ 80.00", 870, 1325, 160), line("22:46", 250, 1390, 90),
        line("Grab", 200, 1540, 100), line("-8 26.00", 870, 1540, 160), line("22:32", 250, 1605, 90),
        line("Grab", 200, 1750, 100), line("-฿ 150.00", 850, 1750, 180), line("17:11", 250, 1815, 90),
        line("LINE MAN", 200, 1960, 180), line("-฿ 89.00", 870, 1960, 160), line("11:19", 250, 2025, 90),
        line("iBanking Bank Of Ayudhaya", 200, 2170, 520), line("+฿ 5,000.00", 790, 2170, 240), line("11:19", 250, 2235, 90),
    )

    @Test fun readsEveryRow() {
        val rows = StatementParser.parse(trueMoney, today)
        assertEquals(8, rows.size)
        val d5 = LocalDate.of(2026, 12, 5)
        val d4 = LocalDate.of(2026, 12, 4)
        assertEquals(StatementRow(d5, "01:27", "Grab", 2500, false, Category.TRANSPORT), rows[0])
        assertEquals(StatementRow(d5, "00:40", "Transfer to NARIN P***", 10500, false, null), rows[1])
        assertEquals(StatementRow(d4, "22:52", "7-ELEVEN", 22200, false, Category.FOOD), rows[2])
        assertEquals(8000L, rows[3].amountSatang)
        assertEquals(2600L, rows[4].amountSatang)
        assertEquals(15000L, rows[5].amountSatang)
        assertEquals(Category.FOOD, rows[6].category)
        assertEquals(500000L, rows[7].amountSatang)
        assertTrue(rows[7].incoming)
        assertEquals(d4, rows[7].date)
    }

    @Test fun nameAndAmountOnOneLine() {
        val rows = StatementParser.parse(
            listOf(line("05 Dec 2026", 40, 100), line("Grab -฿ 25.00", 200, 200, 800), line("01:27", 250, 260, 90)),
            today,
        )
        assertEquals(1, rows.size)
        assertEquals("Grab", rows[0].name)
        assertEquals("01:27", rows[0].time)
    }

    @Test fun aSlipIsNotAList() {
        val slip = listOf(line("Transfer successful", 100, 100), line("05 Dec 2026 01:27", 100, 160), line("Amount", 100, 400), line("฿ 25.00", 700, 400))
        assertTrue(StatementParser.parse(slip, today).isEmpty())
    }

    @Test fun unrelatedPicture() {
        assertTrue(StatementParser.parse(listOf(line("Happy birthday!", 100, 100), line("see you at 7:30", 100, 200)), today).isEmpty())
        assertEquals(false, ReceiptReader.parse("Happy birthday!\nsee you at 7:30").looksLikePayment)
        assertEquals(true, ReceiptReader.parse("Transfer successful\n05 Dec 2026\nAmount 25.00 THB").looksLikePayment)
    }

    /** The wallet's list after two cancelled rides: grey "Voided" lines carry the money back. */
    @Test fun readsVoidedLinesAsMoneyBack() {
        val rows = StatementParser.parse(listOf(
            line("05 December 2026", 45, 430),
            line("WWW.2C2P.COM*2C2P BOLT BA...", 200, 565, 630), line("-฿ 112.00", 850, 565, 180), line("16:20", 250, 630, 90),
            line("Voided : WWW.2C2P.COM*2C2P ...", 200, 780, 630), line("+฿ 261.00", 840, 780, 190), line("16:07", 250, 845, 90),
            line("Voided : WWW.2C2P.COM*2C2P ... -฿ 223.00", 200, 990, 830), line("15:49", 250, 1055, 90),
            line("WWW.2C2P.COM*2C2P BOLT BA...", 200, 1200, 630), line("-฿ 261.00", 850, 1200, 180), line("15:49", 250, 1265, 90),
        ), today)
        assertEquals(listOf(false, true, true, false), rows.map { it.incoming })
        assertEquals(listOf("16:20", "16:07", "15:49", "15:49"), rows.map { it.time })
    }

    /** From the picture to the result: logos read as text, Thai names as noise, and "Grab - Refund". */
    @Test fun aRefundedRideIsNotCountedFromTheScreenshotOn() {
        fun l(t: String, a: Int, b: Int, c: Int, d: Int) = OcrLine(t, a, b, c, d)
        val lines = listOf(
            l("Transaction", 355, 115, 568, 152), l("Share", 794, 118, 882, 150),
            l("05 December 2026", 38, 236, 320, 268), l("Yesterday", 742, 236, 884, 270),
            l("Grab", 50, 374, 124, 404), l("Grab", 174, 350, 252, 384), l("-฿ 213.00", 737, 350, 884, 382), l("18:13", 216, 408, 283, 434),
            l("Grab", 50, 556, 124, 586), l("Grab - Refund", 174, 532, 394, 566), l("+฿ 207.00", 722, 532, 884, 564), l("17:55", 216, 590, 284, 616),
            l("Grab", 50, 738, 124, 768), l("Grab", 174, 714, 252, 748), l("-B 207.00", 728, 714, 884, 746), l("17:50", 190, 772, 287, 798),
            l("Su nudi", 174, 890, 570, 934), l("-฿ 112.00", 742, 896, 884, 928), l("16:56", 216, 954, 288, 980),
            l("douuv", 174, 1078, 280, 1114), l("-฿ 5.00", 769, 1078, 884, 1110), l("16:50", 216, 1136, 290, 1162),
            l("Transfer to MISS A T***", 174, 1624, 676, 1658), l("-฿ 830.00", 736, 1624, 884, 1656), l("15:51", 216, 1682, 282, 1708),
        )
        val rows = StatementParser.parse(lines, today)
        assertEquals(listOf("Grab", "Grab - Refund", "Grab"), rows.take(3).map { it.name })
        val r = kotlinx.coroutines.runBlocking { app.expensetracker.importer.StatementMatcher.match(rows) { emptyList() } }
        assertEquals(listOf(21300L, 11200L, 500L, 83000L), r.items.map { it.amountSatang })
        assertEquals(1, r.refundedByDay.values.sum())
    }

    /** A ride at 17:50 and its return at 17:55, with the return's amount as the recogniser gave it. */
    private fun ride(name: String, vararg amount: OcrLine) = listOf(
        line("05 December 2026", 45, 430),
        line("Grab", 200, 565, 100), line("-฿ 213.00", 850, 565, 180), line("18:13", 250, 630, 90),
        line(name, 200, 780, 250), *amount, line("17:55", 250, 845, 90),
        line("Grab", 200, 990, 100), line("-฿ 207.00", 850, 990, 180), line("17:50", 250, 1055, 90),
    )
    private fun result(lines: List<OcrLine>) = kotlinx.coroutines.runBlocking {
        app.expensetracker.importer.StatementMatcher.match(StatementParser.parse(lines, today)) { emptyList() }
    }

    @Test fun aSignReadApartFromItsAmountStillCounts() {
        val cases = listOf(
            arrayOf(line("+", 820, 780, 20), line("฿ 207.00", 850, 780, 180)),
            arrayOf(line("+฿", 820, 780, 50), line("207.00", 890, 780, 140)),
            arrayOf(line("+ ฿ 207.00", 820, 780, 210)),
            arrayOf(OcrLine("+", 820, 795, 838, 812), line("B 207.00", 850, 780, 180)),
        )
        for (c in cases) {
            // No refund wording at all: the plus and the equal amount are enough.
            val r = result(ride("Grab", *c))
            assertEquals(c.joinToString { it.text }, listOf(21300L), r.items.map { it.amountSatang })
            assertEquals(1, r.refundedByDay.values.sum())
        }
        assertEquals(listOf(21300L), result(ride("Grab +", line("฿ 207.00", 850, 780, 180))).items.map { it.amountSatang })
    }

    @Test fun aMinusReadApartIsStillAPayment() {
        val rows = StatementParser.parse(ride("LINE MAN", line("-", 820, 780, 20), line("฿ 90.00", 850, 780, 180)), today)
        assertEquals(StatementRow(LocalDate.of(2026, 12, 5), "17:55", "LINE MAN", 9000, false, Category.FOOD), rows[1])
        assertEquals(3, rows.size)
    }

    @Test fun aLostSignIsNeverGuessed() {
        for (text in listOf("฿ 207.00", "tB 207.00")) {
            // With the wording, it is a refund whatever the sign.
            assertEquals(listOf(21300L), result(ride("Grab - Refund", line(text, 850, 780, 180))).items.map { it.amountSatang })
            // Without it, both lines are shown but neither is ticked.
            val r = result(ride("Grab", line(text, 850, 780, 180)))
            assertEquals(listOf(21300L, 20700L, 20700L), r.items.map { it.amountSatang })
            assertEquals(listOf(false, true, true), r.items.map { it.hint != null })
        }
        // A total at the top has no time under it, so it is not a row.
        assertEquals(3, StatementParser.parse(ride("Grab", line("+฿ 207.00", 850, 780, 180)) + line("฿ 1,540.00", 850, 300, 180), today).size)
    }

    @Test fun plusAndMinusFarApartInTheListAreStillPaired() {
        val lines = listOf(
            line("05 December 2026", 45, 430),
            line("Grab", 200, 565, 100), line("+฿ 207.00", 850, 565, 180), line("21:40", 250, 630, 90),
            line("LINE MAN", 200, 780, 180), line("-฿ 90.00", 850, 780, 180), line("19:00", 250, 845, 90),
            line("04 December 2026", 45, 970),
            line("Grab", 200, 1110, 100), line("-฿ 207.00", 850, 1110, 180), line("17:50", 250, 1175, 90),
        )
        val r = result(lines)
        assertEquals(listOf(null, "Maybe refunded 5 Dec 21:40"), r.items.map { it.hint })
    }

    @Test fun aPaymentWithoutAReadableAmountIsReported() {
        val d5 = LocalDate.of(2026, 12, 5)
        val clock = line("00:18", 30, 44, 80)
        assertEquals(emptyList<UnreadLine>(), StatementParser.read(trueMoney + clock, today).unread)
        val lost = trueMoney.filter { it.text != "-฿ 105.00" } + clock
        assertEquals(listOf(UnreadLine(d5, "00:40")), StatementParser.read(lost, today).unread)
        assertEquals(7, StatementParser.read(lost, today).rows.size)
    }
}
