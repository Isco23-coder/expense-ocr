package app.expensetracker.export

import app.expensetracker.data.Expense
import app.expensetracker.model.Category
import app.expensetracker.model.Currency
import app.expensetracker.ui.epochToDate
import app.expensetracker.ui.timeOf
import java.math.BigDecimal

/** A month's expenses as a spreadsheet file: one row per expense, oldest first. */
fun monthCsv(items: List<Expense>, currency: Currency = Currency.THB): String {
    val sb = StringBuilder("﻿") // byte-order mark so Excel reads Thai and Burmese notes correctly
    sb.append("Date,Time,Category,Note,Amount (${currency.code})\r\n")
    items.sortedWith(compareBy({ it.epochDay }, { it.createdAt })).forEach { e ->
        sb.append(epochToDate(e.epochDay)).append(',')
            .append(timeOf(e.createdAt)).append(',')
            .append(cell(Category.of(e.category).label)).append(',')
            .append(cell(e.note)).append(',')
            .append(amountText(e.amountSatang)).append("\r\n")
    }
    return sb.toString()
}

/** "1250.50": a plain number a spreadsheet can add up. */
fun amountText(satang: Long): String = BigDecimal.valueOf(satang).movePointLeft(2).setScale(2).toPlainString()

/** Quotes a text cell and defuses spreadsheet formulas, since notes come from OCR and typing. */
internal fun cell(text: String): String {
    val safe = if (text.isNotEmpty() && text[0] in "=+-@\t\r") "'$text" else text
    return if (safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
}
