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
    var openCategory by remember { mutableStateOf<Category?>(null) }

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
        Column(Modifier.weight(1f).padding(horizontal = 18.dp)) {
            MonthPicker(month, onShift)
            Spacer(Modifier.height(14.dp))
            val openCat = openCategory
            androidx.activity.compose.BackHandler(openCat != null) { openCategory = null }
            Box(Modifier.weight(1f).padding(bottom = 150.dp)) {
                if (slices.isEmpty()) {
                    EmptyState("No expenses in ${month.fullTitle()}.", Modifier.fillMaxWidth())
                } else if (openCat == null) {
                    val blocks = remember(slices) { slices.map { sl -> Block(sl.category, sl.category.label, sl.value, sl.category.color) { openCategory = sl.category } } }
                    BlockMap(blocks)
                } else {
                    val list = remember(items, openCat) { items.filter { Category.of(it.category) == openCat }.sortedByDescending { it.epochDay } }
                    Column(Modifier.fillMaxSize().clip(RoundedCornerShape(26.dp)).background(openCat.color)) {
                        Row(
                            Modifier.fillMaxWidth().bouncyClick { openCategory = null }.padding(start = 18.dp, end = 8.dp, top = 12.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(openCat.label, color = OnAccent, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                                Text(numberText(money(list.sumOf { it.amountSatang })), color = OnAccent, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            }
                            Icon(Icons.Rounded.Close, contentDescription = "Back to all categories", tint = OnAccent, modifier = Modifier.padding(12.dp).size(22.dp))
                        }
                        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
                            itemsIndexed(list, key = { _, e -> e.id }) { _, e ->
                                Row(
                                    Modifier.fillMaxWidth().heightIn(min = 52.dp).bouncyClick { onOpen(e) },
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(epochToDate(e.epochDay).shortLabel(), color = OnAccent.copy(alpha = 0.7f), fontSize = 13.sp, modifier = Modifier.width(64.dp))
                                    Text(e.note.ifBlank { openCat.label }, color = OnAccent, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    Text(numberText(money(e.amountSatang)), color = OnAccent, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                }
                                androidx.compose.material3.HorizontalDivider(color = OnAccent.copy(alpha = 0.18f))
                            }
                        }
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
                val bg by animateColorAsState(if (on) Accent else CardColor, label = "mpill")
                Column(
                    Modifier.width(w).height(68.dp).clip(RoundedCornerShape(20.dp)).background(bg)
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
