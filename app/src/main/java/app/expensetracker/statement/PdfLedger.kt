package app.expensetracker.statement

import app.expensetracker.ocr.Refunds
import java.time.Duration
import java.time.LocalDateTime
import kotlin.math.abs

/** One line of a statement. [signed] is negative for money out. [before] and [after] are the printed balances. */
data class LedgerRow(
    val page: Int,
    val at: LocalDateTime,
    val signed: Long,
    val before: Long,
    val after: Long,
    val detail: String,
) {
    val out: Boolean get() = signed < 0
    val amount: Long get() = abs(signed)
}

/**
 * A whole statement, oldest line first. Every row in [rows] is proven on its own: balance before plus
 * the amount is the balance after. When [problems] is empty the rows also follow on from each other
 * without a gap, so none is missing between the first and the last.
 */
data class Ledger(val rows: List<LedgerRow>, val pages: Int, val problems: List<String>) {

    /** Payments whose money came straight back: same amount, same details, within ten minutes. */
    val paidBack: Set<Int>
    /** Payment row to the later moment the same amount came back from the same place (beyond ten minutes). */
    val returnedLater: Map<Int, LocalDateTime>
    /** Money-in rows. */
    val moneyIn: Int get() = rows.count { it.signed > 0 }

    init {
        val back = HashSet<Int>()
        val later = HashMap<Int, LocalDateTime>()
        val matched = HashSet<Int>()
        rows.forEachIndexed { i, r ->
            if (r.signed <= 0) return@forEachIndexed
            val j = (i - 1 downTo 0).firstOrNull { k ->
                val o = rows[k]
                o.out && k !in back && k !in later && o.amount == r.amount && o.detail == r.detail &&
                    !o.at.isAfter(r.at) && Duration.between(o.at, r.at).toDays() < 3
            } ?: return@forEachIndexed
            if (Duration.between(rows[j].at, r.at).toMinutes() <= 10) back += j else later[j] = r.at
            matched += i
        }
        // The same amount came back under other details: likely a refund, so a person decides.
        rows.forEachIndexed { i, r ->
            if (r.signed <= 0 || i in matched || Refunds.isTransfer(r.detail.replace('_', ' '))) return@forEachIndexed
            val j = (i - 1 downTo 0).firstOrNull { k ->
                val o = rows[k]
                o.out && k !in back && k !in later && o.amount == r.amount && !o.at.isAfter(r.at) && Duration.between(o.at, r.at).toDays() < 3
            } ?: return@forEachIndexed
            later[j] = r.at
        }
        paidBack = back
        returnedLater = later
    }
}

/**
 * Reads the statement table of a TrueMoney "Statement of Account": date and time, type, money out or
 * in, details, balance before, balance after. Anything that does not add up is reported, never guessed.
 */
object PdfLedger {
    private val dateRe = Regex("""^(\d{1,2})[/-](\d{1,2})[/-](\d{4})$""")
    private val timeRe = Regex("""^(\d{1,2}):(\d{2})(?::(\d{2}))?$""")
    private val moneyRe = Regex("""^([+\-−–])?(\d{1,3}(?:,\d{3})+|\d+)\.(\d{2})$""")

    private fun satang(text: String): Long? = moneyRe.matchEntire(text)?.let { m ->
        val v = m.groupValues[2].replace(",", "").toLongOrNull()?.times(100)?.plus(m.groupValues[3].toLong()) ?: return null
        if (m.groupValues[1].isEmpty() || m.groupValues[1] == "+") v else -v
    }

    private fun baht(satang: Long) = "฿%,d.%02d".format(java.util.Locale.US, satang / 100, satang % 100)

    fun parse(pages: List<List<PdfWord>>): Ledger {
        val rows = mutableListOf<LedgerRow>()
        val problems = mutableListOf<String>()
        pages.forEachIndexed { p, raw -> readPage(p + 1, joinSigns(raw), rows, problems) }
        if (rows.isEmpty()) return Ledger(emptyList(), pages.size, problems)

        // Oldest first or newest first: the balances say which.
        val down = rows.zipWithNext().count { (a, b) -> a.after == b.before }
        val up = rows.zipWithNext().count { (a, b) -> a.before == b.after }
        val ordered = if (up > down) rows.reversed() else rows.toList()
        ordered.zipWithNext().forEach { (a, b) ->
            if (a.after != b.before) {
                val pageText = if (a.page == b.page) "page ${a.page}" else "pages ${minOf(a.page, b.page)} and ${maxOf(a.page, b.page)}"
                problems += "The balance jumps by ${baht(abs(b.before - a.after))} between ${stamp(a.at)} and ${stamp(b.at)} ($pageText). A row may be missing there."
            }
        }
        return Ledger(ordered, pages.size, problems)
    }

    private fun stamp(t: LocalDateTime) = "%d/%d %02d:%02d".format(java.util.Locale.US, t.dayOfMonth, t.monthValue, t.hour, t.minute)

