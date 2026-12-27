package app.expensetracker.ocr

import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime

/** Finds which payment a line of returned money belongs to. */
object Refunds {
    /** SURE: the payment never happened in the end. MAYBE: it looks like it, a person decides. */
    enum class Kind { SURE, MAYBE }

    private const val SURE_MINUTES = 10L
    private const val MAX_DAYS = 3L

    private val labels = listOf("void", "voided", "refund", "refunded", "refunds", "reversal", "reversed", "cancelled", "canceled")
    private val wordRe = Regex("""[\p{L}\p{M}\p{N}]+""")
    // Thai writes no spaces between words: "คืนเงินจากร้าน". Tone marks are often misread.
    private val thaiVoidRe = Regex("""ค[ืิี]นเง[ิีื]น|เง[ิีื]นค[ืิี]น|ยกเล[ิีื]ก""")
    private val thaiTransferRe = Regex("""โอน|รับเง[ิีื]น|เต[ิีื]มเง[ิีื]น|ฝากเง[ิีื]น|เง[ิีื]นเด[ืิี]อน""")

    /** "refund" and the like, also with one letter misread in the longer words ("Refurd"). */
    private fun isLabel(word: String): Boolean {
        val w = word.lowercase()
        return labels.any { l -> w == l || (l.length >= 6 && w.length >= 5 && distance(w, l) <= 1) }
    }

    /**
     * The list itself says the money of an earlier payment came back. Shops word it differently:
     * "Voided : SHOP", "Grab - Refund", "Refund from SHOP". It is the first or the last word.
     */
    fun isVoid(name: String): Boolean {
        if (thaiVoidRe.containsMatchIn(name)) return true
        val words = wordRe.findAll(name).map { it.value }.toList()
        return words.isNotEmpty() && (isLabel(words.first()) || isLabel(words.last()))
    }

    private val fillers = setOf("from", "of", "for")

    /** The shop's name without the refund wording, spaces and signs. */
    private fun key(name: String): String {
        val words = wordRe.findAll(thaiVoidRe.replace(name, " ")).map { it.value.lowercase() }.toList()
        val rest = words.filterNot(::isLabel)
        return (if (rest.size < words.size && rest.firstOrNull() in fillers) rest.drop(1) else rest).joinToString("")
    }

    /** The same shop, though one name may be cut shorter or have a letter misread. */
    private fun sameShop(x: String, y: String): Boolean {
        val a = key(x)
        val b = key(y)
        val n = minOf(a.length, b.length, 12)
        return n >= 3 && distance(a.take(n), b.take(n)) <= n / 4
    }

    private fun sameName(x: String, y: String): Boolean = key(x).let { it.length >= 3 && it == key(y) }

    /** Money from a person or your own bank: it has nothing to do with a payment of the same size. */
    private val transferRe = Regex("""\b(transfer|promptpay\w*|received?|top.?up|cash.?in|deposit|i?banking|salary|bayiibanking\w*)\b""", RegexOption.IGNORE_CASE)

    /** Money in that is somebody paying you or your own top-up, not a shop returning a payment. */
    fun isTransfer(name: String): Boolean = !isVoid(name) && (transferRe.containsMatchIn(name) || thaiTransferRe.containsMatchIn(name))

    /** Returned money as a person would read it: "Grab" for "Grab - Refund". */
    fun shopOf(name: String): String = wordRe.findAll(thaiVoidRe.replace(name, " ")).map { it.value }.filterNot(::isLabel).joinToString(" ").ifBlank { "a shop" }

    private fun distance(a: String, b: String): Int {
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1)
            cur[0] = i
            for (j in 1..b.length) cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            prev = cur
        }
        return prev[b.length]
    }

    fun at(r: StatementRow): LocalDateTime? = r.date?.let { d ->
        r.time?.let { t -> runCatching { d.atTime(LocalTime.parse(t)) }.getOrNull() }
    }

    /** Pairs [back] rows with [payments]: payment index to (index of the returned money, how sure). */
    fun pair(payments: List<StatementRow>, back: List<StatementRow>): Map<Int, Pair<Int, Kind>> {
        val found = HashMap<Int, Pair<Int, Kind>>()
        val order = back.indices.sortedWith(compareBy({ !isVoid(back[it].name) }, { at(back[it]) ?: back[it].date?.atStartOfDay() ?: LocalDateTime.MIN }))
        for (b in order) {
            val r = back[b]
            val void = isVoid(r.name)
            val best = payments.indices.mapNotNull { p ->
                val o = payments[p]
                if (p in found || o.amountSatang != r.amountSatang || o.date == null || r.date == null) return@mapNotNull null
                val from = at(o)
                val to = at(r)
                val gap = if (from != null && to != null) Duration.between(from, to).toMinutes()
                else Duration.between(o.date.atStartOfDay(), r.date.atStartOfDay()).toMinutes()
                if (gap < 0 || gap > MAX_DAYS * 24 * 60) return@mapNotNull null
                val kind = when {
                    void && sameShop(r.name, o.name) -> Kind.SURE
                    void -> Kind.MAYBE
                    sameName(r.name, o.name) -> if (from != null && to != null && gap <= SURE_MINUTES) Kind.SURE else Kind.MAYBE
                    // The very same amount came back later without saying why (or in Thai, which the
                    // scanner can't read). Unless it is a transfer, never call that spending unasked.
                    !isTransfer(r.name) -> Kind.MAYBE
                    else -> return@mapNotNull null
                }
                Triple(p, gap, kind)
            }.minWithOrNull(compareBy({ it.third }, { it.second })) ?: continue
            found[best.first] = b to best.third
        }
        return found
    }
}
