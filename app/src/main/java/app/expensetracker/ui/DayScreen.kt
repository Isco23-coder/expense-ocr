package app.expensetracker.ui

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

/** The pale top half: what you are looking at, the big number, and a plain sentence about it. */
@Composable
internal fun Hero(label: String, amount: Long, lines: List<String>, modifier: Modifier = Modifier, trailing: @Composable () -> Unit = {}) {
    Column(modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 6.dp, bottom = 22.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 40.dp)) {
            Text(label, color = MutedColor, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            trailing()
        }
        FitText(numberText(money(amount)), maxSize = 60f, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(6.dp))
        lines.forEach { Text(it, color = MutedColor, fontSize = 14.sp, fontWeight = FontWeight.Medium) }
    }
}

/** "38% more than yesterday". Null when there is nothing to compare with. */
internal fun changeSentence(percent: Int?, versus: String): String? = when {
    percent == null -> null
    percent >= 100 -> "${changeLabel(percent).dropLast(1)} times $versus"
    percent > 0 -> "$percent% more than $versus"
    percent < 0 -> "${abs(percent)}% less than $versus"
    else -> "Same as $versus"
}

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
    val dayTotal = dayItems.sumOf { it.amountSatang }
    val prevTotal = remember(all, epoch) { all.filter { it.epochDay == epoch - 1 }.sumOf { it.amountSatang } }
    val week = remember(all, epoch) { weekUsage(all, date) }
    val vs = if (date == LocalDate.now()) "yesterday" else date.minusDays(1).shortLabel()
    val lines = listOfNotNull(
        changeSentence(changePercent(dayTotal, prevTotal), vs),
        changeSentence(changePercent(week.total, week.before), "last week")?.let { "This week ${money(Math.round(week.total / 100.0) * 100)}, $it" },
    )
    val spendDays = remember(all) { all.mapTo(HashSet()) { it.epochDay } }
    var openCategory by remember(epoch) { mutableStateOf<Category?>(null) }

    Column(Modifier.fillMaxSize()) {
        Hero(
            label = if (date == LocalDate.now()) "Today, ${date.longLabel()}" else date.longLabel(),
            amount = dayTotal, lines = lines,
            trailing = {
                Box(Modifier.size(44.dp).offset(x = 10.dp).clip(CircleShape).bouncyClick(onClick = onPickDate), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.CalendarMonth, contentDescription = "Pick a date", tint = MutedColor, modifier = Modifier.size(22.dp))
                }
            },
        )
        Column(Modifier.weight(1f).padding(horizontal = 18.dp)) {
            DayPicker(date, spendDays, onSelectDate)
            Spacer(Modifier.height(14.dp))
            Box(Modifier.weight(1f).padding(bottom = 150.dp)) {
                val openCat = openCategory
                androidx.activity.compose.BackHandler(openCat != null) { openCategory = null }
                if (dayItems.isEmpty()) {
                    EmptyState("Nothing spent on this day yet.\nAdd a screenshot or take a photo of a receipt.", Modifier.fillMaxWidth())
                } else if (openCat == null || dayItems.none { Category.of(it.category) == openCat }) {
                    val blocks = remember(dayItems) {
                        dayItems.groupBy { Category.of(it.category) }.map { (cat, list) ->
                            val single = list.singleOrNull()
                            Block(
                                cat, single?.note?.ifBlank { null } ?: cat.label, list.sumOf { it.amountSatang }, cat.color,
                            ) { if (single != null) onOpen(single) else openCategory = cat }
                        }
                    }
                    BlockMap(blocks)
                } else {
                    val list = remember(dayItems, openCat) { dayItems.filter { Category.of(it.category) == openCat } }
                    CategoryPanel(openCat, list, showDate = false, onOpen = onOpen, onClose = { openCategory = null })
                }
            }
        }
    }
}

/** The last days as five big targets; scroll sideways for older ones. */
@Composable
private fun DayPicker(current: LocalDate, spendDays: Set<Long>, onSelect: (LocalDate) -> Unit) {
    val today = LocalDate.now()
    val state = rememberLazyListState()
    val index = ChronoUnit.DAYS.between(current, today).toInt().coerceIn(0, 364)
    LaunchedEffect(index) { state.animateScrollToItem((index - 2).coerceAtLeast(0)) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val w = (maxWidth - 8.dp * 4) / 5
        LazyRow(state = state, reverseLayout = true, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(365, key = { it }) { n ->
                val d = today.minusDays(n.toLong())
                val on = d == current
                val bg by animateColorAsState(if (on) Accent else CardColor, label = "pill")
                val fg = if (on) OnAccent else TextColor
                Column(
                    Modifier.width(w).height(68.dp).clip(RoundedCornerShape(20.dp)).background(bg)
                        .bouncyClick { onSelect(d) }
                        .semantics { contentDescription = "${d.weekdayShort()} ${d.dayOfMonth}"; selected = on },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(d.weekdayShort(), color = if (on) OnAccent else MutedColor, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Text(d.dayOfMonth.toString(), color = fg, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    Box(Modifier.padding(top = 2.dp).size(4.dp).clip(CircleShape).background(if (d.toEpochDay() in spendDays) (if (on) OnAccent else Accent) else Color.Transparent))
                }
            }
        }
    }
}
