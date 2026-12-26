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
}
