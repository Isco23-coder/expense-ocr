package app.expensetracker.importer

import app.expensetracker.model.Category
import app.expensetracker.data.minutesApart
import app.expensetracker.data.sameMoment
import app.expensetracker.ocr.StatementRow

/**
 * Decides which lines of a transaction list are new.
 *
 * Incoming money is dropped, and so are lines repeated across overlapping screenshots. A
 * line counts as already saved when its day has an expense of the same amount at about the same
 * time (when both times are known); lines are matched one to one, so two ฿26 rides on a day with one saved give one saved and one new.
 */
object StatementMatcher {

    data class Result(
        val items: List<StatementItem>,
        val incoming: Int,
        /** Payments per day that were paid straight back, so they are not in [items]. */
        val refundedByDay: Map<java.time.LocalDate, Int> = emptyMap(),
    )

    /** An expense already saved: its amount and, when known, the time it was paid. */
    data class Saved(val amountSatang: Long, val time: String?)

    /** [savedOn] returns what is already saved on an epoch day. */
    suspend fun match(rows: List<StatementRow>, savedOn: suspend (Long) -> List<Saved>): Result {
        val incoming = rows.count { it.incoming }
        val refundedByDay = rows.filter { it.refunded && it.date != null }.groupingBy { it.date!! }.eachCount()
        val unique = rows
            .filter { !it.incoming && !it.refunded && it.date != null }
            .distinctBy { listOf(it.date, it.time, it.amountSatang, it.name) }

        // Per day, pair every line with every saved expense it could be (same amount, time unknown or
        // within a few minutes) and hand out the closest pairs first, so a line never takes the
        // expense that fits its neighbour better.
        val matched = HashSet<Int>()
        unique.withIndex().groupBy { it.value.date!!.toEpochDay() }.forEach { (day, rowsOfDay) ->
            val saved = savedOn(day)
            data class Pair(val row: Int, val saved: Int, val gap: Int)
            val pairs = rowsOfDay.flatMap { (i, row) ->
                saved.withIndex().filter { (_, sv) -> sv.amountSatang == row.amountSatang && sameMoment(sv.time, row.time) }
                    .map { (j, sv) -> Pair(i, j, minutesApart(sv.time, row.time) ?: Int.MAX_VALUE) }
            }.sortedBy { it.gap }
            val usedSaved = HashSet<Int>()
            pairs.forEach { if (it.row !in matched && usedSaved.add(it.saved)) matched += it.row }
        }
        val items = unique.mapIndexed { i, row ->
            StatementItem(
                key = i,
                date = row.date!!,
                time = row.time,
                name = row.name.ifBlank { "Payment" },
                amountSatang = row.amountSatang,
                category = row.category ?: Category.OTHER,
                alreadySaved = i in matched,
            )
        }
        val newestFirst = items.sortedWith(compareByDescending<StatementItem> { it.date }.thenByDescending { it.time })
        return Result(newestFirst, incoming, refundedByDay)
    }
}
