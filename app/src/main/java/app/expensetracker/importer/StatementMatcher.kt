package app.expensetracker.importer

import app.expensetracker.model.Category
import app.expensetracker.ocr.StatementRow

/**
 * Decides which lines of a transaction list are new.
 *
 * Incoming money is dropped, and so are lines repeated across overlapping screenshots. A
 * line counts as already saved when its day has an expense of the same amount; amounts are
 * matched one to one, so two ฿26 rides on a day with one saved give one saved and one new.
 */
object StatementMatcher {

    data class Result(val items: List<StatementItem>, val incoming: Int)

    /** [savedAmountsOn] returns the amounts (satang) already saved on an epoch day. */
    suspend fun match(rows: List<StatementRow>, savedAmountsOn: suspend (Long) -> List<Long>): Result {
        val incoming = rows.count { it.incoming }
        val unique = rows
            .filter { !it.incoming && it.date != null }
            .distinctBy { listOf(it.date, it.time, it.amountSatang, it.name) }

        val unclaimed = mutableMapOf<Pair<Long, Long>, Int>()
        val items = unique.mapIndexed { i, row ->
            val day = row.date!!.toEpochDay()
            val key = day to row.amountSatang
            val left = unclaimed.getOrPut(key) { savedAmountsOn(day).count { it == row.amountSatang } }
            unclaimed[key] = left - 1
            StatementItem(
                key = i,
                date = row.date,
                time = row.time,
                name = row.name.ifBlank { "Payment" },
                amountSatang = row.amountSatang,
                category = row.category ?: Category.OTHER,
                alreadySaved = left > 0,
            )
        }
        val newestFirst = items.sortedWith(compareByDescending<StatementItem> { it.date }.thenByDescending { it.time })
        return Result(newestFirst, incoming)
    }
}
