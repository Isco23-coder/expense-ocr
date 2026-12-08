package app.expensetracker.ocr

import app.expensetracker.model.Currency
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiptReaderTest {
    private fun line(t: String, x: Int, y: Int, w: Int = 260) = OcrLine(t, x, y - 18, x + w, y + 18)

    // A TrueMoney payment slip: labels in the left column, values in the right one. The recogniser
    // hands over the whole label column first and then the whole value column.
    private val labels = listOf(
        "Payment method", "Transaction date", "Order ID", "Transaction ID", "ISV Transaction ID",
        "Biller ID", "Ref1", "Ref2", "Total amount", "Location",
    )
    private val values = listOf(
        "Wallet", "08 Dec 2026 19:33:29", "O261208193326501TMUY8", "2612081933293484XKZW",
        "APF261208193326P3043J52", "O1", "010753600031501", "KB000002148977", "EMPKB000002148977001",
    )
    private fun slip(total: String, merchantAmount: String = "") = buildList {
        val ys = listOf(676, 732, 788, 844, 900, 1012, 1068, 1124, 1201, 1277)
        labels.forEachIndexed { i, l -> add(line(l, 175, ys[i], 200)) }
        add(line("Wallet", 680, 676, 70)); add(line("08 Dec 2026 19:33:29", 490, 732))
        add(line("O261208193326501TMUY8", 430, 788)); add(line("2612081933293484XKZW", 440, 844))
        add(line("APF261208193326P3043J52", 410, 900, 340)); add(line("O1", 720, 936, 30))
        add(line("010753600031501", 520, 1012)); add(line("KB000002148977", 530, 1068)); add(line("EMPKB000002148977001", 440, 1124))
        add(line(total, 640, 1201, 110)); add(line("No data", 655, 1277, 95))
        if (merchantAmount.isNotEmpty()) add(line(merchantAmount, 265, 583, 130))
    }

    private fun scan(lines: List<OcrLine>): ReceiptReader.Scan {
        val left = lines.filter { it.left < 300 }.sortedBy { it.top }
        val right = lines.filter { it.left >= 300 }.sortedBy { it.top }
        return ReceiptReader.Scan((left + right).joinToString("\n") { it.text }, lines)
    }

    @Test fun trueMoneySlipTotalNotTheIdDigits() {
        val r = ReceiptReader.parse(scan(slip("฿ 499.03", "฿ 499.03")))
        assertEquals(49_903L, r.amountSatang)
        assertTrue(r.looksLikePayment)
    }

    @Test fun symbolReadAsLetter() = assertEquals(49_903L, ReceiptReader.parse(scan(slip("B 499.03"))).amountSatang)

    @Test fun symbolMissingEntirely() = assertEquals(49_903L, ReceiptReader.parse(scan(slip("499.03"))).amountSatang)

    @Test fun textAloneNeverTakesDigitsFromAnId() {
        val r = ReceiptReader.parse(scan(slip("B 499.03")).text)
        assertEquals(49_903L, r.amountSatang)
    }

    @Test fun idDigitsAreNotAmountsEvenWithNoTotalLine() {
        val r = ReceiptReader.parse("Transaction ID\nAPF261208193326P3043J52\nTotal\n120.00")
        assertEquals(12_000L, r.amountSatang)
    }

    @Test fun totalOnTheRowBeatsAnItemPrice() {
        val lines = listOf(
            line("Milk", 60, 300, 100), line("2,500", 700, 300, 120),
            line("Rice", 60, 360, 100), line("12,000", 690, 360, 130),
            line("Subtotal", 60, 440, 160), line("14,500", 690, 440, 130),
            line("Total", 60, 500, 120), line("14,500 Ks", 640, 500, 180),
        )
        assertEquals(1_450_000L, ReceiptReader.parse(ReceiptReader.Scan(lines.joinToString("\n") { it.text }, lines), Currency.MMK).amountSatang)
    }

    @Test fun currencyGluedToTheNumberStillCounts() =
        assertEquals(125_000L, ReceiptReader.parse("Total\nTHB1,250.00").amountSatang)
}
