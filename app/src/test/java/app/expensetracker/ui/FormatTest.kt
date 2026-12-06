package app.expensetracker.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FormatTest {
    @Test fun moreThanYesterday() = assertEquals(38, changePercent(57_900, 42_000))
    @Test fun lessThanYesterday() = assertEquals(-50, changePercent(10_000, 20_000))
    @Test fun sameAsYesterday() = assertEquals(0, changePercent(12_345, 12_345))
    @Test fun nothingSpentYesterday() = assertNull(changePercent(57_900, 0))
    @Test fun spentNothingToday() = assertEquals(-100, changePercent(0, 42_000))
    @Test fun roundsToWholePercent() = assertEquals(13, changePercent(113, 100)) // 13.0
    @Test fun smallChangeStaysPercent() = assertEquals("38%", changeLabel(38))
    @Test fun decreaseStaysPercent() = assertEquals("50%", changeLabel(-50))
    @Test fun justUnderDouble() = assertEquals("99%", changeLabel(99))
    @Test fun doubledShowsMultiple() = assertEquals("2×", changeLabel(100))
    @Test fun bigJumpShowsMultiple() = assertEquals("4.7×", changeLabel(365))
}

class WeekUsageTest {
    private val sunday = java.time.LocalDate.of(2026, 12, 6)
    private fun spend(day: java.time.LocalDate, baht: Long) =
        app.expensetracker.data.Expense(amountSatang = baht * 100, category = "FOOD", epochDay = day.toEpochDay())

    @Test fun finishedWeekIsComparedInFull() {
        val items = listOf(spend(sunday, 100), spend(sunday.minusDays(6), 50), spend(sunday.minusDays(7), 100), spend(sunday.minusDays(13), 100))
        val w = weekUsage(items, sunday, today = sunday.plusDays(30))
        assertEquals(15_000L, w.total)
        assertEquals(20_000L, w.before)
    }

    @Test fun runningWeekIsComparedUpToToday() {
        val wed = java.time.LocalDate.of(2026, 12, 2) // Mon 30 Nov .. Sun 6 Dec
        val items = listOf(
            spend(wed, 300), spend(wed.minusDays(2), 100), // this week so far: 400
            spend(wed.minusDays(7), 200), spend(wed.minusDays(9), 100), // last week up to Wednesday: 300
            spend(wed.minusDays(4), 9_999), // last week's Saturday: left out
        )
        val w = weekUsage(items, wed, today = wed)
        assertEquals(40_000L, w.total)
        assertEquals(30_000L, w.before)
    }

    @Test fun otherWeeksAreIgnored() {
        val w = weekUsage(listOf(spend(sunday.plusDays(1), 500), spend(sunday.minusDays(20), 500)), sunday, today = sunday)
        assertEquals(0L, w.total)
        assertEquals(0L, w.before)
    }
}
