package app.expensetracker.ui

import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.foundation.border
import android.widget.Toast
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import app.expensetracker.export.ExportKind
import app.expensetracker.export.exportIntent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.expensetracker.data.Expense
import app.expensetracker.model.Category
import java.time.LocalDate
import java.time.YearMonth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MonthScreen(
    all: List<Expense>,
    month: YearMonth,
    onShift: (Long) -> Unit,
    onOpenDay: (LocalDate) -> Unit,
    onOpen: (Expense) -> Unit,
    onDelete: (Expense) -> Unit,
) {
    val items = remember(all, month) { all.filter { epochToMonth(it.epochDay) == month } }
    val total = items.sumOf { it.amountSatang }
    val length = month.lengthOfMonth()
    val dayTotals = remember(items, month) {
        LongArray(length).also { arr -> items.forEach { arr[epochToDate(it.epochDay).dayOfMonth - 1] += it.amountSatang } }
    }
    val today = LocalDate.now()
    val isCurrent = month == YearMonth.from(today)
    val daysCounted = if (isCurrent) today.dayOfMonth else length
    val avg = averageMoney(total, daysCounted)
    val slices = remember(items) { slicesOf(items) }
    val byDay = remember(items) { items.groupBy { it.epochDay }.toSortedMap(reverseOrder()).toList() }

    val context = LocalContext.current
    val wallet = Money.currency
    val scope = rememberCoroutineScope()
    var exportOpen by remember { mutableStateOf(false) }
    val export = { kind: ExportKind ->
        exportOpen = false
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { exportIntent(context, month, items, kind, wallet) } }
                .onSuccess { context.startActivity(it) }
                .onFailure { Toast.makeText(context, "Couldn't make the ${kind.ext.uppercase()} file", Toast.LENGTH_SHORT).show() }
        }
    }

    var selectedBar by remember(month) { mutableStateOf<Int?>(null) }
    var lastBar by remember(month) { mutableIntStateOf(0) }
    var sheetCategory by remember { mutableStateOf<Category?>(null) }

    val offset = month.atDay(1).dayOfWeek.value - 1
    val weekCount = (length + offset + 6) / 7
    val weekTotals = remember(dayTotals, month) {
        LongArray(weekCount).also { arr -> dayTotals.forEachIndexed { i, v -> arr[(i + offset) / 7] += v } }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 130.dp),
    ) {
        item(key = "total") {
            Column(Modifier.fillMaxWidth().background(Accent).padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { onShift(-1) }) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Previous month", tint = Ink)
                    }
                    AnimatedContent(
                        month,
                        transitionSpec = {
                            val fwd = targetState > initialState
                            (slideInHorizontally { if (fwd) it / 2 else -it / 2 } + fadeIn()) togetherWith
                                (slideOutHorizontally { if (fwd) -it / 2 else it / 2 } + fadeOut())
                        },
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.Center,
                        label = "month",
                    ) { m ->
                                                Text(m.fullTitle().uppercase(), color = Ink, fontFamily = LabelFont, fontWeight = FontWeight.Bold, fontSize = 13.sp, letterSpacing = 1.4.sp, modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                    IconButton(onClick = { onShift(1) }, enabled = !isCurrent && month < YearMonth.from(today)) {
                        Icon(
                            Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Next month",
                            tint = if (!isCurrent && month < YearMonth.from(today)) Ink else Ink.copy(alpha = 0.35f),
                        )
                    }
                    Box {
                        IconButton(onClick = { exportOpen = true }, enabled = items.isNotEmpty()) {
                            Icon(Icons.Rounded.IosShare, contentDescription = "Share this month", tint = if (items.isNotEmpty()) Ink else Ink.copy(alpha = 0.35f))
                        }
                        DropdownMenu(exportOpen, { exportOpen = false }, containerColor = BgColor, shape = RectangleShape) {
                            DropdownMenuItem(text = { Text("PDF report", color = TextColor) }, onClick = { export(ExportKind.PDF) })
                            DropdownMenuItem(text = { Text("Spreadsheet (CSV)", color = TextColor) }, onClick = { export(ExportKind.CSV) })
                        }
                    }
                }
                Column(Modifier.padding(horizontal = 12.dp)) {
                    Spacer(Modifier.height(14.dp))
                    MonoLabel("Total this month")
                    Spacer(Modifier.height(6.dp))
                    FitText(numberText(money(total)), maxSize = 96f, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(14.dp))
                    MonoLabel("Daily avg ${money(avg)}")
                }
            }
            Rule()
        }

        if (total > 0) {
            item(key = "weeks") {
                MonoLabel("Weeks", Modifier.padding(start = 20.dp, top = 18.dp, bottom = 10.dp), size = 12)
                val peak = weekTotals.max().coerceAtLeast(1L)
                val peakIndex = weekTotals.indexOf(weekTotals.max())
                Rule(2.dp)
                for (w in 0 until weekCount) {
                    val first = (w * 7 - offset + 1).coerceAtLeast(1)
                    val last = (w * 7 - offset + 7).coerceAtMost(length)
                    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.width(48.dp)) {
                            Text("W${w + 1}", color = Ink, fontFamily = LabelFont, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Text(if (first == last) "$first" else "$first–$last", color = MutedColor, fontFamily = LabelFont, fontSize = 10.sp)
                        }
                        Box(Modifier.weight(1f).height(26.dp), contentAlignment = Alignment.CenterStart) {
                            val frac = weekTotals[w] / peak.toFloat()
                            if (weekTotals[w] > 0) Box(Modifier.fillMaxWidth(frac.coerceAtLeast(0.02f)).fillMaxHeight().background(if (w == peakIndex) Ink else Accent).border(2.dp, Ink))
                            else Box(Modifier.fillMaxWidth().height(2.dp).background(Ink.copy(alpha = 0.25f)))
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(numberText(money(weekTotals[w])), color = Ink, fontFamily = Display, fontSize = 14.sp, maxLines = 1, softWrap = false, modifier = Modifier.widthIn(min = 70.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                    }
                    Rule(2.dp)
                }
                Spacer(Modifier.height(18.dp))
            }
        }

        item(key = "calendar") {
            Column(Modifier.padding(horizontal = 20.dp)) {
                HeatCalendar(
                    month = month,
                    dayTotals = dayTotals,
                    today = if (isCurrent) today.dayOfMonth - 1 else null,
                    selected = selectedBar,
                    onSelect = { i ->
                        selectedBar = if (selectedBar == i) null else i
                        lastBar = i
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                AnimatedVisibility(
                    selectedBar != null,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    val d = month.atDay(lastBar + 1)
                    Row(
                        Modifier.padding(top = 12.dp).fillMaxWidth().border(2.dp, Ink).padding(start = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            MonoLabel(d.fullLabel(), size = 10)
                            Text(numberText(money(dayTotals[lastBar])), color = Ink, fontFamily = Display, fontSize = 18.sp, maxLines = 1)
                        }
                        Row(
                            Modifier.background(Ink).bouncyClick(enabled = !d.isAfter(today)) { onOpenDay(d) }
                                .heightIn(min = 48.dp).padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MonoLabel("Open day", color = Accent, size = 12)
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = Accent, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }

        if (total > 0) {
            item(key = "rhythm") {
                Box(Modifier.padding(horizontal = 20.dp)) { WeeklyRhythm(month, dayTotals, daysCounted) }
                Spacer(Modifier.height(14.dp))
            }
        }

        if (slices.isNotEmpty()) {
            item(key = "cats") {
                val sum = total.coerceAtLeast(1).toFloat()
                Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    slices.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pair.forEach { s ->
                                CategoryCard(s, s.value / sum, sheetCategory == s.category, { sheetCategory = s.category }, Modifier.weight(1f))
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
        }

        item(key = "byday") {
            SectionTitle("By day", Modifier.padding(start = 20.dp, bottom = 10.dp))
            Rule()
        }
        if (byDay.isEmpty()) {
            item(key = "empty-$month") { EmptyState("No expenses in ${month.fullTitle()}.", Modifier.animateItem()) }
        }
        itemsIndexed(byDay, key = { _, it -> it.first }) { i, (epoch, list) ->
            DayRow(epochToDate(epoch), list.size, list.sumOf { it.amountSatang }, Modifier.animateItem().staggerIn(i, month)) {
                onOpenDay(epochToDate(epoch))
            }
        }
    }

    sheetCategory?.let { c ->
        val sheetItems = items.filter { Category.of(it.category) == c }
        ModalBottomSheet(
            onDismissRequest = { sheetCategory = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = BgColor,
            shape = RectangleShape,
        ) {
            Column(Modifier.padding(horizontal = 0.dp).padding(bottom = 24.dp)) {
                Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(36.dp).background(c.color).border(2.dp, Ink), contentAlignment = Alignment.Center) {
                        Icon(c.icon, contentDescription = null, tint = Ink, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.label, color = TextColor, fontSize = 18.sp, fontFamily = Display)
                        Text("${month.fullTitle()} · ${sheetItems.size} items", color = MutedColor, fontSize = 12.sp)
                    }
                    Text(numberText(money(sheetItems.sumOf { it.amountSatang })), color = Ink, fontFamily = Display, fontSize = 18.sp)
                }
                Spacer(Modifier.height(8.dp))
                if (sheetItems.isEmpty()) EmptyState("All gone.")
                LazyColumn {
                    itemsIndexed(sheetItems, key = { _, e -> e.id }) { i, e ->
                        ExpenseRow(e, onClick = { onOpen(e) }, onDelete = { onDelete(e) }, modifier = Modifier.animateItem().staggerIn(i, sheetCategory), showDate = true)
                    }
                }
            }
        }
    }
}

@Composable
private fun DayRow(date: LocalDate, count: Int, total: Long, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier) {
        Row(
            Modifier.fillMaxWidth().bouncyClick(onClick = onClick).padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                Modifier.size(44.dp).border(2.dp, Ink),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(date.dayOfMonth.toString(), color = TextColor, fontSize = 16.sp, fontFamily = Display)
                Text(date.weekdayShort().uppercase(), color = MutedColor, fontSize = 9.sp)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(date.relativeLabel(), color = TextColor, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Text("$count ${if (count == 1) "item" else "items"}", color = MutedColor, fontSize = 12.sp)
            }
            Text(numberText(money(total)), color = TextColor, fontSize = 15.sp, fontFamily = Display, maxLines = 1, softWrap = false)
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = Ink)
        }
        androidx.compose.material3.HorizontalDivider(color = Ink, thickness = 2.dp)
    }
}
