package app.expensetracker.ui

import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Color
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
    onPickDate: () -> Unit = {},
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
        contentPadding = PaddingValues(bottom = 130.dp),
    ) {
        item(key = "summary") {
            val label = when {
                filter != null -> "${filter!!.label} · ${date.relativeLabel()}"
                date == LocalDate.now() -> "Spent today"
                else -> "Spent on ${date.shortLabel()}"
            }
            val amount = if (filter == null) dayTotal else shown.sumOf { it.amountSatang }
            Column(Modifier.fillMaxWidth().background(Accent).padding(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MonoLabel(label, Modifier.weight(1f))
                    Box(Modifier.size(44.dp).offset(x = 12.dp).bouncyClick(onClick = onPickDate), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.CalendarMonth, contentDescription = "Pick a date", tint = Ink, modifier = Modifier.size(22.dp))
                    }
                }
                Spacer(Modifier.height(0.dp))
                FitText(numberText(money(amount)), maxSize = 104f, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    val vs = if (date == LocalDate.now()) "yesterday" else date.minusDays(1).shortLabel()
                    ChangeLine(if (filter == null) change else null, "vs $vs", Modifier.weight(1f, fill = false))
                    Spacer(Modifier.width(12.dp))
                    ChangeLine(weekChange, "week ${money(week.total)}", Modifier.weight(1f, fill = false), reverse = true)
                }
            }
            Rule()
        }
        item(key = "week") {
            WeekStrip(date, spendDays, onSelectDate)
            Rule()
        }
        if (slices.isNotEmpty()) {
            item(key = "cats") {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    slices.forEach { s ->
                        val on = filter == s.category
                        Row(
                            Modifier.bouncyClick { filter = if (on) null else s.category }
                                .background(if (on) s.category.color else BgColor).border(2.dp, Ink)
                                .heightIn(min = 44.dp).padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            MonoLabel(s.category.label, size = 11)
                            Text(numberText(money(s.value)), color = Ink, fontFamily = Display, fontSize = 14.sp, maxLines = 1, softWrap = false)
                        }
                    }
                }
                Rule(2.dp)
            }
        }
        item(key = "header") {
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                SectionTitle("${date.relativeLabel()} · ${shown.size} ${if (shown.size == 1) "item" else "items"}", Modifier.weight(1f))
                Row(
                    Modifier.heightIn(min = 44.dp).bouncyClick(onClick = onOpenMonth),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MonoLabel("${ym.title()} ", size = 11)
                    Text(numberText(money(monthTotal)), color = Ink, fontFamily = Display, fontSize = 14.sp, maxLines = 1, softWrap = false)
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Open month", tint = Ink, modifier = Modifier.size(18.dp))
                }
            }
            Rule()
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
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            for (i in 0..6) {
                val d = ws.plusDays(i.toLong())
                DayCell(d, d == selected, d.toEpochDay() in spendDays, !d.isAfter(today), Modifier.weight(1f)) { onSelect(d) }
                if (i < 6) Box(Modifier.width(2.dp).fillMaxHeight().background(Ink))
            }
        }
    }
}

@Composable
private fun DayCell(d: LocalDate, selected: Boolean, hasSpend: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val bg by animateColorAsState(if (selected) Ink else BgColor, label = "cellBg")
    val fg by animateColorAsState(
        when {
            selected -> Accent
            !enabled -> DimColor
            else -> Ink
        }, label = "cellFg",
    )
    Column(
        modifier.height(68.dp).background(bg).bouncyClick(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = "${d.weekdayShort()} ${d.dayOfMonth}" },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        MonoLabel(d.weekdayShort(), color = fg, size = 10)
        Spacer(Modifier.height(2.dp))
        Text(d.dayOfMonth.toString(), color = fg, fontSize = 18.sp, fontFamily = Display)
        Spacer(Modifier.height(4.dp))
        Box(Modifier.size(5.dp).background(if (hasSpend) (if (selected) Accent else Ink) else Color.Transparent))
    }
}

/** "↑ 38% vs yesterday" on the colour block. Up is a warning, down is calm; both read as words too. */
@Composable
private fun ChangeLine(percent: Int?, versus: String, modifier: Modifier = Modifier, reverse: Boolean = false) {
    if (percent == null) { Spacer(modifier); return }
    val arrow = when {
        percent > 0 -> "↑ "
        percent < 0 -> "↓ "
        else -> ""
    }
    val spoken = when {
        percent >= 100 -> "${changeLabel(percent).dropLast(1)} times $versus"
        percent > 0 -> "Up $percent percent, $versus"
        percent < 0 -> "Down ${abs(percent)} percent, $versus"
        else -> "Same, $versus"
    }
    val change = "$arrow${changeLabel(percent)}"
    Row(modifier.clearAndSetSemantics { contentDescription = spoken }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (reverse) { MonoLabel(versus, size = 11); MonoLabel(change, size = 11) }
        else { MonoLabel(change, size = 11); MonoLabel(versus, size = 11) }
    }
}
