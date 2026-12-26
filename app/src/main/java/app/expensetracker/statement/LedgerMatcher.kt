package app.expensetracker.statement

import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.abs

/** Decides which payments of a statement are missing from the wallet. Each saved expense answers for one payment only. */
object LedgerMatcher {
    /** MISSING: not in the wallet. CHECK: an expense that could be it is saved without a time. SAVED: there. */
    enum class State { MISSING, CHECK, SAVED }

    data class Saved(val amount: Long, val epochDay: Long, val time: String?, val note: String, val id: Long = 0)

    /** [hint] is the saved expense a person should compare with, when there is one. */
    data class Match(val state: State, val hint: Saved? = null)

    private const val CLOSE_MINUTES = 5L

    /** Payments in [refunded] only match an expense saved at their exact moment, so they never take another one's. */
    fun match(payments: List<LedgerRow>, saved: List<Saved>, refunded: Set<Int> = emptySet()): List<Match> {
        val result = arrayOfNulls<Match>(payments.size)
        val used = BooleanArray(saved.size)
        val savedAt = saved.map { s -> clock(s.time)?.let { LocalDate.ofEpochDay(s.epochDay).atTime(it) } }
        val byAmount = saved.indices.groupBy { saved[it].amount }

        fun assign(pairs: List<Triple<Int, Int, Long>>, state: State) = pairs.sortedBy { it.third }.forEach { (p, s, _) ->
            if (result[p] == null && !used[s]) {
                used[s] = true
                result[p] = Match(state, saved[s])
            }
        }

        fun pairs(cost: (LedgerRow, Int) -> Long?) = payments.flatMapIndexed { p, row ->
            if (result[p] != null) emptyList()
            else byAmount[row.amount].orEmpty().filter { !used[it] }.mapNotNull { s -> cost(row, s)?.let { Triple(p, s, it) } }
        }

        // 1. The same amount at the same moment is the same payment. Closest pairs first.
        assign(pairs { row, s ->
            savedAt[s]?.let { abs(java.time.Duration.between(row.at.withSecond(0), it).toMinutes()) }?.takeIf { it <= CLOSE_MINUTES }
        }, State.SAVED)
        // 2. The same amount that day, saved without a time: it may be this payment, so a person decides.
        refunded.forEach { if (result[it] == null) result[it] = Match(State.MISSING) }
        assign(pairs { row, s -> if (savedAt[s] == null && saved[s].epochDay == row.at.toLocalDate().toEpochDay()) 0L else null }, State.CHECK)
        // 3. Paid after midnight but written down under the evening before.
        assign(pairs { row, s -> if (savedAt[s] == null && row.at.hour < 6 && saved[s].epochDay == row.at.toLocalDate().toEpochDay() - 1) 0L else null }, State.CHECK)

        return payments.mapIndexed { p, row ->
            result[p] ?: Match(
                State.MISSING,
                // Same amount and day at another time: a different payment, but worth showing.
                byAmount[row.amount].orEmpty().firstOrNull { !used[it] && saved[it].epochDay == row.at.toLocalDate().toEpochDay() }?.let { saved[it] },
            )
        }
    }

    private fun clock(t: String?): LocalTime? = t?.let { Regex("""^(\d{1,2}):(\d{2})""").find(it) }?.let { m ->
        runCatching { LocalTime.of(m.groupValues[1].toInt(), m.groupValues[2].toInt()) }.getOrNull()
    }
}
