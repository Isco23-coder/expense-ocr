package app.expensetracker.statement

import app.expensetracker.importer.RefundedSaved
import app.expensetracker.importer.StatementItem
import app.expensetracker.model.Category
import app.expensetracker.ocr.ReceiptReader
import app.expensetracker.ocr.StatementParser
import app.expensetracker.ui.money
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Where every row of a statement went. The counts always add up to [rows]. */
data class PdfReview(
    val rows: Int,
    val from: LocalDate,
    val to: LocalDate,
    /** Certainly not in the wallet: ticked. */
    val missing: List<Entry>,
    /** In doubt (maybe saved, maybe refunded): shown first and never ticked. */
    val check: List<Entry>,
    val saved: Int,
    val paidBack: Int,
    val moneyIn: Int,
    val problems: List<String>,
    /** Expenses in the wallet whose money came back. */
    val stillSaved: List<RefundedSaved> = emptyList(),
    /** The wallet it was compared with; the rows are saved there. */
    val profile: String,
) {
    data class Entry(val item: StatementItem, val hint: String?)

    companion object {
        /** Compares a proven statement with what is saved. Newest payment first. */
        fun of(ledger: Ledger, saved: List<LedgerMatcher.Saved>, profile: String): PdfReview {
            val payments = ledger.rows.withIndex().filter { (_, r) -> r.out }
            val gone = payments.indices.filter { payments[it].index in ledger.paidBack }.toSet()
            val matches = LedgerMatcher.match(payments.map { it.value }, saved, gone)
            val still = mutableListOf<RefundedSaved>()
            val missing = mutableListOf<Entry>()
            val check = mutableListOf<Entry>()
            payments.zip(matches).forEach { (indexed, m) ->
                val (i, r) = indexed
                val name = StatementParser.friendlyDetail(r.detail).ifBlank { "Payment" }
                val item = StatementItem(
                    key = i, date = r.at.toLocalDate(), time = "%02d:%02d".format(Locale.US, r.at.hour, r.at.minute), name = name,
                    amountSatang = r.amount, category = ReceiptReader.findCategory(name) ?: Category.OTHER, alreadySaved = false,
                )
                if (m.state == LedgerMatcher.State.SAVED) m.hint?.let { s ->
                    val reason = if (i in ledger.paidBack) "Refunded right after"
                    else ledger.returnedLater[i]?.let { "Maybe refunded ${day(it.toLocalDate())} " + "%02d:%02d".format(Locale.US, it.hour, it.minute) }
                    if (reason != null) still += RefundedSaved(s.id, s.note.ifBlank { name }, s.amount, LocalDate.ofEpochDay(s.epochDay), s.time, reason)
                }
                if (i in ledger.paidBack) return@forEach
                val other = m.hint?.let { h -> h.note.ifBlank { "no note" }.take(30) }
                when (m.state) {
                    LedgerMatcher.State.SAVED -> Unit
                    LedgerMatcher.State.CHECK -> check += Entry(item, "Saved ${day(LocalDate.ofEpochDay(m.hint!!.epochDay))}: $other")
                    LedgerMatcher.State.MISSING -> {
                        val hint = ledger.returnedLater[i]?.let { "Maybe refunded: ${money(r.amount)} came back ${day(it.toLocalDate())} " + "%02d:%02d".format(Locale.US, it.hour, it.minute) }
                            ?: m.hint?.let { "Same amount also saved at ${it.time}" }
                        // Any doubt goes to a person instead of being ticked for them.
                        if (hint == null) missing += Entry(item, null) else check += Entry(item, hint)
                    }
                }
            }
            return PdfReview(
                rows = ledger.rows.size,
                from = ledger.rows.first().at.toLocalDate(),
                to = ledger.rows.last().at.toLocalDate(),
                missing = missing.reversed(),
                check = check.reversed(),
                saved = matches.withIndex().count { (k, m) -> k !in gone && m.state == LedgerMatcher.State.SAVED },
                paidBack = ledger.paidBack.size,
                moneyIn = ledger.rows.count { !it.out },
                problems = ledger.problems,
                stillSaved = still.reversed(),
                profile = profile,
            )
        }

        private fun day(d: LocalDate) = d.format(DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH))
    }
}

/** The step a statement import is at. */
sealed interface PdfImportState {
    data object Reading : PdfImportState
    data class Password(val wrong: Boolean) : PdfImportState
    data class Failed(val message: String) : PdfImportState
    data class Ready(val review: PdfReview) : PdfImportState
}
