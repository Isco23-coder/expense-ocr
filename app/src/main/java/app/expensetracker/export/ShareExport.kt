package app.expensetracker.export

import android.content.Context
import android.content.Intent
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import app.expensetracker.data.Expense
import app.expensetracker.model.Currency
import java.io.File
import java.time.YearMonth

enum class ExportKind(val mime: String, val ext: String) {
    PDF("application/pdf", "pdf"),
    CSV("text/csv", "csv"),
}

/** Writes the month to a file in the cache and returns the share sheet for it. Call off the main thread. */
fun exportIntent(context: Context, month: YearMonth, items: List<Expense>, kind: ExportKind, currency: Currency): Intent {
    val dir = File(context.cacheDir, "exports").apply { mkdirs() }
    dir.listFiles()?.forEach { it.delete() } // only the latest export is kept
    val file = File(dir, "SlipSnap-$month-${currency.code}.${kind.ext}")
    when (kind) {
        ExportKind.CSV -> file.writeText(monthCsv(items, currency), Charsets.UTF_8)
        ExportKind.PDF -> {
            val report = MonthReport(month, items, currency)
            val doc = PdfDocument()
            try {
                repeat(report.pageCount) { i ->
                    val page = doc.startPage(PdfDocument.PageInfo.Builder(MonthReport.W, MonthReport.H, i + 1).create())
                    report.draw(page.canvas, i)
                    doc.finishPage(page)
                }
                file.outputStream().use { doc.writeTo(it) }
            } finally {
                doc.close()
            }
        }
    }
    return shareFile(context, file, kind.mime, "SlipSnap $month (${currency.code})", "Share $month")
}

/** The share sheet for a file in the cache's exports folder. */
fun shareFile(context: Context, file: File, mime: String, subject: String, title: String): Intent {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, subject)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    return Intent.createChooser(send, title).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
}
