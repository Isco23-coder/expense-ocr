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
                row(dec4, "11:19", 89, "LINE MAN").copy(picture = 1), // same line on an overlapping screenshot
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

    // ---------- refunds ----------
    private val bolt = "WWW.2C2P.COM*2C2P BOLT BA..."
    private val void = "Voided : WWW.2C2P.COM*2C2P ..."
    private val dec26 = LocalDate.of(2026, 12, 26)
    /** Two rides cancelled and charged again, as the wallet lists them (newest first). */
    private val rides = listOf(
        row(dec26, "16:20", 112, bolt), row(dec26, "16:07", 261, void, incoming = true), row(dec26, "15:49", 223, void, incoming = true),
        row(dec26, "15:49", 261, bolt), row(dec26, "15:47", 223, bolt), row(dec26, "11:47", 205, "Lotus's"),
    )
    private fun with(rows: List<StatementRow>, saved: Map<LocalDate, List<StatementMatcher.Saved>>) =
        runBlocking { StatementMatcher.match(rows) { saved[LocalDate.ofEpochDay(it)].orEmpty() } }

    @Test fun voidedPaymentsAreNotSpending() {
        val r = match(rides)
        assertEquals(listOf(11200L, 20500L), r.items.map { it.amountSatang })
        assertEquals(mapOf(dec26 to 2), r.refundedByDay)
        assertEquals(0, r.incoming)
        assertEquals(emptyList<RefundedSaved>(), r.stillSaved)
    }

    @Test fun aVoidInAnotherScreenshotStillCounts() {
        // Overlapping pictures: the voids are seen twice and must cancel only one payment each.
        val more = rides + rides.take(3).map { it.copy(picture = 1) } + row(dec26, "09:00", 261, bolt)
        assertEquals(listOf(11200L, 20500L, 26100L), match(more).items.map { it.amountSatang })
        assertEquals("09:00", match(more).items.last().time)
    }

    @Test fun aRefundedPaymentAlreadySavedIsOfferedForRemoval() {
        val saved = mapOf(dec26 to listOf(StatementMatcher.Saved(26100, "15:49", 7, "Bolt"), StatementMatcher.Saved(11200, "16:20", 8, "Bolt")))
        val r = with(rides, saved)
        assertEquals(listOf(7L), r.stillSaved.map { it.id })
        assertEquals("Refunded 26 Dec 16:07", r.stillSaved.single().reason)
        assertEquals(listOf(true, false), r.items.map { it.alreadySaved })
        // The picture only shows the void; the payment was saved the evening before.
        val only = with(listOf(row(dec26, "00:10", 261, void, incoming = true)), mapOf(dec26.minusDays(1) to listOf(StatementMatcher.Saved(26100, "23:50", 9, "Bolt"))))
        assertEquals(listOf(9L), only.stillSaved.map { it.id })
    }

    @Test fun aRealPaymentIsNotCancelledByOtherMoney() {
        // Someone sends the same amount, a void of another amount, and a payment made after the void.
        val r = match(listOf(
            row(dec5, "18:00", 100, "Transfer from SOMCHAI", incoming = true), row(dec5, "12:00", 100, "Transfer to NARIN"),
            row(dec5, "11:00", 90, void, incoming = true), row(dec5, "10:00", 91, bolt),
            row(dec5, "09:00", 50, void, incoming = true), row(dec5, "09:30", 50, bolt),
        ))
        assertEquals(3, r.items.size)
        assertEquals(emptyList<String>(), r.items.mapNotNull { it.hint })
        assertEquals(3, r.incoming)
    }

    @Test fun anUnlabelledLaterReturnIsLeftToThePerson() {
        val r = match(listOf(row(dec5, "15:00", 219, "Card payment", incoming = true), row(dec5, "12:00", 219, "Card payment")))
        assertEquals("Maybe refunded 5 Dec 15:00", r.items.single().hint)
    }

    @Test fun everyWayAShopSaysRefundIsUnderstood() {
        for (label in listOf(
            "Grab - Refund", "Grab-Refund", "Grab - Refunded", "Grab (Refund)", "Refund : Grab", "Refund from Grab", "Refund Grab",
            "Voided : Grab", "Void Grab", "Grab - Voided", "Grab Reversal", "Cancelled - Grab", "GRAB - REFUND", "Grab - Refurd", "Grab - Refund.",
        )) {
            val r = match(listOf(row(dec5, "18:13", 213, "Grab"), row(dec5, "17:55", 207, label, incoming = true), row(dec5, "17:50", 207, "Grab")))
            assertEquals(label, listOf(21300L), r.items.map { it.amountSatang })
            assertEquals(label, mapOf(dec5 to 1), r.refundedByDay)
        }
    }

    @Test fun moneyBackWithoutAReadableLabelIsNeverTickedAsSpending() {
        // Thai wording comes out of the scanner as noise.
        for (noise in listOf("", "Auuuu", "GrabFin", "Grab - quiu")) {
            val r = match(listOf(row(dec5, "17:55", 207, noise, incoming = true), row(dec5, "17:50", 207, "Grab")))
            assertEquals("'$noise'", "Maybe refunded 5 Dec 17:55", r.items.single().hint)
        }
    }

    @Test fun aRefundOfAnotherAmountIsMentioned() {
        val r = match(listOf(row(dec5, "17:55", 50, "Grab - Refund", incoming = true), row(dec5, "17:50", 207, "Grab")))
        assertEquals(listOf("฿50 refund from Grab, 5 Dec 17:55"), r.loose)
        assertEquals(1, r.items.size)
    }

    @Test fun aSavedGrabRideThatWasRefundedIsOfferedForRemoval() {
        val r = with(
            listOf(row(dec5, "17:55", 207, "Grab - Refund", incoming = true), row(dec5, "17:50", 207, "Grab")),
            mapOf(dec5 to listOf(StatementMatcher.Saved(20700, "17:50", 5, "Grab · 17:50"))),
        )
        assertEquals(listOf(5L), r.stillSaved.map { it.id })
        assertEquals("Refunded 5 Dec 17:55", r.stillSaved.single().reason)
    }

    // ---------- overlapping pictures ----------

    @Test fun aThaiShopReadDifferentlyInTwoPicturesIsOnePayment() {
        val r = match(listOf(row(dec5, "16:56", 112, "Su nudi"), row(dec5, "16:56", 112, "nu nuuni").copy(picture = 1), row(dec5, "16:50", 5, "douuv").copy(picture = 1)))
        assertEquals(listOf(11200L, 500L), r.items.map { it.amountSatang })
    }

    @Test fun twoEqualPaymentsInOneMinuteAreBothKept() {
        val two = listOf(row(dec5, "08:10", 30, "BTS"), row(dec5, "08:10", 30, "BTS"))
        assertEquals(2, match(two).items.size)
        // Also when another picture shows them again, or only one of them.
        assertEquals(2, match(two + two.map { it.copy(picture = 1) }).items.size)
        assertEquals(2, match(two.take(1).map { it.copy(picture = 1) } + two).items.size)
    }

    @Test fun aLineAboveTheDateHeaderIsNotTickedUnlessAnotherPictureDatesIt() {
        val cut = row(dec4, "23:10", 45, "Grab").copy(dateGuessed = true)
        assertEquals("The picture doesn't show its day", match(listOf(cut)).items.single().hint)
        val r = match(listOf(cut, row(dec5, "23:10", 45, "Grab").copy(picture = 1)))
        assertEquals(dec5, r.items.single().date)
        assertEquals(null, r.items.single().hint)
    }

    @Test fun anUnreadLineIsReportedUnlessAnotherPictureHasIt() {
        val lost = listOf(app.expensetracker.ocr.UnreadLine(dec5, "16:50"))
        assertEquals(listOf("5 Dec 16:50"), StatementMatcher.unread(lost, listOf(row(dec5, "16:49", 9))))
        assertEquals(emptyList<String>(), StatementMatcher.unread(lost, listOf(row(dec5, "16:50", 9).copy(picture = 1))))
    }
}
