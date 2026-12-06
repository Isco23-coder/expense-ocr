package app.expensetracker.ocr

import app.expensetracker.model.Category
import app.expensetracker.model.Currency
import java.time.LocalDate

/** One line of recognised text and where it sits on the picture (pixels). */
data class OcrLine(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val centerY get() = (top + bottom) / 2
    val height get() = (bottom - top).coerceAtLeast(1)
}

/** One row of a wallet or bank transaction list. */
data class StatementRow(
    val date: LocalDate?,
    val time: String?,
    val name: String,
    val amountSatang: Long,
    /** Money coming in (+฿): not an expense. */
    val incoming: Boolean,
    val category: Category?,
)

/**
 * Reads a screenshot of a transaction LIST (TrueMoney "Transaction", K PLUS / Krungsri
 * statements…): date headers such as "05 December 2026", and under each, rows with a name,
 * a time and a signed amount such as "-฿ 25.00". Rows are rebuilt from the position of each
 * piece of text, because the recogniser returns the name column and the amount column apart.
 */
object StatementParser {

    // "-฿ 25.00", "+฿ 5,000.00", "- 25.00". OCR sometimes reads ฿ as B or as "8 ".
    private val bahtAmountRe =
        Regex("""([+\-−–])\s*(?:[฿Bbß]\s*|8\s+)?(\d{1,3}(?:,\d{3})+|\d{1,7})\.(\d{2})\s*(?:THB|บาท)?\s*$""")
    // Kyat has no cents in daily use, so "-Ks 4,500" and "- 4,500 Ks" both count.
    private val kyatAmountRe =
        Regex("""([+\-−–])\s*(?:Ks\.?\s*|MMK\s*)?(\d{1,3}(?:,\d{3})+|\d{1,9})(?:\.(\d{2}))?\s*(?:Ks|MMK|ကျပ်)?\s*$""", RegexOption.IGNORE_CASE)
    private val timeRe = Regex("""(?<![\d:])([01]?\d|2[0-3])[.:]([0-5]\d)(?![\d:])""")
    private val months = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
    private val wordDateRe = Regex("""(\d{1,2})\s*([A-Za-z]{3,9})\.?,?\s*(\d{4}|\d{2})\b""")
    private val numDateRe = Regex("""\b(\d{1,2})[/.\-](\d{1,2})[/.\-](\d{2,4})\b""")

    private fun dateOf(text: String): LocalDate? {
        wordDateRe.find(text)?.let { m ->
            val mi = months.indexOf(m.groupValues[2].take(3).lowercase())
            if (mi >= 0) runCatching {
                return LocalDate.of(ReceiptReader.year(m.groupValues[3]), mi + 1, m.groupValues[1].toInt())
            }
        }
        numDateRe.find(text)?.let { m ->
            runCatching {
                return LocalDate.of(ReceiptReader.year(m.groupValues[3]), m.groupValues[2].toInt(), m.groupValues[1].toInt())
            }
        }
        return null
    }

    private fun isTime(t: String) = t.length <= 12 && timeRe.containsMatchIn(t) && dateOf(t) == null

    /** Returns the rows, or an empty list when the picture is not a transaction list. */
    fun parse(lines: List<OcrLine>, today: LocalDate = LocalDate.now(), currency: Currency = Currency.THB): List<StatementRow> {
        val amountRe = if (currency == Currency.MMK) kyatAmountRe else bahtAmountRe
        val sorted = lines.filter { it.text.isNotBlank() }.sortedBy { it.centerY }
        val amounts = sorted.mapNotNull { l -> amountRe.find(l.text.trim())?.let { l to it } }
        if (amounts.isEmpty()) return emptyList()

        val headers = sorted.mapNotNull { l ->
            val t = l.text.trim()
            if (amountRe.containsMatchIn(t) || t.length > 30) return@mapNotNull null
            val d = dateOf(t) ?: when (t.lowercase()) {
                "today" -> today
                "yesterday" -> today.minusDays(1)
                else -> null
            }
            d?.takeIf { !it.isAfter(today) }?.let { l to it }
        }
        val used = amounts.map { it.first }.toSet() + headers.map { it.first }.toSet()

        val rows = amounts.map { (line, m) ->
            val h = line.height
            val before = line.text.substring(0, line.text.indexOf(m.value)).trim()
            // Where the amount column starts (the whole line, when name and amount came as one).
            val amountLeft = if (before.isEmpty()) line.left else line.right
            // The name sits to the left on the same height; the time just under the name.
            val name = before.ifEmpty {
                sorted.filter {
                    it !in used && !isTime(it.text) && it.right <= amountLeft + h &&
                        kotlin.math.abs(it.centerY - line.centerY) < h
                }.minByOrNull { kotlin.math.abs(it.centerY - line.centerY) }?.text?.trim().orEmpty()
            }
            val time = sorted.filter {
                it !in used && isTime(it.text) && it.right <= amountLeft + h &&
                    it.centerY > line.centerY - h / 2 && it.centerY - line.centerY < h * 3
            }.minByOrNull { it.centerY - line.centerY }?.let { t ->
                timeRe.find(t.text)!!.let { "%02d:%s".format(it.groupValues[1].toInt(), it.groupValues[2]) }
            }
            val date = headers.lastOrNull { it.first.centerY < line.centerY }?.second
            val whole = m.groupValues[2].replace(",", "").toLong()
            StatementRow(
                date = date,
                time = time,
                name = name,
                amountSatang = whole * 100 + (m.groupValues[3].toLongOrNull() ?: 0L),
                incoming = m.groupValues[1] == "+",
                category = ReceiptReader.findCategory(name),
            )
        }
        // A single signed amount with no date header is more likely a slip than a list.
        return if (rows.size >= 2 || headers.isNotEmpty()) rows else emptyList()
    }
}
