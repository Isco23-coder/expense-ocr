package app.expensetracker.importer

import app.expensetracker.model.Category
import app.expensetracker.data.minutesApart
import app.expensetracker.data.sameMoment
import app.expensetracker.ocr.Refunds
import app.expensetracker.ocr.StatementRow
import app.expensetracker.ocr.UnreadLine
import app.expensetracker.ui.money
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Decides which lines of a transaction list are new.
 *
 * Money that came back cancels the payment it belongs to, also when the two are in different
 * screenshots ([Refunds]). Other incoming money is dropped, and so are lines repeated across
 * overlapping screenshots. A line counts as already saved when its day has an expense of the same
 * amount at about the same time (when both times are known); lines are matched one to one, so two
 * ฿26 rides on a day with one saved give one saved and one new.
 */
object StatementMatcher {

    data class Result(
        val items: List<StatementItem>,
        val incoming: Int,
        /** Payments per day whose money came back, so they are not in [items]. */
        val refundedByDay: Map<LocalDate, Int> = emptyMap(),
        /** Expenses in the wallet whose money came back. */
        val stillSaved: List<RefundedSaved> = emptyList(),
        /** Refunds the list shows whose payment was not found, in words. */
        val loose: List<String> = emptyList(),
    )

    /** An expense already saved: its amount and, when known, the time it was paid. */
    data class Saved(val amountSatang: Long, val time: String?, val id: Long = 0, val note: String = "")

    /**
     * Every line once, however many pictures show it. The same amount at the same minute in two pictures
     * is the same line, whatever its name says: Thai names come out of the scanner differently each time.
     * Two such lines in ONE picture are two payments. The picture that shows most of them, most clearly, counts.
     */
    private fun once(rows: List<StatementRow>): List<StatementRow> {
        val sure = rows.filter { !it.dateGuessed }
        // A line above the first date header is often in the next picture too, under its real date.
        val placed = rows.filter { g ->
            g.date != null && !(g.dateGuessed && g.time != null && sure.any { it.picture != g.picture && it.time == g.time && it.amountSatang == g.amountSatang })
        }
        return placed.groupBy { listOf(it.date, it.time, it.amountSatang, if (it.time == null) it.name else null) }.flatMap { (_, same) ->
            same.groupBy { it.picture }.values
                .sortedWith(compareBy({ -it.size }, { p -> p.count { it.signUnknown } })).first()
                .map { r -> r.copy(refunded = same.any { it.refunded && it.incoming == r.incoming }) }
        }
    }

    /** Payments seen in a picture without a readable amount, unless another picture shows them. */
    fun unread(lines: List<UnreadLine>, rows: List<StatementRow>): List<String> =
        lines.distinct().filter { u -> rows.none { it.time == u.time && (u.date == null || it.dateGuessed || it.date == u.date) } }
            .map { u -> listOfNotNull(u.date?.format(dayFormat), u.time).joinToString(" ") }

