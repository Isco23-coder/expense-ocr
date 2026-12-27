package app.expensetracker.ocr

import android.content.Context
import app.expensetracker.model.Currency
import java.io.File

/**
 * Keeps what the scanner read from the most recent picture, so a wrong reading can be copied
 * from Settings and sent for a fix. It lives in the app's private cache, holds one scan, and
 * leaves the phone only if the person copies it and sends it.
 */
object ScanLog {
    private fun file(context: Context) = File(context.cacheDir, "last-scan.txt")

    fun format(scan: ReceiptReader.Scan, result: ReceiptReader.Result, currency: Currency, version: String, names: List<String> = emptyList()): String = buildString {
        appendLine("SlipSnap $version · ${currency.code}")
        appendLine("read: amount=${result.amountSatang} date=${result.date} category=${result.category} payment=${result.looksLikePayment}")
        appendLine("lines: left,top,right,bottom <tab> text")
        scan.lines.sortedBy { it.top }.forEach { appendLine("${it.left},${it.top},${it.right},${it.bottom}\t${it.text}") }
        appendLine("--- plain text ---")
        append(scan.text)
        if (names.isNotEmpty()) append("\n--- names in the list ---\n" + names.joinToString("\n"))
    }

    fun write(context: Context, scan: ReceiptReader.Scan, result: ReceiptReader.Result, currency: Currency, version: String, names: List<String> = emptyList()) {
        runCatching { file(context).writeText(format(scan, result, currency, version, names).take(20_000)) }
    }

    fun writeText(context: Context, text: String) {
        runCatching { file(context).writeText(text.take(40_000)) }
    }

    fun read(context: Context): String? = runCatching { file(context).takeIf { it.isFile }?.readText() }.getOrNull()
}
