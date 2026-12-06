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
