package app.expensetracker.ocr

import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime

/** Finds which payment a line of returned money belongs to. */
object Refunds {
    /** SURE: the payment never happened in the end. MAYBE: it looks like it, a person decides. */
    enum class Kind { SURE, MAYBE }

    private val voidRe = Regex("""^\W*(?:void(?:ed)?|refund(?:ed)?|reversal|reversed|cancell?ed)\b\s*[:;.\-]*\s*(?:of|for|from)?\s*""", RegexOption.IGNORE_CASE)
    private const val SURE_MINUTES = 10L
    private const val MAX_DAYS = 3L

    /** The list itself says the money of an earlier payment came back: "Voided : SHOP". */
    fun isVoid(name: String): Boolean = voidRe.containsMatchIn(name)

    private fun key(name: String) = voidRe.replace(name, "").lowercase().filter { it.isLetterOrDigit() }

    /** A void names the same shop, often cut shorter and with a letter misread. */
    private fun sameShop(void: String, payment: String): Boolean {
        val a = key(void).take(12)
        val b = key(payment).take(a.length)
        return a.length >= 3 && b.length >= 3 && distance(a, b) <= a.length / 4
    }

    private fun sameName(x: String, y: String): Boolean = key(x).let { it.length >= 3 && it == key(y) }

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
                    !sameName(r.name, o.name) -> return@mapNotNull null
                    from != null && to != null && gap <= SURE_MINUTES -> Kind.SURE
                    else -> Kind.MAYBE
                }
                Triple(p, gap, kind)
            }.minWithOrNull(compareBy({ it.third }, { it.second })) ?: continue
            found[best.first] = b to best.third
        }
        return found
    }
}
