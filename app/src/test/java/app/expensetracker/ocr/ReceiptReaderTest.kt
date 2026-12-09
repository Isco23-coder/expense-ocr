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

    // A TrueMoney card payment: the amount is alone at the top, with no "Total" label anywhere.
    private fun cardSlip(amount: String) = listOf(
        line(amount, 415, 285, 250),
        line("WWW.2C2P.COM*2C2P BOLT", 237, 455, 610), line("BANGKOK", 237, 520, 215), line("THA", 537, 520, 85),
        line("Card number", 100, 665, 240), line("xxxx-8166", 797, 665, 180),
        line("Transaction date", 100, 782, 300), line("09 Dec 2026 18:05:20", 575, 782, 405),
        line("Transaction ID", 100, 867, 260), line("50061444318116", 673, 867, 307),
        line("Location", 100, 985, 160), line("No data", 838, 985, 140),
    )

    private fun readCard(amount: String) = ReceiptReader.parse(scan(cardSlip(amount)))

    @Test fun cardSlipAmountAloneAtTheTop() {
        val r = readCard("฿ 54.00")
        assertEquals(5_400L, r.amountSatang)
        assertTrue(r.looksLikePayment)
    }

    @Test fun roundFontZerosReadAsLetters() {
        for (shown in listOf("฿ 54.OO", "฿ 54.0O", "฿ 54.O0", "B 54.OO", "B54.OO"))
            assertEquals(shown, 5_400L, readCard(shown).amountSatang)
    }

    @Test fun commaForThePointAndNoDecimals() {
        for (shown in listOf("฿ 54,00", "฿ 54", "54.00", "Ɓ 54.00"))
            assertEquals(shown, 5_400L, readCard(shown).amountSatang)
    }

    @Test fun fixDigitsLeavesOtherTextAlone() {
        assertEquals("Order O261208193326501", ReceiptReader.fixDigits("Order O261208193326501"))
        assertEquals("1,250 Ks", ReceiptReader.fixDigits("1,250 Ks"))
        assertEquals("09 Dec 2026 18:05:20", ReceiptReader.fixDigits("09 Dec 2026 18:05:20"))
        assertEquals("Total 1,250.00", ReceiptReader.fixDigits("Total 1,25O.OO"))
    }

    // The amount is printed in much bigger type than anything else; no label, nothing else to go on.
    private fun big(t: String, x: Int, y: Int, w: Int = 300, h: Int = 90) = OcrLine(t, x, y - h / 2, x + w, y + h / 2)

    @Test fun biggestAmountOnTheScreenWins() {
        val lines = cardSlip("").filter { it.text.isNotEmpty() } + big("฿ 54.00", 415, 285, 250) +
            line("Balance 5,000.00", 100, 1100, 300)
        assertEquals(5_400L, ReceiptReader.parse(scan(lines)).amountSatang)
    }

    @Test fun bigTextWithoutAnAmountIsIgnored() {
        val lines = cardSlip("฿ 54.00") + big("7-ELEVEN", 100, 120, 300)
        assertEquals(5_400L, ReceiptReader.parse(scan(lines)).amountSatang)
    }

    @Test fun noBigTextFallsBackToTheText() {
        // Everything the same size: the old reading still decides.
        assertEquals(12_000L, ReceiptReader.parse(scan(listOf(
            line("Cafe", 60, 100), line("Latte", 60, 200), line("Total", 60, 300), line("120.00", 700, 300, 120), line("Thanks", 60, 400),
        ))).amountSatang)
    }
}
