package app.expensetracker.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.background
import androidx.compose.material.icons.rounded.DeleteOutline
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
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.graphics.graphicsLayer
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

/**
 * One record on the time rail: the time (or date) on the left, a dot in the category colour, then the record.
 * Swipe the card left to delete it; the red area arms past a line and the card folds away.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun TimelineRow(label: String, e: Expense, onClick: () -> Unit, onDelete: () -> Unit, modifier: Modifier = Modifier) {
    val cat = Category.of(e.category)
    var rowBounds by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    val latestDelete by androidx.compose.runtime.rememberUpdatedState(onDelete)
    val swipe = androidx.compose.material3.rememberSwipeToDismissBoxState(
        confirmValueChange = { v ->
            if (v == androidx.compose.material3.SwipeToDismissBoxValue.EndToStart) latestDelete()
            v == androidx.compose.material3.SwipeToDismissBoxValue.EndToStart
        },
        positionalThreshold = { it * 0.4f },
    )
    Row(modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = MutedColor, fontSize = 12.sp, textAlign = androidx.compose.ui.text.style.TextAlign.End, maxLines = 1, modifier = Modifier.width(50.dp))
        Box(Modifier.width(26.dp).androidx_fill(), contentAlignment = Alignment.Center) {
            Box(Modifier.width(2.dp).androidx_fill().background(LineColor))
            Box(Modifier.size(12.dp).clip(CircleShape).background(cat.color))
        }
        androidx.compose.material3.SwipeToDismissBox(
            state = swipe,
            enableDismissFromStartToEnd = false,
            modifier = Modifier.weight(1f).padding(vertical = 4.dp).clip(RoundedCornerShape(16.dp)),
            backgroundContent = {
                val p = swipe.progress.takeIf { swipe.dismissDirection == androidx.compose.material3.SwipeToDismissBoxValue.EndToStart } ?: 0f
                val armed = swipe.targetValue == androidx.compose.material3.SwipeToDismissBoxValue.EndToStart
                val iconScale by androidx.compose.animation.core.animateFloatAsState(
                    if (armed) 1.25f else 0.8f + p * 0.4f, androidx.compose.animation.core.spring(dampingRatio = 0.4f), label = "bin",
                )
                Row(
                    Modifier.fillMaxSize().background(Danger.copy(alpha = (0.25f + p * 0.75f).coerceAtMost(1f))).padding(end = 18.dp),
                    horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (armed) Text("Release to delete", color = androidx.compose.ui.graphics.Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(8.dp))
                    androidx.compose.material3.Icon(
                        androidx.compose.material.icons.Icons.Rounded.DeleteOutline, contentDescription = "Delete",
                        tint = androidx.compose.ui.graphics.Color.White,
                        modifier = Modifier.androidx_scale(iconScale),
                    )
                }
            },
        ) {
            Row(
                Modifier.fillMaxWidth().background(CardColor)
                    .onGloballyPositioned { rowBounds = it.boundsInRoot() }
                    .bouncyClick(onClick = { RowOrigin.rect = rowBounds; onClick() }).padding(horizontal = 14.dp, vertical = 11.dp),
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
}

private fun Modifier.androidx_scale(f: Float): Modifier = this.then(Modifier.graphicsLayer { scaleX = f; scaleY = f })

private fun Modifier.androidx_fill(): Modifier = this.then(Modifier.fillMaxHeight())

/** The month at a glance: one bar per day, as tall as the day's spending. Tap a bar to open that day. */
@Composable
fun DayBars(
    items: List<Expense>, month: java.time.YearMonth, onPick: (java.time.LocalDate, androidx.compose.ui.geometry.Rect) -> Unit,
    modifier: Modifier = Modifier, selected: java.time.LocalDate? = null, dim: Float = 0f,
) {
    val rects = remember { HashMap<Int, androidx.compose.ui.geometry.Rect>() }
    val totals = remember(items) { items.groupBy { it.epochDay }.mapValues { (_, l) -> l.sumOf { it.amountSatang } } }
    val peak = (totals.values.maxOrNull() ?: 1L).coerceAtLeast(1L).toFloat()
    Row(modifier.fillMaxWidth().height(86.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
        for (d in 1..month.lengthOfMonth()) {
            val date = month.atDay(d)
            val v = totals[date.toEpochDay()] ?: 0L
            Column(
                Modifier.weight(1f).fillMaxHeight()
                    .graphicsLayer { alpha = if (selected != null && date != selected) 1f - 0.65f * dim else 1f }
                    .bouncyClick(enabled = v > 0) { rects[d]?.let { onPick(date, it) } }
                    .semantics { contentDescription = "${date.longLabel()}, ${money(v)}" },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom,
            ) {
                Box(
                    Modifier.fillMaxWidth().height(if (v == 0L) 3.dp else (50f * v / peak).coerceAtLeast(6f).dp)
                        .onGloballyPositioned { rects[d] = it.boundsInRoot() }
                        .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)).background(if (v == 0L) LineColor else Accent),
                )
                Text(if (d == 1 || d % 5 == 0) d.toString() else "", color = MutedColor, fontSize = 9.sp, maxLines = 1, softWrap = false, modifier = Modifier.height(14.dp).padding(top = 3.dp))
            }
        }
    }
}

/** Where the row that was just tapped sits on screen, so the record can open out of it. Read once, then cleared. */
object RowOrigin {
    var rect: androidx.compose.ui.geometry.Rect? = null
    fun take(): androidx.compose.ui.geometry.Rect? = rect.also { rect = null }
}
