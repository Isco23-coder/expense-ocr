package app.expensetracker.export

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import app.expensetracker.data.Expense
import app.expensetracker.model.Category
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Rule
import org.junit.Test

/** Draws the PDF pages on screen, with fixed dates so the pictures only change when the layout does. */
class ReportShotTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_6, showSystemUi = false)

    private val month = YearMonth.of(2026, 12)
    private fun sample(n: Int) = (0 until n).map { i ->
        val cat = Category.entries[i % 6]
        Expense(
            id = i + 1L, amountSatang = (i * 7919L % 1500 + 25) * 100, category = cat.name,
            epochDay = LocalDate.of(2026, 12, 1 + i % 28).toEpochDay(), createdAt = i * 1000L,
            note = listOf("LINE MAN", "Café Amazon", "Grab", "ร้านกาแฟ", "Lotus's — weekly shop with a deliberately very long note to test cutting it off", "")[i % 6],
        )
    }

    private fun page(report: MonthReport, i: Int) = paparazzi.snapshot(name = "page${i + 1}") {
        Canvas(Modifier.size(411.dp, (411f * MonthReport.H / MonthReport.W).dp)) { drawIntoCanvas { val k = size.width / MonthReport.W; it.nativeCanvas.scale(k, k); report.draw(it.nativeCanvas, i) } }
    }

    @Test fun report() {
        val r = MonthReport(month, sample(70), madeOn = LocalDate.of(2026, 12, 31))
        repeat(r.pageCount) { page(r, it) }
    }
}
