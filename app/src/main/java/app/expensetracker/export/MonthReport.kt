package app.expensetracker.export

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import app.expensetracker.data.Expense
import app.expensetracker.model.Category
import app.expensetracker.model.Currency
import app.expensetracker.ui.money
import app.expensetracker.ui.epochToDate
import app.expensetracker.ui.fullTitle
import app.expensetracker.ui.shortLabel
import java.time.LocalDate
import java.time.YearMonth

/**
 * A printable A4 summary of one month: total, spending by category, then every expense.
 * Drawing is separate from the PDF file so it can be checked on screen.
 */
class MonthReport(private val month: YearMonth, items: List<Expense>, private val currency: Currency = Currency.THB, private val madeOn: LocalDate = LocalDate.now()) {
    companion object {
        const val W = 595
        const val H = 842
        private const val M = 40f
        private const val ROW = 19f
        private const val FOOT = 36f
        private val INK = Color.rgb(22, 24, 28)
        private val MUTED = Color.rgb(110, 116, 126)
        private val RULE = Color.rgb(222, 225, 230)
        private val ACCENT = Color.rgb(58, 120, 20)
    }

    private val rows = items.sortedWith(compareBy({ it.epochDay }, { it.createdAt }))
    private val total = rows.sumOf { it.amountSatang }
    private val byCategory = rows.groupBy { Category.of(it.category) }
        .map { (c, l) -> Triple(c, l.size, l.sumOf { it.amountSatang }) }
        .sortedByDescending { it.third }

    // Where the expense table starts on page one: below the category block.
    private val tableTop = 206f + ROW * byCategory.size + 34f
    private val laterTop = M + 10f
    /** Rows that fit below a table header, leaving room for the footer and the closing total. */
    private fun rowsFit(top: Float) = ((H - FOOT - 2 * ROW - (top + 2 * ROW)) / ROW).toInt().coerceAtLeast(1)
    private val firstPageRows = rowsFit(tableTop)
    private val laterPageRows = rowsFit(laterTop)

    /** The first expense on each page. */
    private val starts: List<Int> = buildList {
        add(0)
        var at = firstPageRows
        while (at < rows.size) { add(at); at += laterPageRows }
    }
    val pageCount get() = starts.size

    private fun paint(size: Float, color: Int = INK, bold: Boolean = false, align: Paint.Align = Paint.Align.LEFT) =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size; this.color = color; textAlign = align
            typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }

    private fun Canvas.line(y: Float) = drawLine(M, y, W - M, y, Paint().apply { color = RULE; strokeWidth = 0.8f })

    fun draw(canvas: Canvas, page: Int) {
        canvas.drawColor(Color.WHITE)
        val right = W - M
        var y: Float
        if (page == 0) {
            canvas.drawText("SLIPSNAP · EXPENSE REPORT", M, 60f, paint(9f, MUTED, bold = true))
            canvas.drawText(month.fullTitle(), M, 96f, paint(26f, bold = true))
            canvas.drawText("Total spent", M, 134f, paint(10f, MUTED))
            canvas.drawText(money(total, currency), M, 166f, paint(30f, ACCENT, bold = true))
            val facts = "${rows.size} ${if (rows.size == 1) "expense" else "expenses"} · ${rows.map { it.epochDay }.toSet().size} days with spending"
            canvas.drawText(facts, right, 166f, paint(10f, MUTED, align = Paint.Align.RIGHT))
            y = 166f + 34f
            canvas.drawText("BY CATEGORY", M, y, paint(8.5f, MUTED, bold = true))
            canvas.line(y + 6f)
            y += 6f + ROW
            byCategory.forEach { (c, n, sum) ->
                canvas.drawText(c.label, M, y, paint(11f))
                canvas.drawText("$n", M + 190f, y, paint(11f, MUTED, align = Paint.Align.RIGHT))
                canvas.drawText(money(sum, currency), right - 60f, y, paint(11f, align = Paint.Align.RIGHT))
                canvas.drawText("${if (total > 0) Math.round(sum * 100.0 / total) else 0}%", right, y, paint(11f, MUTED, align = Paint.Align.RIGHT))
                y += ROW
            }
            y = tableTop
        } else {
            y = laterTop
        }
        // Table header
        canvas.drawText("EXPENSES", M, y, paint(8.5f, MUTED, bold = true))
        canvas.drawText("DATE", M, y + ROW - 4f, paint(8.5f, MUTED, bold = true))
        canvas.drawText("CATEGORY", M + 70f, y + ROW - 4f, paint(8.5f, MUTED, bold = true))
        canvas.drawText("NOTE", M + 160f, y + ROW - 4f, paint(8.5f, MUTED, bold = true))
        canvas.drawText("AMOUNT", right, y + ROW - 4f, paint(8.5f, MUTED, bold = true, align = Paint.Align.RIGHT))
        y += ROW + 2f
        canvas.line(y)
        y += ROW - 4f

        val from = starts[page]
        val to = if (page + 1 < starts.size) starts[page + 1] else rows.size
        val noteWidth = right - 110f - (M + 160f)
        val text = paint(10f); val dim = paint(10f, MUTED); val amt = paint(10f, align = Paint.Align.RIGHT)
        for (i in from until to) {
            val e = rows[i]
            canvas.drawText(epochToDate(e.epochDay).shortLabel(), M, y, text)
            canvas.drawText(Category.of(e.category).label, M + 70f, y, text)
            canvas.drawText(fit(e.note.replace('\n', ' '), dim, noteWidth), M + 160f, y, dim)
            canvas.drawText(money(e.amountSatang, currency), right, y, amt)
            y += ROW
        }
        if (page == starts.lastIndex) {
            canvas.line(y - ROW + 8f)
            canvas.drawText("Total", M, y + 4f, paint(11f, bold = true))
            canvas.drawText(money(total, currency), right, y + 4f, paint(11f, bold = true, align = Paint.Align.RIGHT))
        }
        val foot = paint(8.5f, MUTED)
        canvas.drawText("Made with SlipSnap · $madeOn", M, H - 24f, foot)
        canvas.drawText("Page ${page + 1} of $pageCount", right, H - 24f, paint(8.5f, MUTED, align = Paint.Align.RIGHT))
    }

    private fun fit(s: String, p: Paint, width: Float): String {
        if (s.isEmpty() || p.measureText(s) <= width) return s
        val n = p.breakText(s, true, width - p.measureText("…"), null)
        return s.take(n).trimEnd() + "…"
    }
}
