package app.expensetracker.ui

import androidx.compose.ui.text.style.TextAlign
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.expensetracker.ExpenseViewModel
import app.expensetracker.Tab
import app.expensetracker.data.Expense
import app.expensetracker.export.ExportKind
import app.expensetracker.export.exportIntent
import app.expensetracker.model.Category
import app.expensetracker.model.Currency
import app.expensetracker.ocr.ScanLog
import app.expensetracker.update.UpdateState
import app.expensetracker.update.Updater
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    val prevTotal = remember(all, month) { all.filter { epochToMonth(it.epochDay) == month.minusMonths(1) }.sumOf { it.amountSatang } }
    val length = month.lengthOfMonth()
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
    var sheetCategory by remember { mutableStateOf<Category?>(null) }

    val lines = listOfNotNull(
        "${money(avg)} a day",
    ).let { base ->
        val c = changeSentence(changePercent(total, prevTotal), month.minusMonths(1).title().ifBlank { "last month" })
        if (c == null) base else listOf("${base[0]}, $c")
    }

    Column(Modifier.fillMaxSize()) {
        Hero(
            label = month.fullTitle(), amount = total, lines = lines,
            trailing = {
                Box {
                    Box(
                        Modifier.size(44.dp).offset(x = 10.dp).clip(CircleShape)
                            .bouncyClick(enabled = items.isNotEmpty()) { exportOpen = true },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.IosShare, contentDescription = "Share this month",
                            tint = if (items.isNotEmpty()) MutedColor else MutedColor.copy(alpha = 0.35f), modifier = Modifier.size(22.dp),
                        )
                    }
                    DropdownMenu(exportOpen, { exportOpen = false }, containerColor = CardColor) {
                        DropdownMenuItem(text = { Text("PDF report", color = TextColor) }, onClick = { export(ExportKind.PDF) })
                        DropdownMenuItem(text = { Text("Spreadsheet (CSV)", color = TextColor) }, onClick = { export(ExportKind.CSV) })
                    }
                }
            },
        )
        DeckPanel(Modifier.weight(1f)) {
            MonthPicker(month, onShift)
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 16.dp, bottom = 120.dp)) {
                if (slices.isNotEmpty()) {
                    item(key = "cats") {
                        Text("Where it went", color = OnDeckMuted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        val peak = slices.first().value.coerceAtLeast(1).toFloat()
                        slices.forEach { s ->
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 48.dp).bouncyClick { sheetCategory = s.category },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(s.category.label, color = OnDeck, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.width(84.dp), maxLines = 1)
                                Box(Modifier.weight(1f).height(14.dp).clip(CircleShape).background(DeckChip)) {
                                    Box(Modifier.fillMaxWidth((s.value / peak).coerceAtLeast(0.03f)).fillMaxHeight().clip(CircleShape).background(s.category.color))
                                }
                                Text(
                                    numberText(money(s.value)), color = OnDeck, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                                    modifier = Modifier.widthIn(min = 76.dp).padding(start = 10.dp), textAlign = TextAlign.End, maxLines = 1, softWrap = false,
                                )
                            }
                        }
                        Spacer(Modifier.height(18.dp))
                        Text("Day by day", color = OnDeckMuted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                }
                if (byDay.isEmpty()) {
                    item(key = "empty-$month") { EmptyState("No expenses in ${month.fullTitle()}.", Modifier.animateItem(), dark = true) }
                }
                itemsIndexed(byDay, key = { _, it -> it.first }) { i, (epoch, list) ->
                    DayRow(epochToDate(epoch), list.size, list.sumOf { it.amountSatang }, Modifier.animateItem().staggerIn(i, month)) {
                        onOpenDay(epochToDate(epoch))
                    }
                }
            }
        }
    }

    sheetCategory?.let { c ->
        val sheetItems = items.filter { Category.of(it.category) == c }
        ModalBottomSheet(
            onDismissRequest = { sheetCategory = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = BgColor,
        ) {
            Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).background(c.color), contentAlignment = Alignment.Center) {
                        Icon(c.icon, contentDescription = null, tint = OnAccent, modifier = Modifier.size(22.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.label, color = TextColor, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text("${month.fullTitle()}, ${sheetItems.size} items", color = MutedColor, fontSize = 12.sp)
                    }
                    Text(numberText(money(sheetItems.sumOf { it.amountSatang })), color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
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

/** The last twelve months as four big targets. */
@Composable
private fun MonthPicker(current: YearMonth, onShift: (Long) -> Unit) {
    val now = YearMonth.now()
    val state = rememberLazyListState()
    val index = ChronoUnit.MONTHS.between(current, now).toInt().coerceIn(0, 35)
    LaunchedEffect(index) { state.animateScrollToItem((index - 1).coerceAtLeast(0)) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val w = (maxWidth - 8.dp * 3) / 4
        LazyRow(state = state, reverseLayout = true, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(36, key = { it }) { n ->
                val m = now.minusMonths(n.toLong())
                val on = m == current
                val bg by animateColorAsState(if (on) Accent else DeckChip, label = "mpill")
                Column(
                    Modifier.width(w).height(68.dp).clip(RoundedCornerShape(20.dp)).background(bg)
                        .bouncyClick { onShift(ChronoUnit.MONTHS.between(current, m)) }
                        .semantics { contentDescription = m.fullTitle(); selected = on },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(m.year.toString(), color = if (on) OnAccent else OnDeckMuted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Text(m.title().take(3), color = if (on) OnAccent else OnDeck, fontSize = 18.sp, fontWeight = FontWeight.Bold)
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
                Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(DeckChip),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(date.dayOfMonth.toString(), color = OnDeck, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(date.weekdayShort(), color = OnDeckMuted, fontSize = 10.sp)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(date.relativeLabel(), color = OnDeck, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Text("$count ${if (count == 1) "item" else "items"}", color = OnDeckMuted, fontSize = 12.sp)
            }
            Text(numberText(money(total)), color = OnDeck, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = OnDeckMuted)
        }
        androidx.compose.material3.HorizontalDivider(color = DeckLine)
    }
}
