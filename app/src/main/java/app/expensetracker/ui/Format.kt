package app.expensetracker.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.expensetracker.model.Currency
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private val fmt = Locale.ENGLISH

/** The wallet being shown. Read inside a composable, so a switch redraws every amount. */
object Money {
    var currency by mutableStateOf(Currency.THB)
}

fun money(satang: Long, currency: Currency = Money.currency): String {
    val nf = NumberFormat.getNumberInstance(Locale.US)
    val hasCents = satang % 100 != 0L
    nf.minimumFractionDigits = if (hasCents) 2 else 0
    nf.maximumFractionDigits = 2
    val body = nf.format(abs(satang) / 100.0)
    return (if (satang < 0) "-" else "") + currency.prefix + body
}

/** Length of an amount as if it were written with a one-character symbol, so sizes don't depend on the wallet. */
fun moneyWidth(satang: Long): Int = money(satang).length - Money.currency.prefix.length + 1

/** "1250.5" style text for the amount field. */
fun plainAmount(satang: Long): String =
    BigDecimal.valueOf(satang).movePointLeft(2).stripTrailingZeros().toPlainString()

fun parseSatang(text: String): Long? {
    val clean = text.replace(",", "").trim()
    if (clean.isEmpty()) return null
    return clean.toBigDecimalOrNull()?.movePointRight(2)?.setScale(0, RoundingMode.HALF_UP)?.toLong()
}

fun LocalDate.longLabel(): String = format(DateTimeFormatter.ofPattern("EEEE, d MMM", fmt))
fun LocalDate.shortLabel(): String = format(DateTimeFormatter.ofPattern("d MMM", fmt))
fun LocalDate.fullLabel(): String = format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy", fmt))
fun LocalDate.weekdayShort(): String = format(DateTimeFormatter.ofPattern("EEE", fmt))

fun LocalDate.relativeLabel(): String {
    val today = LocalDate.now()
    return when (this) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> shortLabel()
    }
}

fun YearMonth.title(): String {
    val name = format(DateTimeFormatter.ofPattern("MMMM", fmt))
    return if (year == YearMonth.now().year) name else "$name $year"
}

fun YearMonth.fullTitle(): String = format(DateTimeFormatter.ofPattern("MMMM yyyy", fmt))

fun timeOf(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("HH:mm", fmt))

fun epochToDate(epochDay: Long): LocalDate = LocalDate.ofEpochDay(epochDay)
fun epochToMonth(epochDay: Long): YearMonth = YearMonth.from(LocalDate.ofEpochDay(epochDay))

/** Whole-percent change from [before] to [now]; null when there is nothing to compare with. */
fun changePercent(now: Long, before: Long): Int? =
    if (before <= 0L) null else Math.round((now - before) * 100.0 / before).toInt()

/** "38%" for an ordinary change, "4.7×" once spending has at least doubled. Takes the signed percent. */
fun changeLabel(percent: Int): String {
    if (percent < 100) return "${Math.abs(percent)}%"
    val tenths = (100 + percent + 5) / 10
    return if (tenths % 10 == 0) "${tenths / 10}×" else "${tenths / 10}.${tenths % 10}×"
}

/** An average in satang rounded to whole baht, so it never shows stray satang. */
fun averageMoney(totalSatang: Long, count: Int): Long =
    if (count <= 0) 0L else Math.round(totalSatang.toDouble() / count / 100.0) * 100
