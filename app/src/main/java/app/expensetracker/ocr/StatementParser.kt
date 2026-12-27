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
    /** A payment that was paid straight back, or the money that came back for it: counted, never saved. */
    val refunded: Boolean = false,
    /** The + or - could not be read, so nobody knows yet whether this was paid or came back. */
    val signUnknown: Boolean = false,
    /** Which picture of the import it was read from: overlapping pictures repeat lines, one picture does not. */
    val picture: Int = 0,
    /** No date header stood above it, so [date] is only a guess. */
    val dateGuessed: Boolean = false,
)

/** A payment that is visibly in the picture but whose amount could not be read. */
data class UnreadLine(val date: LocalDate?, val time: String)

/** Everything read from one picture of a list. */
data class Listing(
    val rows: List<StatementRow>,
    val unread: List<UnreadLine> = emptyList(),
    /** Where in the picture each row's name stands, in the order of [rows]; its text is what was read there. */
    val names: List<OcrLine?> = emptyList(),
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
        Regex("""([+＋\-−–—])\s*(?:[฿Bbß]\s*|8\s+)?(\d{1,3}(?:,\d{3})+|\d{1,7})\.(\d{2})\s*(?:THB|บาท)?\s*$""")
    // Kyat has no cents in daily use, so "-Ks 4,500" and "- 4,500 Ks" both count.
    private val kyatAmountRe =
        Regex("""([+＋\-−–—])\s*(?:Ks\.?\s*|MMK\s*)?(\d{1,3}(?:,\d{3})+|\d{1,9})(?:\.(\d{2}))?\s*(?:Ks|MMK|ကျပ်)?\s*$""", RegexOption.IGNORE_CASE)
    // The same amounts where the recogniser lost the sign or returned it as a piece of its own.
    private val bareBahtRe = Regex("""(?:[฿Bbß]\s*|8\s+)?(\d{1,3}(?:,\d{3})+|\d{1,7})\.(\d{2})\s*(?:THB|บาท)?\s*$""")
    private val bareKyatRe =
        Regex("""(?:(?:Ks\.?|MMK)\s*(\d{1,3}(?:,\d{3})+|\d{1,9})|(\d{1,3}(?:,\d{3})+|\d{1,9})\s*(?:Ks|MMK|ကျပ်))\s*$""", RegexOption.IGNORE_CASE)
    private val signPieceRe = Regex("""^([+＋\-−–—])\s*(?:[฿Bbß8]|Ks\.?|MMK)?$""", RegexOption.IGNORE_CASE)
    private val signAtEndRe = Regex("""\s([+＋\-−–—])\s*(?:[฿Bbß]|Ks\.?|MMK)?$""", RegexOption.IGNORE_CASE)

    private fun isPlus(sign: String) = sign == "+" || sign == "＋"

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

    private val dateWord = Regex("""^(\d{1,2})/(\d{1,2})/(\d{4})$""")
    private val timeWord = Regex("""^(\d{1,2}):(\d{2})(?::\d{2})?$""")
    // The recogniser sometimes reads a thousands comma as a full stop ("2.266.36"): the last separator is the decimal point.
    private val plainNumber = Regex("""^([+\-−–])?(\d{1,3}(?:[.,]\d{3})+|\d{1,7})[.,](\d{2})$""")

    /**
     * Every word with its own position. The recogniser may join neighbouring table cells into one line
     * ("24/12/2026 14:12:27 เงินออก", "3,767.61 3,707.61"), so a line is cut into words and each word is
     * placed by its share of the line's width.
     */
    internal fun words(lines: List<OcrLine>): List<OcrLine> = lines.filter { it.text.isNotBlank() }.flatMap { l ->
        val text = l.text.trim().trim('|', '¦', ' ').replace(Regex("""([+\-−–])\s+(?=\d)"""), "$1")
        val parts = Regex("""[^\s|¦]+""").findAll(text).toList()
        if (parts.size <= 1) listOf(l.copy(text = text)) else {
            val w = (l.right - l.left).toFloat()
            parts.map { m ->
                OcrLine(
                    m.value,
                    l.left + (w * m.range.first / text.length).toInt(),
                    l.top,
                    l.left + (w * (m.range.last + 1) / text.length).toInt(),
                    l.bottom,
                )
            }
        }
    }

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

    private fun balanceOf(text: String): Long = plainNumber.matchEntire(text)?.let {
        it.groupValues[2].replace(",", "").replace(".", "").toLong() * 100 + it.groupValues[3].toLong()
    } ?: 0L

    /**
     * A statement PDF opened on the phone (TrueMoney "Statement of Account"): each row starts with
     * "24/12/2026 14:12:27", then a type, money out (-60.00) or in (201.00), a details column and two
     * balances. A payment that was paid back for the same amount within ten minutes cancels out.
     */
    internal fun parseTable(lines: List<OcrLine>): Listing {
        val words = words(lines).sortedBy { it.centerY }
        // A row starts at a date with a time right after it on the same height.
        val anchors = words.filter { dateWord.matches(it.text) }.mapNotNull { d ->
            val t = words.filter { timeWord.matches(it.text) && kotlin.math.abs(it.centerY - d.centerY) <= d.height && it.left >= d.right - d.height }
                .minByOrNull { it.left } ?: return@mapNotNull null
            Triple(d, t, d.centerY)
        }.sortedBy { it.third }
        if (anchors.size < 2) return Listing(emptyList())
        data class Raw(val at: java.time.LocalDateTime, val name: String, val satang: Long, val incoming: Boolean)
        val unread = mutableListOf<Pair<OcrLine, UnreadLine>>()
        val rowLefts = mutableListOf<Int>()
        val raws = anchors.mapIndexedNotNull { i, (d, t, _) ->
            val dm = dateWord.matchEntire(d.text)!!
            val tm = timeWord.matchEntire(t.text)!!
            val at = runCatching {
                java.time.LocalDateTime.of(dm.groupValues[3].toInt(), dm.groupValues[2].toInt(), dm.groupValues[1].toInt(), tm.groupValues[1].toInt(), tm.groupValues[2].toInt())
            }.getOrNull() ?: return@mapIndexedNotNull null
            val top = d.top - 4
            val end = anchors.getOrNull(i + 1)?.first?.top?.minus(4) ?: (d.bottom + d.height * 5)
            val band = words.filter { it !== d && it !== t && it.centerY >= top && it.centerY < end && it.left > d.right - d.height }
            // The two rightmost numbers are the balances; the one before them is the amount.
            val numbers = band.filter { plainNumber.matches(it.text) }.sortedBy { it.left }
            if (numbers.size < 3) {
                unread += d to UnreadLine(at.toLocalDate(), "%02d:%02d".format(at.hour, at.minute))
                return@mapIndexedNotNull null
            }
            rowLefts += d.left
            val amountWord = numbers[numbers.size - 3]
            val am = plainNumber.matchEntire(amountWord.text)!!
            val satang = am.groupValues[2].replace(",", "").replace(".", "").toLong() * 100 + am.groupValues[3].toLong()
            val firstBalanceLeft = numbers[numbers.size - 2].left
            val detail = band.filter { w -> w.left >= amountWord.right - w.height && w.right <= firstBalanceLeft + w.height && !plainNumber.matches(w.text) }
                .sortedWith(compareBy({ it.centerY / (d.height * 1.2f).toInt().coerceAtLeast(1) }, { it.left }))
                .joinToString(" ") { it.text }
            // The balance columns tell the direction even when the OCR drops the minus sign: money out
            // lowers the balance, money in raises it. A sign is only trusted when the balances disagree.
            val before = balanceOf(numbers[numbers.size - 2].text)
            val after = balanceOf(numbers[numbers.size - 1].text)
            val delta = after - before
            val incoming = if (kotlin.math.abs(delta) == satang && satang != 0L) delta > 0
            else am.groupValues[1].isEmpty() || am.groupValues[1] == "+"
            Raw(at, friendlyDetail(detail), satang, incoming)
        }
        if (raws.size < 2) return Listing(emptyList())
        val ordered = raws.sortedBy { it.at }
        val cancelled = HashSet<Raw>()
        ordered.filter { it.incoming }.forEach { back ->
            ordered.lastOrNull { o ->
                !o.incoming && o !in cancelled && o.satang == back.satang && o.name == back.name &&
                    !o.at.isAfter(back.at) && java.time.Duration.between(o.at, back.at).toMinutes() <= 10
            }?.let { cancelled += it; cancelled += back }
        }
        val rows = ordered.map { r ->
            StatementRow(
                date = r.at.toLocalDate(), time = "%02d:%02d".format(r.at.hour, r.at.minute), name = r.name,
                amountSatang = r.satang, incoming = r.incoming, category = ReceiptReader.findCategory(r.name),
                refunded = r in cancelled,
            )
        }
        // Only what stands in the date column is a row; the printing date in a corner is not.
        val column = rowLefts.sorted()[rowLefts.size / 2]
        return Listing(rows, unread.filter { (d, _) -> kotlin.math.abs(d.left - column) < d.height * 2 }.map { it.second })
    }

    /** An amount in the list. [plus] is null when its sign could not be read; [before] is text on the same line. */
    private data class Amount(val line: OcrLine, val satang: Long, val plus: Boolean?, val before: String)

    /** Returns the rows, or an empty list when the picture is not a transaction list. */
    fun parse(lines: List<OcrLine>, today: LocalDate = LocalDate.now(), currency: Currency = Currency.THB): List<StatementRow> =
        read(lines, today, currency).rows

    /** Like [parse], and also says which payments could not be read. */
    fun read(lines: List<OcrLine>, today: LocalDate = LocalDate.now(), currency: Currency = Currency.THB): Listing {
        parseTable(lines).takeIf { it.rows.isNotEmpty() }?.let { return it }
        val amountRe = if (currency == Currency.MMK) kyatAmountRe else bahtAmountRe
        val sorted = lines.filter { it.text.isNotBlank() }.sortedBy { it.centerY }
        val signed = sorted.mapNotNull { l ->
            amountRe.find(l.text.trim())?.let { m ->
                val satang = m.groupValues[2].replace(",", "").toLong() * 100 + (m.groupValues[3].toLongOrNull() ?: 0L)
                Amount(l, satang, isPlus(m.groupValues[1]), l.text.substring(0, l.text.indexOf(m.value)).trim())
            }
        }
        val pieces = sorted.filter { signPieceRe.matches(it.text.trim()) }
        val bareRe = if (currency == Currency.MMK) bareKyatRe else bareBahtRe
        val bare = sorted.filter { l -> signed.none { it.line === l } }.mapNotNull { l ->
            val text = l.text.trim()
            val m = bareRe.find(text) ?: return@mapNotNull null
            val satang = if (currency == Currency.MMK) (m.groupValues[1] + m.groupValues[2]).replace(",", "").toLong() * 100
            else m.groupValues[1].replace(",", "").toLong() * 100 + m.groupValues[2].toLong()
            // A sign standing apart belongs to the amount right after it, or ends the name before it.
            val apart = sorted.filter { it !== l && it.right <= l.left + l.height && kotlin.math.abs(it.centerY - l.centerY) < l.height }
            val sign = apart.filter { it in pieces }.maxByOrNull { it.right }?.let { signPieceRe.find(it.text.trim()) }
                ?: apart.firstNotNullOfOrNull { signAtEndRe.find(it.text.trimEnd()) }
            // One or two characters stuck to the amount are a misread sign ("tB 207.00"), not a name.
            val before = text.substring(0, m.range.first).trim().takeIf { it.length > 2 }.orEmpty()
            Amount(l, satang, sign?.let { isPlus(it.groupValues[1]) }, before)
        }
        // An amount without any sign is a row only in the amount column of a list that has signs.
        val known = signed + bare.filter { it.plus != null }
        val column = known.map { it.line.right }.sorted().let { it.getOrNull(it.size / 2) } ?: return Listing(emptyList())
        val amounts = (known + bare.filter { it.plus == null && kotlin.math.abs(it.line.right - column) < it.line.height * 2 })
            .sortedBy { it.line.centerY }

        val headers = sorted.mapNotNull { l ->
            val t = l.text.trim()
            if (amounts.any { it.line === l } || t.length > 30) return@mapNotNull null
            val d = dateOf(t) ?: when (t.lowercase()) {
                "today" -> today
                "yesterday" -> today.minusDays(1)
                else -> null
            }
            d?.takeIf { !it.isAfter(today) }?.let { l to it }
        }
        val used = amounts.map { it.line }.toSet() + pieces + headers.map { it.first }.toSet()

        val timesUsed = mutableListOf<OcrLine>()
        val nameLefts = mutableListOf<Int>()
        val nameSpots = mutableListOf<OcrLine>()
        val rows = amounts.mapNotNull { (line, satang, plus, before) ->
            val h = line.height
            // Where the amount column starts (the whole line, when name and amount came as one).
            val amountLeft = if (before.isEmpty()) line.left else line.right
            // The name sits to the left on the same height; the time just under the name.
            val name = before.ifEmpty {
                sorted.filter {
                    it !in used && !isTime(it.text) && it.right <= amountLeft + h &&
                        kotlin.math.abs(it.centerY - line.centerY) < h
                }.minByOrNull { kotlin.math.abs(it.centerY - line.centerY) }?.also { nameLefts += it.left }?.text?.trim().orEmpty()
            }.replace(signAtEndRe, "")
            val time = sorted.filter {
                it !in used && isTime(it.text) && it.right <= amountLeft + h &&
                    it.centerY > line.centerY - h / 2 && it.centerY - line.centerY < h * 3
            }.minByOrNull { it.centerY - line.centerY }?.let { t ->
                timesUsed += t
                timeRe.find(t.text)!!.let { "%02d:%s".format(it.groupValues[1].toInt(), it.groupValues[2]) }
            }
            // Totals and balances have no time under them.
            if (plus == null && time == null) return@mapNotNull null
            val date = headers.lastOrNull { it.first.centerY < line.centerY }?.second
            nameSpots += OcrLine(name, line.left, line.centerY - h, if (before.isEmpty()) line.left - h / 4 else line.right, line.centerY + h)
            StatementRow(
                date = date,
                time = time,
                name = name,
                amountSatang = satang,
                // "Voided : SHOP" gives the money back, even if its plus sign was misread.
                incoming = plus == true || Refunds.isVoid(name),
                category = ReceiptReader.findCategory(name),
                signUnknown = plus == null && !Refunds.isVoid(name),
            )
        }
        // A single signed amount with no date header is more likely a slip than a list.
        if (rows.size < 2 && headers.isEmpty()) return Listing(emptyList())
        // A time in the column of times that no amount claimed: a payment whose amount was not read.
        val top = (headers.map { it.first.centerY } + rows.indices.mapNotNull { amounts.getOrNull(it)?.line?.centerY }).minOrNull() ?: 0
        val timeColumn = timesUsed.map { it.right }.sorted().let { it.getOrNull(it.size / 2) }
        val unread = if (timeColumn == null) emptyList() else sorted.filter {
            it !in timesUsed && it !in used && isTime(it.text) && it.centerY > top && kotlin.math.abs(it.right - timeColumn) < it.height * 2
        }.map { t ->
            val m = timeRe.find(t.text)!!
            UnreadLine(headers.lastOrNull { it.first.centerY < t.centerY }?.second, "%02d:%s".format(m.groupValues[1].toInt(), m.groupValues[2]))
        }
        // Names share one left edge. It also finds a name the recogniser saw nothing of.
        val nameLeft = nameLefts.sorted().let { it.getOrNull(it.size / 2) }
        val names = nameSpots.map { n -> if (nameLeft == null || nameLeft >= n.right) null else n.copy(left = nameLeft - 6) }
        return Listing(rows, unread, names)
    }
}
