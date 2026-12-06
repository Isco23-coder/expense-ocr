package app.expensetracker.model

import app.expensetracker.ocr.OcrLine
import app.expensetracker.ocr.ReceiptReader
import app.expensetracker.ocr.StatementParser
import app.expensetracker.ui.moneyWidth
import app.expensetracker.ui.money
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WalletTest {
    private val ks = Currency.MMK
    private val baht = Currency.THB

    @Test fun kyatAmountHasPrefixAndNoCents() = assertEquals("Ks 45,000", money(4_500_000, ks))
    @Test fun kyatAmountMillions() = assertEquals("Ks 1,666,000", money(166_600_000, ks))
    @Test fun bahtUnchanged() = assertEquals("฿1,250", money(125_000, baht))
    @Test fun negativeKyat() = assertEquals("-Ks 500", money(-50_000, ks))
    @Test fun unknownCodeIsBaht() = assertEquals(baht, Currency.of("???"))
    @Test fun widthIgnoresPrefix() = assertEquals(money(12_345_600, baht).length, moneyWidth(12_345_600))

    // ---- receipts ----
    @Test fun kyatReceiptTotal() {
        val r = ReceiptReader.parse("City Mart\nMilk 2,500\nRice 12,000\nTotal 14,500 Ks\n05/12/2026", ks)
        assertEquals(1_450_000L, r.amountSatang)
        assertTrue(r.looksLikePayment)
    }
    @Test fun bigKyatTotalIsNotDropped() =
        assertEquals(15_000_000L, ReceiptReader.parse("Total\n150000 MMK", ks).amountSatang)
    @Test fun thanksIsNotAKyatCue() = assertTrue(!ReceiptReader.parse("thanks 5", ks).looksLikePayment)

    // Text as it appears on KBZPay's own Play Store screenshots (typed in by hand, not the images):
    // amounts are written "100,000.00 Ks" with the unit after the number and two decimals.
    @Test fun kbzPayTransferScreen() {
        val r = ReceiptReader.parse(
            "Transfer To MAUNG MAUNG\n(******7776)\n100,000.00 Ks\nNotes:Transfer\nOriginal Amount 100000.00 Ks\nPayment Method Balance",
            ks,
        )
        assertEquals(10_000_000L, r.amountSatang)
        assertTrue(r.looksLikePayment)
    }

    @Test fun kbzPayAmountFieldOnNextLine() {
        val r = ReceiptReader.parse("Transfer\nMAUNG MAUNG (******7776)\nAmount (Ks)\n100,000\nAdd Notes(Optional)\nTransfer", ks)
        assertEquals(10_000_000L, r.amountSatang)
    }

    @Test fun maskedAccountDigitsAreNotTheAmount() {
        val r = ReceiptReader.parse("Transfer To MAUNG MAUNG (******7776)\nTotal 3,500.00 Ks", ks)
        assertEquals(350_000L, r.amountSatang)
    }

    // ---- transaction lists ----
    private fun line(t: String, x: Int, y: Int, w: Int = 300) = OcrLine(t, x, y, x + w, y + 40)

    @Test fun kyatListWithoutDecimals() {
        val today = LocalDate.of(2026, 12, 5)
        val rows = StatementParser.parse(
            listOf(
                line("05 December 2026", 45, 100),
                line("Tea shop", 200, 200, 200), line("-Ks 3,500", 800, 200, 200), line("10:15", 250, 260, 90),
                line("Taxi", 200, 380, 100), line("-12,000 Ks", 780, 380, 220), line("09:02", 250, 440, 90),
                line("Salary", 200, 560, 120), line("+Ks 500,000", 780, 560, 220),
            ),
            today, ks,
        )
        assertEquals(listOf(350_000L, 1_200_000L, 50_000_000L), rows.map { it.amountSatang })
        assertEquals(listOf(false, false, true), rows.map { it.incoming })
    }
}
