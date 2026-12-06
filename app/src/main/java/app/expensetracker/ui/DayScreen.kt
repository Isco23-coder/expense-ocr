package app.expensetracker.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlin.math.abs
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.expensetracker.data.Expense
import app.expensetracker.model.Category
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

@Composable
fun DayScreen(
    all: List<Expense>,
    date: LocalDate,
    onSelectDate: (LocalDate) -> Unit,
    onOpenMonth: () -> Unit,
    onOpen: (Expense) -> Unit,
    onDelete: (Expense) -> Unit,
) {
    val epoch = date.toEpochDay()
    val dayItems = remember(all, epoch) { all.filter { it.epochDay == epoch } }
    val ym = YearMonth.from(date)
    val monthTotal = remember(all, ym) { all.filter { epochToMonth(it.epochDay) == ym }.sumOf { it.amountSatang } }
    val spendDays = remember(all) { all.mapTo(HashSet()) { it.epochDay } }
    val slices = remember(dayItems) { slicesOf(dayItems) }
    val dayTotal = dayItems.sumOf { it.amountSatang }
    val prevTotal = remember(all, epoch) { all.filter { it.epochDay == epoch - 1 }.sumOf { it.amountSatang } }
    val change = changePercent(dayTotal, prevTotal)
    val week = remember(all, epoch) { weekUsage(all, date) }
    val weekChange = changePercent(week.total, week.before)
    var filter by remember(epoch) { mutableStateOf<Category?>(null) }
    val shown = if (filter == null) dayItems else dayItems.filter { Category.of(it.category) == filter }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 150.dp),
    ) {
        item(key = "week") {
            WeekStrip(date, spendDays, onSelectDate)
            Spacer(Modifier.height(16.dp))
        }
        item(key = "summary") {
            Column(
                Modifier.fillMaxWidth().clip(TornBottomShape(20.dp, 14.dp, 8.dp)).background(CardColor)
                    .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 24.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val label = when {
                            filter != null -> "${filter!!.label} · ${date.relativeLabel().lowercase().replaceFirstChar { it.uppercase() }}"
                            date == LocalDate.now() -> "Spent today"
                            else -> "Spent on ${date.shortLabel()}"
                        }
                        AnimatedContent(label, transitionSpec = {
                            (fadeIn() + slideInVertically { it / 2 }) togetherWith (fadeOut() + slideOutVertically { -it / 2 })
                        }, label = "label") { Text(it, color = MutedColor, fontSize = 13.sp) }
                        val amount = if (filter == null) dayTotal else shown.sumOf { it.amountSatang }
                        AnimatedMoney(
                            amount,
                            TextStyle(fontSize = heroSize(amount), fontWeight = FontWeight.SemiBold, letterSpacing = (-1).sp),
                            color = Accent,
                        )
                        if (filter == null && change != null) {
                            val vs = if (date == LocalDate.now()) "yesterday" else date.minusDays(1).shortLabel()
                            ChangeChip(change, vs)
                        }
                    }
                    Spacer(Modifier.width(16.dp))
                    Donut(slices, filter, { filter = it }, Modifier.size(72.dp))
                }
                Spacer(Modifier.height(14.dp))
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 32.dp).clip(RoundedCornerShape(8.dp)).bouncyClick(onClick = onOpenMonth),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Text("${ym.title()} so far", color = MutedColor, fontSize = 14.sp)
                    Canvas(Modifier.weight(1f).height(2.dp).padding(horizontal = 8.dp).align(Alignment.Bottom).offset(y = (-8).dp)) {
                        drawLine(
                            DimColor, Offset(0f, 0f), Offset(size.width, 0f), strokeWidth = 1.5.dp.toPx(),
                            cap = StrokeCap.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.1f, 5.dp.toPx())),
                        )
                    }
                    Text(numberText(money(monthTotal)), color = TextColor, fontSize = 15.sp, fontFamily = NumFont, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Open month", tint = MutedColor, modifier = Modifier.size(16.dp).align(Alignment.CenterVertically))
                }
                WeekLine(week.total, weekChange)
            }
            Spacer(Modifier.height(14.dp))
        }
        if (slices.isNotEmpty()) {
            item(key = "cats") {
                val total = slices.sumOf { it.value }.coerceAtLeast(1).toFloat()
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Large system text: two cards across so names and amounts are not cut off.
                    val cols = if (LocalDensity.current.fontScale > 1.15f) 2 else 3
                    slices.chunked(cols).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { s ->
                                CategoryCard(
                                    s, s.value / total, filter == s.category,
                                    onClick = { filter = if (filter == s.category) null else s.category },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
        }
        item(key = "header") {
            Row(Modifier.fillMaxWidth().height(32.dp), verticalAlignment = Alignment.CenterVertically) {
                SectionTitle("${date.relativeLabel()} · ${shown.size} ${if (shown.size == 1) "item" else "items"}", Modifier.weight(1f))
                if (filter == null && shown.isNotEmpty()) Text("Swipe left to delete", color = DimColor, fontSize = 12.sp)
                AnimatedVisibility(filter != null, enter = fadeIn() + expandHorizontally(), exit = fadeOut() + shrinkHorizontally()) {
                    val c = filter ?: Category.OTHER
                    Row(
                        Modifier.clip(CircleShape).background(c.color.copy(alpha = 0.16f))
                            .bouncyClick { filter = null }.padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(c.label, color = c.color, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Icon(Icons.Rounded.Close, contentDescription = "Clear filter", tint = c.color, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
        if (shown.isEmpty()) {
            item(key = "empty-$epoch") {
                EmptyState(
                    "Nothing spent on this day yet.\nAdd a screenshot or take a photo of a receipt.",
                    Modifier.animateItem(),
                )
            }
        }
        itemsIndexed(shown, key = { _, e -> e.id }) { i, e ->
            ExpenseRow(
                e, onClick = { onOpen(e) }, onDelete = { onDelete(e) },
                modifier = Modifier.animateItem().staggerIn(i, epoch to filter),
            )
        }
    }
}

/** Seven days; swipe sideways for other weeks. Future days are disabled. */
@Composable
private fun WeekStrip(selected: LocalDate, spendDays: Set<Long>, onSelect: (LocalDate) -> Unit) {
    val today = LocalDate.now()
    val thisWeek = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    var weekStart by remember { mutableStateOf(selected.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))) }
    LaunchedEffect(selected) { weekStart = selected.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) }
    var drag by remember { mutableFloatStateOf(0f) }

    AnimatedContent(
        targetState = weekStart,
        transitionSpec = {
            val forward = targetState > initialState
            (slideInHorizontally { if (forward) it else -it } + fadeIn()) togetherWith
                (slideOutHorizontally { if (forward) -it else it } + fadeOut())
        },
        modifier = Modifier.pointerInput(Unit) {
            detectHorizontalDragGestures(
                onDragEnd = {
                    if (drag < -80f && weekStart < thisWeek) weekStart = weekStart.plusWeeks(1)
                    else if (drag > 80f) weekStart = weekStart.minusWeeks(1)
                    drag = 0f
                },
                onDragCancel = { drag = 0f },
            ) { _, dx -> drag += dx }
        },
        label = "week",
    ) { ws ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            for (i in 0..6) {
                val d = ws.plusDays(i.toLong())
                DayCell(d, d == selected, d.toEpochDay() in spendDays, !d.isAfter(today)) { onSelect(d) }
            }
        }
    }
}

@Composable
private fun DayCell(d: LocalDate, selected: Boolean, hasSpend: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val bg by animateColorAsState(if (selected) Accent else CardColor, label = "cellBg")
    val fg by animateColorAsState(
        when {
            selected -> BgColor
            !enabled -> DimColor
            else -> TextColor
        }, label = "cellFg",
    )
    val lift by animateFloatAsState(if (selected) 1.08f else 1f, spring(dampingRatio = 0.5f), label = "lift")
    Column(
        Modifier
            .graphicsLayer { scaleX = lift; scaleY = lift }
            .size(width = 44.dp, height = 66.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .bouncyClick(enabled = enabled, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(d.weekdayShort(), color = fg, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(2.dp))
        Text(d.dayOfMonth.toString(), color = fg, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, fontFamily = NumFont)
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier.size(4.dp).clip(CircleShape)
                .background(if (hasSpend) (if (selected) BgColor else Accent) else androidx.compose.ui.graphics.Color.Transparent)
        )
    }
}

/** "↑ 38% vs yesterday", or "↑ 4.7× yesterday" once it has doubled: spending more than the day before is amber, less is teal. */
@Composable
private fun ChangeChip(percent: Int, versus: String) {
    val color = when {
        percent > 0 -> Warn
        percent < 0 -> Good
        else -> MutedColor
    }
    val arrow = when {
        percent > 0 -> "↑ "
        percent < 0 -> "↓ "
        else -> ""
    }
    val spoken = when {
        percent >= 100 -> "${changeLabel(percent).dropLast(1)} times $versus"
        percent > 0 -> "Up $percent percent compared with $versus"
        percent < 0 -> "Down ${abs(percent)} percent compared with $versus"
        else -> "Same as $versus"
    }
    Row(
        Modifier.clearAndSetSemantics { contentDescription = spoken },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            "$arrow${changeLabel(percent)}", color = color, fontSize = 13.sp, fontFamily = NumFont, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(color.copy(alpha = 0.14f)).padding(horizontal = 8.dp, vertical = 3.dp),
        )
        Text(if (percent >= 100) versus else "vs $versus", color = MutedColor, fontSize = 13.sp)
    }
}

/** The week from Monday, with its change against the same days a week earlier under the label. */
@Composable
private fun WeekLine(total: Long, change: Int?) {
    val color = when {
        change == null -> MutedColor
        change > 0 -> Warn
        change < 0 -> Good
        else -> MutedColor
    }
    val spoken = when {
        change == null -> "This week ${money(total)}"
        change >= 100 -> "This week ${money(total)}, ${changeLabel(change).dropLast(1)} times last week"
        change > 0 -> "This week ${money(total)}, up $change percent on last week"
        change < 0 -> "This week ${money(total)}, down ${abs(change)} percent on last week"
        else -> "This week ${money(total)}, same as last week"
    }
    Row(
        Modifier.fillMaxWidth().padding(top = 6.dp).clearAndSetSemantics { contentDescription = spoken },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("This week", color = MutedColor, fontSize = 14.sp)
            if (change != null) {
                val arrow = if (change > 0) "↑ " else if (change < 0) "↓ " else ""
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("$arrow${changeLabel(change)}", color = color, fontSize = 12.sp, fontFamily = NumFont, fontWeight = FontWeight.SemiBold)
                    Text("vs last week", color = DimColor, fontSize = 12.sp)
                }
            }
        }
        Spacer(Modifier.width(10.dp))
        Text(numberText(money(total)), color = TextColor, fontSize = 15.sp, fontFamily = NumFont, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
    }
}
