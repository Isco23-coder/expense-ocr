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
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.text.style.TextOverflow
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
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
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

    val lines = listOfNotNull(
        "${money(avg)} a day",
    ).let { base ->
        val c = changeSentence(changePercent(total, prevTotal), month.minusMonths(1).title().ifBlank { "last month" })
        if (c == null) base else listOf("${base[0]}, $c")
    }

    // A tapped bar opens its day as a card that grows out of the bar.
    var open by remember { mutableStateOf<OpenDay?>(null) }
    val reveal = remember { androidx.compose.animation.core.Animatable(0f) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    var listBounds by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    val density = LocalDensity.current
    LaunchedEffect(month) { open = null; reveal.snapTo(0f) }
    LaunchedEffect(open?.date) {
        if (open != null) reveal.animateTo(1f, spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow))
    }
    val closeDay: () -> Unit = {
        scope.launch {
            reveal.animateTo(0f, tween(240, easing = androidx.compose.animation.core.FastOutSlowInEasing))
            open = null
        }
    }
    androidx.activity.compose.BackHandler(open != null) { closeDay() }
    val dayRows = remember(items, open?.date) {
        open?.let { o -> items.filter { it.epochDay == o.date.toEpochDay() }.sortedByDescending { it.createdAt } } ?: emptyList()
    }
    val x = reveal.value
    val dayOpen = open?.takeIf { x > 0.5f }

    Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }) {
    Column(Modifier.fillMaxSize()) {
        Hero(
            label = dayOpen?.date?.longLabel() ?: month.fullTitle(),
            amount = open?.let { dayRows.sumOf { e -> e.amountSatang } } ?: total,
            lines = if (open != null) listOf("${dayRows.size} ${if (dayRows.size == 1) "expense" else "expenses"}") else lines,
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
        Column(Modifier.weight(1f).padding(horizontal = 18.dp)) {
            Box(Modifier.graphicsLayer { alpha = 1f - x; scaleX = 1f - 0.06f * x; scaleY = 1f - 0.06f * x }) { MonthPicker(month, onShift) }
            Spacer(Modifier.height(10.dp))
            if (items.isNotEmpty()) DayBars(
                items, month, onPick = { date, rect -> if (open == null) open = OpenDay(date, rect) },
                selected = open?.date, dim = x,
            )
            Spacer(Modifier.height(8.dp))
            val newestFirst = remember(items) { items.sortedWith(compareByDescending<Expense> { it.epochDay }.thenByDescending { it.createdAt }) }
            LazyColumn(Modifier.weight(1f).fillMaxWidth().onGloballyPositioned { listBounds = it.boundsInRoot() }.graphicsLayer { alpha = 1f - x }, contentPadding = PaddingValues(bottom = 160.dp)) {
                if (items.isEmpty()) {
                    item(key = "empty-$month") { EmptyState("No expenses in ${month.fullTitle()}.", Modifier.animateItem()) }
                }
                itemsIndexed(newestFirst, key = { _, e -> e.id }) { i, e ->
                    val first = i == 0 || newestFirst[i - 1].epochDay != e.epochDay
                    TimelineRow(if (first) epochToDate(e.epochDay).shortLabel() else "", e, onClick = { onOpen(e) }, onDelete = { onDelete(e) }, modifier = Modifier.animateItem())
                }
            }
        }
    }
    open?.let { o ->
        // Tapping anywhere outside the card closes it.
        Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { closeDay() } })
        val bottomGap = with(density) { 150.dp.toPx() }
        val target = androidx.compose.ui.geometry.Rect(
            listBounds.left, listBounds.top + with(density) { 6.dp.toPx() }, listBounds.right,
            maxOf(listBounds.bottom - bottomGap, listBounds.top + with(density) { 240.dp.toPx() }),
        )
        DayCardOverlay(
            o, dayRows, x, target, origin,
            onOpen = onOpen, onOpenDay = { onOpenDay(o.date) }, onClose = closeDay,
        )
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
                val bg by animateColorAsState(if (on) Accent else CardColor, label = "mpill")
                Column(
                    Modifier.width(w).height(60.dp).clip(RoundedCornerShape(20.dp)).background(bg)
                        .bouncyClick { onShift(ChronoUnit.MONTHS.between(current, m)) }
                        .semantics { contentDescription = m.fullTitle(); selected = on },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(m.year.toString(), color = if (on) OnAccent else MutedColor, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Text(m.title().take(3), color = if (on) OnAccent else TextColor, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
