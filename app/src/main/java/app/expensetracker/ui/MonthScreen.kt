package app.expensetracker.ui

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

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 150.dp),
    ) {
        item(key = "selector") {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardColor).padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { onShift(-1) }) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Previous month", tint = TextColor)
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
                    Text(m.fullTitle(), color = TextColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
                IconButton(onClick = { onShift(1) }, enabled = !isCurrent && month < YearMonth.from(today)) {
                    Icon(
                        Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Next month",
                        tint = if (!isCurrent && month < YearMonth.from(today)) TextColor else DimColor,
                    )
                }
                Box {
                    IconButton(onClick = { exportOpen = true }, enabled = items.isNotEmpty()) {
                        Icon(Icons.Rounded.IosShare, contentDescription = "Share this month", tint = if (items.isNotEmpty()) TextColor else DimColor)
                    }
                    DropdownMenu(exportOpen, { exportOpen = false }, containerColor = Card2Color) {
                        DropdownMenuItem(text = { Text("PDF report", color = TextColor) }, onClick = { export(ExportKind.PDF) })
                        DropdownMenuItem(text = { Text("Spreadsheet (CSV)", color = TextColor) }, onClick = { export(ExportKind.CSV) })
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }

        item(key = "total") {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardColor).padding(18.dp),
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Total this month", color = MutedColor, fontSize = 13.sp)
                        AnimatedMoney(
                            total,
                            TextStyle(fontSize = heroSize(total, 40), fontWeight = FontWeight.SemiBold, letterSpacing = (-1).sp),
                            color = Accent,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Daily avg", color = MutedColor, fontSize = 12.sp)
                        AnimatedMoney(avg, TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Medium))
                    }
                }
                Spacer(Modifier.height(16.dp))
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
                        Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .background(Card2Color).padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(d.fullLabel(), color = MutedColor, fontSize = 12.sp)
                            AnimatedMoney(dayTotals[lastBar], TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold))
                        }
                        Row(
                            Modifier.clip(RoundedCornerShape(12.dp)).background(Accent)
                                .bouncyClick(enabled = !d.isAfter(today)) { onOpenDay(d) }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Open day", color = BgColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = BgColor, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }

        if (total > 0) {
            item(key = "rhythm") {
                WeeklyRhythm(month, dayTotals, daysCounted)
                Spacer(Modifier.height(14.dp))
            }
        }

        if (slices.isNotEmpty()) {
            item(key = "cats") {
                val sum = total.coerceAtLeast(1).toFloat()
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    slices.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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
            SectionTitle("By day", Modifier.padding(bottom = 4.dp))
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
            containerColor = CardColor,
        ) {
            Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(c.color.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                        Icon(c.icon, contentDescription = null, tint = c.color, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.label, color = TextColor, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text("${month.fullTitle()} · ${sheetItems.size} items", color = MutedColor, fontSize = 12.sp)
                    }
                    AnimatedMoney(sheetItems.sumOf { it.amountSatang }, TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold))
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
            Modifier.fillMaxWidth().bouncyClick(onClick = onClick).padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(Card2Color),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(date.dayOfMonth.toString(), color = TextColor, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(date.weekdayShort().uppercase(), color = MutedColor, fontSize = 9.sp)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(date.relativeLabel(), color = TextColor, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Text("$count ${if (count == 1) "item" else "items"}", color = MutedColor, fontSize = 12.sp)
            }
            Text(money(total), color = TextColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = DimColor)
        }
        androidx.compose.material3.HorizontalDivider(color = LineColor)
    }
}
