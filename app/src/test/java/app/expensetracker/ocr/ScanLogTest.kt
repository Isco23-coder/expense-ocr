package app.expensetracker.ocr

import app.expensetracker.model.Currency
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanLogTest {
    @Test fun logHasWhatWasReadAndWhereIt_Sat() {
        val lines = listOf(OcrLine("฿ 54.00", 415, 265, 665, 305), OcrLine("Card number", 100, 645, 340, 685))
        val scan = ReceiptReader.Scan("฿ 54.00\nCard number", lines)
        val text = ScanLog.format(scan, ReceiptReader.parse(scan), Currency.THB, "1.7.2")
        assertTrue(text.startsWith("SlipSnap 1.7.2 · THB"))
        assertTrue(text.contains("amount=5400"))
        assertTrue(text.contains("415,265,665,305\t฿ 54.00"))
        assertTrue(text.contains("--- plain text ---"))
    }
}