    /** A minus printed as its own word belongs to the number right after it. */
    private fun joinSigns(words: List<PdfWord>): List<PdfWord> {
        val used = HashSet<PdfWord>()
        val joined = words.map { w ->
            if (!moneyRe.matches(w.text) || w.text.first() in "+-−–") return@map w
            val sign = words.firstOrNull { s ->
                s.text in setOf("-", "−", "–", "+") && s !in used && abs(s.y - w.y) < w.height / 2 && w.left - s.right in -1f..w.height
            } ?: return@map w
            used += sign
            w.copy(text = sign.text + w.text, left = sign.left)
        }
        return joined.filter { it !in used }
    }

    private fun readPage(page: Int, words: List<PdfWord>, rows: MutableList<LedgerRow>, problems: MutableList<String>) {
        if (words.isEmpty()) {
            problems += "Page $page has no readable text."
            return
        }
        fun sameLine(a: PdfWord, b: PdfWord) = abs(a.y - b.y) < maxOf(a.height, b.height) * 0.5f

        // A row starts with a date and a time on one line that also carries amounts.
        class Start(val date: PdfWord, val time: PdfWord, val money: List<PdfWord>)
        val starts = words.filter { dateRe.matches(it.text) }.sortedBy { it.y }.mapNotNull { d ->
            val line = words.filter { sameLine(it, d) }
            val t = line.filter { timeRe.matches(it.text) && it.left >= d.right - 1f }.minByOrNull { it.left } ?: return@mapNotNull null
            val money = line.filter { satang(it.text) != null && it.left > t.left }.sortedBy { it.left }
            if (money.isEmpty()) null else Start(d, t, money)
        }

        starts.forEachIndexed { i, s ->
            val where = "${s.date.text} ${s.time.text} on page $page"
            if (s.money.size != 3) {
                problems += "The row $where doesn't have an amount and two balances, so it wasn't read."
                return@forEachIndexed
            }
            val at = timestamp(s.date.text, s.time.text)
            if (at == null) {
                problems += "The row $where has a date that doesn't exist, so it wasn't read."
                return@forEachIndexed
            }
            val (amountWord, beforeWord, afterWord) = s.money
            val amount = satang(amountWord.text)!!
            val before = satang(beforeWord.text)!!
            val after = satang(afterWord.text)!!
            val change = after - before
            if (abs(change) != abs(amount) || (amount < 0 && change > 0)) {
                problems += "The row $where doesn't add up: ${amountWord.text} between ${beforeWord.text} and ${afterWord.text}. It was left out."
                return@forEachIndexed
            }
            // The details may wrap onto the lines below, up to the next row.
            val end = starts.getOrNull(i + 1)?.let { it.date.y - it.date.height * 0.5f } ?: (s.date.y + s.date.height * 3.5f)
            val detail = words.filter { w ->
                w.y > s.date.y - s.date.height * 0.5f && w.y < end && w.left >= amountWord.right && w.right <= beforeWord.left && satang(w.text) == null
            }.sortedWith(compareBy({ it.y }, { it.left })).joinToString(" ") { it.text }
            rows += LedgerRow(page, at, change, before, after, detail)
        }

        // Amounts on a line that is not a row (a row whose date was not understood, or a total) are never ignored silently.
        words.filter { satang(it.text) != null && starts.none { s -> sameLine(it, s.date) } }
            .groupBy { m -> words.filter { sameLine(it, m) }.minOf { it.y } }
            .filter { it.value.size >= 2 }
            .forEach { (_, money) ->
                problems += "Page $page has a line that wasn't read as a payment: ${money.sortedBy { it.left }.joinToString("  ") { it.text }}"
            }
    }

    private fun timestamp(date: String, time: String): LocalDateTime? {
        val d = dateRe.matchEntire(date)!!.groupValues
        val t = timeRe.matchEntire(time)!!.groupValues
        // Thai statements may print the Buddhist year.
        val year = d[3].toInt().let { if (it > 2400) it - 543 else it }
        return runCatching { LocalDateTime.of(year, d[2].toInt(), d[1].toInt(), t[1].toInt(), t[2].toInt(), t[3].toIntOrNull() ?: 0) }.getOrNull()
    }

    /** The layout of the first pages with every letter and digit masked, for reporting a file that can't be read. */
    fun maskedLayout(pages: List<List<PdfWord>>): String = buildString {
        appendLine("PDF layout, ${pages.size} pages (letters and digits are masked)")
        pages.take(2).forEachIndexed { i, words ->
            appendLine("page ${i + 1}: ${words.size} words")
            words.take(220).forEach { w ->
                appendLine("${w.left.toInt()},${w.y.toInt()},${w.right.toInt()},${w.height.toInt()}\t" + w.text.map { c -> if (c.isDigit()) '9' else if (c.isLetter()) 'a' else c }.joinToString(""))
            }
        }
    }
}
