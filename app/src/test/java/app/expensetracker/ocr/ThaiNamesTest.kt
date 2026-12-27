package app.expensetracker.ocr

import android.graphics.BitmapFactory
import app.cash.paparazzi.Paparazzi
import app.expensetracker.importer.StatementMatcher
import app.expensetracker.model.Category
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Runs the real Thai model over made-up transaction lists, compressed the way the app does it. */
class ThaiNamesTest {
    /** Only for its Android runtime, which decodes the pictures. */
    @get:Rule val android = Paparazzi()

    private fun asset(name: String) = File("src/main/assets/$name")
    private val reader by lazy { ThaiReader(asset("thai-names.ort").readBytes(), asset("thai-names-letters.txt").readLines()) }

    private fun picture(name: String): Pixels {
        val bmp = javaClass.getResourceAsStream("/$name")!!.use { BitmapFactory.decodeStream(it) }
        return Pixels(IntArray(bmp.width * bmp.height).also { bmp.getPixels(it, 0, bmp.width, 0, 0, bmp.width, bmp.height) }, bmp.width, bmp.height)
    }

    /** What ML Kit gives for the picture: the right places, but noise for every Thai name. */
    private val lines = listOf(
        OcrLine("05 December 2026", 37, 158, 283, 188),
        OcrLine("Grab", 166, 274, 232, 305),
        OcrLine("18:13", 205, 323, 268, 353),
        OcrLine("-฿ 213.00", 720, 274, 850, 305),
        OcrLine("Su nudi", 166, 449, 447, 479),
        OcrLine("16:56", 205, 497, 268, 527),
        OcrLine("-฿ 112.00", 721, 449, 850, 479),
        OcrLine("Su nudi", 166, 623, 288, 653),
        OcrLine("16:50", 205, 672, 268, 702),
        OcrLine("-฿ 5.00", 753, 623, 850, 653),
        OcrLine("Su nudi", 166, 798, 360, 828),
        OcrLine("16:49", 205, 846, 268, 876),
        OcrLine("-฿ 953.50", 720, 798, 850, 828),
        OcrLine("Su nudi", 166, 972, 495, 1002),
        OcrLine("16:20", 205, 1020, 268, 1051),
        OcrLine("+฿ 65.00", 728, 972, 850, 1002),
        OcrLine("Su nudi", 166, 1146, 398, 1176),
        OcrLine("16:12", 205, 1195, 268, 1225),
        OcrLine("-฿ 65.00", 736, 1146, 850, 1176),
        OcrLine("Transfer to MISS ANYA K***", 166, 1321, 583, 1351),
        OcrLine("15:51", 205, 1369, 268, 1399),
        OcrLine("-฿ 830.00", 720, 1321, 850, 1351),
        OcrLine("Black Coffee", 166, 1495, 342, 1525),
        OcrLine("14:01", 205, 1543, 268, 1574),
        OcrLine("-฿ 188.00", 720, 1495, 850, 1525),
        OcrLine("Su nudi", 166, 1669, 462, 1700),
        OcrLine("13:20", 205, 1718, 268, 1748),
        OcrLine("-฿ 74.00", 736, 1669, 850, 1700),
    )

    private fun listing(seen: List<OcrLine>, name: String) =
        ThaiNames.apply(reader, picture(name), StatementParser.read(seen, LocalDate.of(2026, 12, 6)))

    /** Names without tone marks, the only part the reader may get wrong. */
    private fun bare(l: Listing) = l.rows.map { r -> r.name.filter { it !in '\u0E47'..'\u0E4E' && it != ' ' } }

    private val expected = listOf(
        "Grab", "ร้าน ข้าวมันไก่เจ๊หมวย", "ลาดพร้าว", "บิ๊กซี พระราม 4", "คืนเงิน ชานมไข่มุก พันธุ์ดี", "ชานมไข่มุก พันธุ์ดี",
        "Transfer to MISS ANYA K***", "Black Coffee", "โลตัส Go Fresh บางนา",
    ).map { n -> n.filter { it !in '\u0E47'..'\u0E4E' && it != ' ' } }

    private fun check(l: Listing) {
        println(l.rows.map { it.name })
        assertEquals(expected[1], bare(l)[1])
        assertTrue("${bare(l)}", bare(l).zip(expected).count { (a, b) -> a == b } >= 8)
        // English names keep exactly what ML Kit read.
        assertEquals(listOf("Grab", "Transfer to MISS ANYA K***", "Black Coffee"), listOf(0, 6, 7).map { l.rows[it].name })
        assertEquals(listOf(Category.FOOD, Category.SHOPPING, Category.SHOPPING), listOf(1, 3, 8).map { l.rows[it].category })
    }

    @Test fun readsThaiNamesInALightList() = check(listing(lines, "thai-list-light.jpg"))
    @Test fun readsThaiNamesInADarkList() = check(listing(lines, "thai-list-dark.jpg"))
    @Test fun findsNamesTheRecogniserSawNothingOf() = check(listing(lines.filter { it.text != "Su nudi" }, "thai-list-light.jpg"))

    @Test fun aThaiRefundCancelsItsPayment() {
        val r = runBlocking { StatementMatcher.match(listing(lines, "thai-list-light.jpg").rows) { emptyList() } }
        assertEquals(8 - 1, r.items.size)
        assertEquals(emptyList<String>(), r.items.mapNotNull { it.hint })
        assertEquals(1, r.refundedByDay.values.sum())
    }

    @Test fun anEmptyPlaceIsLeftAlone() {
        val white = Pixels(IntArray(886 * 1920) { -1 }, 886, 1920)
        val before = StatementParser.read(lines, LocalDate.of(2026, 12, 6))
        assertEquals(before.rows, ThaiNames.apply(reader, white, before).rows)
    }

    @Test fun thaiWordsForMoneyBackAreUnderstood() {
        assertTrue(listOf("คืนเงิน", "เงินคืน Grab", "ยกเลิก-ร้านข้าว", "คืนเงินจากร้านอิ่มสุข").all(Refunds::isVoid))
        assertTrue(listOf("ร้านข้าว", "โอนเงินให้ สมชาย", "รับเงินจาก สมชาย").none(Refunds::isVoid))
        assertTrue(Refunds.isTransfer("รับเงินจาก สมชาย"))
    }
}
