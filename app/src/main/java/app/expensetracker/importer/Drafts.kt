package app.expensetracker.importer

import app.expensetracker.model.Category
import app.expensetracker.ocr.ReceiptReader
import java.time.LocalDate

/** Values filled in ahead of time, e.g. from a payment notification. */
data class Prefill(
    val amountSatang: Long,
    val date: LocalDate,
    val category: Category?,
    val note: String,
    val source: String,
)

/** A new expense waiting to be reviewed; [imagePath] is the receipt copied into app storage. */
data class Draft(
    val id: Long = System.nanoTime(),
    val imagePath: String?,
    val hash: String? = null,
    val prefill: Prefill? = null,
    /** What was read from the picture while importing it. */
    val scanned: ReceiptReader.Result? = null,
    val pendingId: Long? = null,
)

/** One line of a transaction-list screenshot, ready to be ticked and added. */
data class StatementItem(
    val key: Int,
    val date: LocalDate,
    val time: String?,
    val name: String,
    val amountSatang: Long,
    val category: Category,
    /** An expense with this amount is already saved on this day. */
    val alreadySaved: Boolean,
    /** Why the app isn't sure about this one. Such a line starts unticked. */
    val hint: String? = null,
)

/** An expense in the wallet whose money came back. It is only removed when the person says so. */
data class RefundedSaved(val id: Long, val name: String, val amountSatang: Long, val date: LocalDate, val time: String?, val reason: String)
