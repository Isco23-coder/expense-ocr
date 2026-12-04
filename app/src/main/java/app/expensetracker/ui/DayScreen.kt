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
import androidx.compose.foundation.layout.height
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
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(CardColor).padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Donut(slices, filter, { filter = it }, Modifier.size(92.dp))
                Spacer(Modifier.width(18.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val label = when {
                        filter != null -> "${filter!!.label} · ${date.relativeLabel().lowercase().replaceFirstChar { it.uppercase() }}"
                        date == LocalDate.now() -> "Spent today"
                        else -> "Spent on ${date.shortLabel()}"
                    }
                    AnimatedContent(label, transitionSpec = {
                        (fadeIn() + slideInVertically { it / 2 }) togetherWith (fadeOut() + slideOutVertically { -it / 2 })
                    }, label = "label") { Text(it, color = MutedColor, fontSize = 13.sp) }
                    val amount = if (filter == null) dayTotal else shown.sumOf { it.amountSatang }
                    AnimatedBaht(amount, TextStyle(fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp))
                    Row(
                        Modifier.clip(RoundedCornerShape(8.dp)).bouncyClick(onClick = onOpenMonth).padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("${ym.title()} · ${baht(monthTotal)}", color = MutedColor, fontSize = 12.sp)
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Open month", tint = MutedColor, modifier = Modifier.size(16.dp))
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
        if (slices.isNotEmpty()) {
            item(key = "cats") {
                val total = slices.sumOf { it.value }.coerceAtLeast(1).toFloat()
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(slices, key = { it.category }) { s ->
                        CategoryCard(
                            s, s.value / total, filter == s.category,
                            onClick = { filter = if (filter == s.category) null else s.category },
                            modifier = Modifier.width(128.dp).animateItem(),
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
        }
        item(key = "header") {
            Row(Modifier.fillMaxWidth().height(32.dp), verticalAlignment = Alignment.CenterVertically) {
                SectionTitle("${date.relativeLabel()} · ${shown.size} ${if (shown.size == 1) "item" else "items"}", Modifier.weight(1f))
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
    val bg by animateColorAsState(if (selected) Lime else CardColor, label = "cellBg")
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
            .clip(RoundedCornerShape(22.dp))
            .background(bg)
            .bouncyClick(enabled = enabled, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(d.weekdayShort(), color = fg, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(2.dp))
        Text(d.dayOfMonth.toString(), color = fg, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier.size(4.dp).clip(CircleShape)
                .background(if (hasSpend) (if (selected) BgColor else Lime) else androidx.compose.ui.graphics.Color.Transparent)
        )
    }
}
