package app.expensetracker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.expensetracker.data.Expense
import app.expensetracker.model.Category

/**
 * How the money split between categories, as one slim bar, with a chip per category under it.
 * Tap a chip to show only that category's records; tap it again to see everything.
 */
@Composable
fun CategoryFilter(items: List<Expense>, selected: Category?, onSelect: (Category?) -> Unit, modifier: Modifier = Modifier) {
    val slices = remember(items) { slicesOf(items) }
    if (slices.size < 1) return
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            slices.forEach { s ->
                Box(Modifier.weight(s.value.coerceAtLeast(1L).toFloat()).height(10.dp).background(s.category.color))
            }
        }
        Spacer(Modifier.height(10.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(slices, key = { it.category }) { s ->
                val on = selected == s.category
                Row(
                    Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(14.dp))
                        .background(if (on) s.category.color else CardColor)
                        .bouncyClick { onSelect(if (on) null else s.category) }
                        .semantics { contentDescription = "${s.category.label}, ${money(s.value)}"; this.selected = on }
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!on) Box(Modifier.size(10.dp).clip(CircleShape).background(s.category.color))
                    if (!on) Spacer(Modifier.width(8.dp))
                    Text(s.category.label, color = if (on) OnAccent else TextColor, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.width(8.dp))
                    Text(numberText(money(s.value)), color = if (on) OnAccent else MutedColor, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

/** A date line above one day's records in the month list: the day on the left, what it added up to on the right. */
@Composable
fun DayHeader(label: String, total: Long, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(top = 18.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = TextColor, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        Text(numberText(money(total)), color = MutedColor, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
    }
}

/** One record on the time rail: the time (or date) on the left, a dot in the category colour, then the record. */
@Composable
fun TimelineRow(label: String, e: Expense, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val cat = Category.of(e.category)
    Row(modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = MutedColor, fontSize = 12.sp, textAlign = androidx.compose.ui.text.style.TextAlign.End, maxLines = 1, modifier = Modifier.width(50.dp))
        Box(Modifier.width(26.dp).androidx_fill(), contentAlignment = Alignment.Center) {
            Box(Modifier.width(2.dp).androidx_fill().background(LineColor))
            Box(Modifier.size(12.dp).clip(CircleShape).background(cat.color))
        }
        Row(
            Modifier.weight(1f).padding(vertical = 4.dp).clip(RoundedCornerShape(16.dp)).background(CardColor)
                .bouncyClick(onClick = onClick).padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(e.note.ifBlank { cat.label }, color = TextColor, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Text(cat.label, color = MutedColor, fontSize = 12.sp)
            }
            Spacer(Modifier.width(10.dp))
            Text(numberText(money(e.amountSatang)), color = TextColor, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
        }
    }
}

private fun Modifier.androidx_fill(): Modifier = this.then(Modifier.fillMaxHeight())

/** The month at a glance: one bar per day, as tall as the day's spending. Tap a bar to open that day. */
@Composable
fun DayBars(items: List<Expense>, month: java.time.YearMonth, onOpenDay: (java.time.LocalDate) -> Unit, modifier: Modifier = Modifier) {
    val totals = remember(items) { items.groupBy { it.epochDay }.mapValues { (_, l) -> l.sumOf { it.amountSatang } } }
    val peak = (totals.values.maxOrNull() ?: 1L).coerceAtLeast(1L).toFloat()
    Row(modifier.fillMaxWidth().height(86.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
        for (d in 1..month.lengthOfMonth()) {
            val date = month.atDay(d)
            val v = totals[date.toEpochDay()] ?: 0L
            Column(
                Modifier.weight(1f).fillMaxHeight().bouncyClick(enabled = v > 0) { onOpenDay(date) }
                    .semantics { contentDescription = "${date.longLabel()}, ${money(v)}" },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom,
            ) {
                Box(
                    Modifier.fillMaxWidth().height(if (v == 0L) 3.dp else (50f * v / peak).coerceAtLeast(6f).dp)
                        .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)).background(if (v == 0L) LineColor else Accent),
                )
                Text(if (d == 1 || d % 5 == 0) d.toString() else "", color = MutedColor, fontSize = 9.sp, maxLines = 1, softWrap = false, modifier = Modifier.height(14.dp).padding(top = 3.dp))
            }
        }
    }
}