    /** [savedOn] returns what is already saved on an epoch day. */
    suspend fun match(rows: List<StatementRow>, savedOn: suspend (Long) -> List<Saved>): Result {
        val lines = once(rows)
        val payments = lines.filter { !it.incoming }
        val back = lines.filter { it.incoming && !it.refunded }
        // Payments the picture already showed as paid back take no part in the pairing.
        val open = payments.indices.filter { !payments[it].refunded && !payments[it].signUnknown }
        val pairs = Refunds.pair(open.map { payments[it] }, back).mapKeys { open[it.key] }
        // A line without a readable sign may itself be the money coming back for an earlier payment.
        val unclear = payments.filter { it.signUnknown }
        val rest = open.filter { it !in pairs }
        val doubt = Refunds.pair(rest.map { payments[it] }, unclear).entries.associate { rest[it.key] to unclear[it.value.first] }
        fun gone(i: Int) = payments[i].refunded || pairs[i]?.second == Refunds.Kind.SURE
        fun came(i: Int) = (pairs[i]?.let { back[it.first] } ?: doubt[i])?.let { r -> listOfNotNull(r.date?.format(dayFormat), r.time).joinToString(" ") }

        val savedDays = HashMap<Long, List<Saved>>()
        suspend fun saved(day: Long) = savedDays[day] ?: savedOn(day).also { savedDays[day] = it }
        val used = HashSet<Pair<Long, Int>>()

        // Per day, pair every line with every saved expense it could be (same amount, time unknown or
        // within a few minutes) and hand out the closest pairs first, so a line never takes the
        // expense that fits its neighbour better. A payment that stands goes before a refunded one.
        val matched = HashMap<Int, Saved>()
        payments.withIndex().groupBy { it.value.date!!.toEpochDay() }.forEach { (day, rowsOfDay) ->
            val list = saved(day)
            rowsOfDay.flatMap { (i, row) ->
                list.withIndex().filter { (_, sv) -> sv.amountSatang == row.amountSatang && sameMoment(sv.time, row.time) }
                    .map { (j, sv) -> Triple(i, j, minutesApart(sv.time, row.time) ?: Int.MAX_VALUE) }
            }.sortedWith(compareBy({ it.third }, { gone(it.first) })).forEach { (i, j, _) ->
                if (i !in matched && used.add(day to j)) matched[i] = list[j]
            }
        }

        val stillSaved = mutableListOf<RefundedSaved>()
        fun still(s: Saved, day: LocalDate, name: String, reason: String) {
            stillSaved += RefundedSaved(s.id, s.note.ifBlank { name }, s.amountSatang, day, s.time, reason)
        }
        matched.toSortedMap().forEach { (i, s) ->
            val p = payments[i]
            if (gone(i)) still(s, p.date!!, p.name, came(i)?.let { "Refunded $it" } ?: "Refunded right after")
            else came(i)?.let { still(s, p.date!!, p.name, "Maybe refunded $it") }
        }
        // A void whose payment is not in these pictures: the payment may have been saved earlier.
        val taken = pairs.values.map { it.first }.toSet()
        val loose = mutableListOf<String>()
        back.forEachIndexed { b, r ->
            if (b in taken || !Refunds.isVoid(r.name)) return@forEachIndexed
            var found = false
            for (ago in 0L..3L) {
                val day = r.date!!.minusDays(ago)
                val list = saved(day.toEpochDay())
                val j = list.indices.filter { k ->
                    list[k].amountSatang == r.amountSatang && (day.toEpochDay() to k) !in used &&
                        (ago > 0 || list[k].time == null || r.time == null || list[k].time!!.padStart(5, '0') <= r.time)
                }.maxByOrNull { list[it].time?.padStart(5, '0') ?: "" } ?: continue
                used += day.toEpochDay() to j
                still(list[j], day, r.name, "Maybe refunded " + listOfNotNull(r.date.format(dayFormat), r.time).joinToString(" "))
                found = true
                break
            }
            if (!found) loose += "${money(r.amountSatang)} refund from ${Refunds.shopOf(r.name)}, " + listOfNotNull(r.date!!.format(dayFormat), r.time).joinToString(" ")
        }

        val items = payments.mapIndexedNotNull { i, row ->
            if (gone(i)) return@mapIndexedNotNull null
            StatementItem(
                key = i,
                date = row.date!!,
                time = row.time,
                name = row.name.ifBlank { "Payment" },
                amountSatang = row.amountSatang,
                category = row.category ?: Category.OTHER,
                alreadySaved = i in matched,
                hint = when {
                    i in matched -> null
                    row.signUnknown -> "Couldn't read + or −, so this may be money back"
                    came(i) != null -> "Maybe refunded ${came(i)}"
                    row.dateGuessed -> "The picture doesn't show its day"
                    else -> null
                },
            )
        }
        return Result(
            items = items.sortedWith(compareByDescending<StatementItem> { it.date }.thenByDescending { it.time }),
            incoming = back.size - taken.size,
            refundedByDay = payments.indices.filter { gone(it) }.groupingBy { payments[it].date!! }.eachCount(),
            stillSaved = stillSaved,
            loose = loose,
        )
    }

    private val dayFormat = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
}
