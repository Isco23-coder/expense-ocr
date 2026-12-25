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

    // ---- bank-style table: one row per transaction, date and time in the first column ----

    private val cellDateTime = Regex("""^(\d{1,2})/(\d{1,2})/(\d{4})\s+(\d{1,2}):(\d{2})(?::\d{2})?$""")
    private val plainNumber = Regex("""^([+\-−–])?\s*(\d{1,3}(?:,\d{3})+|\d{1,7})\.(\d{2})$""")

    /** What a wallet's own code for a payment means in words. */
    internal fun friendlyDetail(raw: String): String {
        val low = raw.lowercase()
        return when {
            "onlinepayment" in low || "disablesettle" in low -> "Online payment"
            "promptpay" in low -> "PromptPay transfer"
            "prepaidcard" in low -> "Card payment"
            else -> raw.replace('_', ' ').trim().take(40)
        }
    }

    /**
     * A statement PDF opened on the phone (TrueMoney "Statement of Account"): each row starts with
     * "24/12/2026 14:12:27", then a type, money out (-60.00) or in (201.00), a details column and two
     * balances. A payment that was paid back for the same amount within ten minutes cancels out.
     */
    internal fun parseTable(lines: List<OcrLine>): List<StatementRow> {
        val sorted = lines.filter { it.text.isNotBlank() }.sortedBy { it.centerY }
        val anchors = sorted.filter { cellDateTime.matches(it.text.trim()) }
        if (anchors.size < 2) return emptyList()
        data class Raw(val at: java.time.LocalDateTime, val name: String, val satang: Long, val incoming: Boolean)
        val raws = anchors.mapIndexedNotNull { i, a ->
            val m = cellDateTime.matchEntire(a.text.trim())!!
            val at = runCatching {
                java.time.LocalDateTime.of(m.groupValues[3].toInt(), m.groupValues[2].toInt(), m.groupValues[1].toInt(), m.groupValues[4].toInt(), m.groupValues[5].toInt())
            }.getOrNull() ?: return@mapIndexedNotNull null
            val top = a.top - 4
            val end = anchors.getOrNull(i + 1)?.top?.minus(4) ?: (a.bottom + a.height * 5)
            val band = sorted.filter { it !== a && it.centerY >= top && it.centerY < end && it.left > a.right - a.height }
            // The two rightmost numbers are the balances; the one before them is the amount.
            val numbers = band.filter { plainNumber.matches(it.text.trim()) }.sortedBy { it.left }
            if (numbers.size < 3) return@mapIndexedNotNull null
            val amountLine = numbers[numbers.size - 3]
            val am = plainNumber.matchEntire(amountLine.text.trim())!!
            val satang = am.groupValues[2].replace(",", "").toLong() * 100 + am.groupValues[3].toLong()
            val firstBalanceLeft = numbers[numbers.size - 2].left
            val detail = band.filter { l -> l.left >= amountLine.right - l.height && l.right <= firstBalanceLeft + l.height && l !in numbers && !plainNumber.matches(l.text.trim()) }
                .sortedBy { it.centerY }.joinToString(" ") { it.text.trim() }
            Raw(at, friendlyDetail(detail), satang, am.groupValues[1].isEmpty() || am.groupValues[1] == "+")
        }
        if (raws.size < 2) return emptyList()
        val ordered = raws.sortedBy { it.at }
        val cancelled = HashSet<Raw>()
        ordered.filter { it.incoming }.forEach { back ->
            ordered.lastOrNull { o ->
                !o.incoming && o !in cancelled && o.satang == back.satang && o.name == back.name &&
                    !o.at.isAfter(back.at) && java.time.Duration.between(o.at, back.at).toMinutes() <= 10
            }?.let { cancelled += it; cancelled += back }
        }
        return ordered.filter { it !in cancelled }.map { r ->
            StatementRow(
                date = r.at.toLocalDate(), time = "%02d:%02d".format(r.at.hour, r.at.minute), name = r.name,
                amountSatang = r.satang, incoming = r.incoming, category = ReceiptReader.findCategory(r.name),
            )
        }
    }

    /** Returns the rows, or an empty list when the picture is not a transaction list. */
    fun parse(lines: List<OcrLine>, today: LocalDate = LocalDate.now(), currency: Currency = Currency.THB): List<StatementRow> {
        parseTable(lines).takeIf { it.isNotEmpty() }?.let { return it }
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
