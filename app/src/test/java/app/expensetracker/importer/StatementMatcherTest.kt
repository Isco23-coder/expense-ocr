package app.expensetracker.importer

import app.expensetracker.ocr.StatementRow
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class StatementMatcherTest {
    private val dec4 = LocalDate.of(2026, 12, 4)
    private val dec5 = LocalDate.of(2026, 12, 5)

    private fun row(date: LocalDate, time: String, baht: Long, name: String = "Grab", incoming: Boolean = false) =
        StatementRow(date, time, name, baht * 100, incoming, null)

    private fun match(rows: List<StatementRow>, saved: Map<LocalDate, List<Long>> = emptyMap()) = runBlocking {
        StatementMatcher.match(rows) { day -> saved[LocalDate.ofEpochDay(day)].orEmpty().map { StatementMatcher.Saved(it * 100, null) } }
    }

    private fun matchTimed(rows: List<StatementRow>, saved: Map<LocalDate, List<Pair<Long, String?>>>) = runBlocking {
        StatementMatcher.match(rows) { day -> saved[LocalDate.ofEpochDay(day)].orEmpty().map { StatementMatcher.Saved(it.first * 100, it.second) } }
    }

    @Test fun sameAmountAtAnotherTimeIsNew() {
        val r = matchTimed(listOf(row(dec4, "22:32", 26), row(dec4, "08:10", 26)), mapOf(dec4 to listOf(26L to "22:31")))
        assertEquals(listOf(true, false), r.items.sortedByDescending { it.time }.map { it.alreadySaved })
    }

    @Test fun aSavedExpenseWithNoTimeStillMatchesByAmount() {
        val r = matchTimed(listOf(row(dec4, "22:32", 26)), mapOf(dec4 to listOf(26L to null)))
        assertEquals(true, r.items.single().alreadySaved)
    }

    @Test fun theClosestTimeIsClaimedFirst() {
        val r = matchTimed(listOf(row(dec4, "10:03", 50), row(dec4, "10:00", 50)), mapOf(dec4 to listOf(50L to "10:00")))
        assertEquals(listOf(false, true), r.items.sortedByDescending { it.time }.map { it.alreadySaved })
    }

    @Test fun savedAmountOnTheSameDayIsMarked() {
        val r = match(listOf(row(dec5, "00:40", 105, "Transfer"), row(dec5, "01:27", 25)), mapOf(dec5 to listOf(105L)))
        assertEquals(listOf(false, true), r.items.map { it.alreadySaved })
        assertEquals("Transfer", r.items.single { it.alreadySaved }.name)
    }

    @Test fun sameAmountOnAnotherDayIsNew() {
        val r = match(listOf(row(dec4, "22:32", 26)), mapOf(dec5 to listOf(26L)))
        assertEquals(false, r.items.single().alreadySaved)
    }

    @Test fun amountsAreMatchedOneToOne() {
        val r = match(listOf(row(dec4, "22:32", 26), row(dec4, "08:10", 26)), mapOf(dec4 to listOf(26L)))
        assertEquals(1, r.items.count { it.alreadySaved })
        assertEquals(1, r.items.count { !it.alreadySaved })
    }

    @Test fun incomingAndRepeatedLinesAreDropped() {
        val r = match(
            listOf(
                row(dec4, "11:19", 89, "LINE MAN"),
                row(dec4, "11:19", 89, "LINE MAN"), // same line on an overlapping screenshot
                row(dec4, "11:19", 5000, "iBanking", incoming = true),
            )
        )
        assertEquals(1, r.items.size)
        assertEquals(1, r.incoming)
    }

    @Test fun newestFirst() {
        val r = match(listOf(row(dec4, "11:19", 89), row(dec5, "01:27", 25), row(dec4, "22:52", 222)))
        assertEquals(listOf(2500L, 22200L, 8900L), r.items.map { it.amountSatang })
    }
}
