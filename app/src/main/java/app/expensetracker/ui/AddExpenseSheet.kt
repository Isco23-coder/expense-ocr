package app.expensetracker.ui

import kotlinx.coroutines.launch
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.clickable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.expensetracker.data.Expense
import app.expensetracker.data.paidTime
import app.expensetracker.data.sameMoment
import app.expensetracker.importer.Prefill
import app.expensetracker.model.Category
import app.expensetracker.ocr.ReceiptReader
import coil.compose.AsyncImage
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddExpenseSheet(
    imagePath: String?,
    prefill: Prefill?,
    scanned: ReceiptReader.Result?,
    initialDate: LocalDate,
    existing: List<Expense>,
    position: Int,
    total: Int,
    onSkip: () -> Unit,
    onCancel: () -> Unit,
    onSave: (Long, Category, LocalDate, String) -> Unit,
) {
    val context = LocalContext.current
    // The picture was already read while it was imported; its guesses fill the fields.
    var amount by rememberSaveable {
        mutableStateOf((prefill?.amountSatang ?: scanned?.amountSatang)?.let { plainAmount(it) } ?: "")
    }
    var category by rememberSaveable { mutableStateOf(prefill?.category ?: scanned?.category ?: Category.FOOD) }
    var date by remember { mutableStateOf(prefill?.date ?: scanned?.date ?: initialDate) }
    var note by rememberSaveable { mutableStateOf(prefill?.note ?: scanned?.payee ?: "") }
    val found = scanned?.amountSatang != null
    var datePicker by remember { mutableStateOf(false) }

    val satang = parseSatang(amount)
    // Same amount on the same day is most likely the same expense added twice.
    val lookalike = remember(satang, date, existing) {
        satang?.let { a -> existing.firstOrNull { it.amountSatang == a && it.epochDay == date.toEpochDay() && sameMoment(it.paidTime(), scanned?.time) } }
    }
    val batch = total > 1
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = Ink, unfocusedBorderColor = LineColor,
        focusedLabelColor = Ink, cursorColor = Ink,
        focusedTextColor = TextColor, unfocusedTextColor = TextColor,
    )

    ModalBottomSheet(
        onDismissRequest = onCancel,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = BgColor,
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("New expense", color = TextColor, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                if (batch) {
                    Text(
                        "$position / $total",
                        color = OnAccent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(Accent).padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                    TextButton(onClick = onSkip) { Text("Skip", color = MutedColor) }
                }
            }
            if (batch) {
                ProgressLine((position - 1f) / total, Accent, Modifier.fillMaxWidth())
            }

            if (prefill != null) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Card2Color).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = Ink, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("From a ${prefill.source} notification — check and save", color = TextColor, fontSize = 13.sp)
                }
            }

            if (imagePath != null) {
                Box(Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(16.dp)).background(Card2Color)) {
                    AsyncImage(File(imagePath), contentDescription = "Receipt", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    androidx.compose.animation.AnimatedVisibility(found, enter = fadeIn() + scaleIn(), modifier = Modifier.align(Alignment.TopStart).padding(10.dp)) {
                        Row(
                            Modifier.clip(RoundedCornerShape(16.dp)).background(BgColor.copy(alpha = 0.85f)).padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Ink, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Amount found — check it", color = TextColor, fontSize = 12.sp)
                        }
                    }
                }
            }

            SlipFacts(scanned?.time, scanned?.app)

            OutlinedTextField(
                value = amount,
                onValueChange = { v -> amount = v.filter { it.isDigit() || it == '.' || it == ',' } },
                label = { Text("Amount") },
                prefix = { Text(Money.currency.symbol + " ", color = MutedColor, fontSize = 22.sp) },
                singleLine = true,
                supportingText = if (imagePath != null && !found && prefill == null) ({ Text("Couldn't read the amount. Please type it.", color = Warn) }) else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                textStyle = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth(),
            )

            AnimatedVisibility(lookalike != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                lookalike?.let { DuplicateWarning(it) }
            }

            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Card2Color)
                    .bouncyClick { datePicker = true }.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.CalendarMonth, contentDescription = null, tint = Ink)
                Spacer(Modifier.width(12.dp))
                Text(date.fullLabel(), color = TextColor, fontSize = 15.sp, modifier = Modifier.weight(1f))
                Text("Change", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }

            Text("Category", color = MutedColor, fontSize = 13.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Category.entries.forEach { c -> CategoryChip(c, c == category) { category = c } }
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it.take(60) },
                label = { Text("Note (optional)") },
                singleLine = true,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth(),
            )

            Button(
                onClick = { satang?.let { onSave(it, category, date, note.trim()) } },
                enabled = satang != null && satang > 0,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = OnAccent, disabledContainerColor = Card2Color),
                modifier = Modifier.fillMaxWidth().height(54.dp),
            ) {
                Text(
                    when {
                        lookalike != null -> "Save anyway"
                        batch && position < total -> "Save & next"
                        else -> "Save"
                    },
                    fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                )
            }
            if (lookalike != null) {
                OutlinedButton(
                    onClick = onSkip,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = TextColor),
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) { Text(if (imagePath != null) "It's a duplicate — don't add" else "Don't add", fontWeight = FontWeight.Medium) }
            }
        }
    }

    if (datePicker) DateDialog(date, onDismiss = { datePicker = false }, onPick = { date = it })
}

/** Shows the saved expense that this one looks like. */
@Composable
private fun DuplicateWarning(e: Expense) {
    val cat = Category.of(e.category)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Warn.copy(alpha = 0.12f))
            .border(1.dp, Warn.copy(alpha = 0.5f), RoundedCornerShape(16.dp)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Thumb(e, size = 40)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = Warn, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Possible duplicate", color = Warn, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
            Text(
                "Already saved: ${money(e.amountSatang)} · ${cat.label}" + if (e.note.isNotBlank()) " · ${e.note}" else "",
                color = TextColor, fontSize = 13.sp, maxLines = 1,
            )
            Text(epochToDate(e.epochDay).fullLabel() + " · " + timeOf(e.createdAt), color = MutedColor, fontSize = 12.sp)
        }
    }
}

@Composable
private fun CategoryChip(c: Category, selected: Boolean, onClick: () -> Unit) {
    val bg by animateColorAsState(if (selected) c.color.copy(alpha = 0.18f) else Card2Color, label = "chipBg")
    val border by animateColorAsState(if (selected) c.color else Color.Transparent, label = "chipBorder")
    Row(
        Modifier.clip(RoundedCornerShape(16.dp)).background(bg).border(1.5.dp, border, RoundedCornerShape(16.dp))
            .bouncyClick(onClick = onClick).heightIn(min = 40.dp).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(c.icon, contentDescription = null, tint = c.color, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(c.label, color = TextColor, fontSize = 13.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateDialog(initial: LocalDate, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    val todayMillis = LocalDate.now().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= todayMillis
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                onDismiss()
            }) { Text("OK", color = Ink) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = MutedColor) } },
    ) {
        DatePicker(state)
    }
}

/** Full view of one expense with its receipt picture. It grows out of the row it was opened from, when known. */
@Composable
fun ExpenseDetail(e: Expense, onDismiss: () -> Unit, onDelete: () -> Unit, from: androidx.compose.ui.geometry.Rect? = null) {
    val cat = Category.of(e.category)
    val still = androidx.compose.ui.platform.LocalInspectionMode.current
    val reveal = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(if (still) 1f else 0f) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    androidx.compose.runtime.LaunchedEffect(Unit) {
        reveal.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.86f, stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow))
    }
    val close: () -> Unit = {
        scope.launch {
            reveal.animateTo(0f, androidx.compose.animation.core.tween(200, easing = androidx.compose.animation.core.FastOutSlowInEasing))
            onDismiss()
        }
    }
    var cardRect by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f * reveal.value))
                .clickable(interactionSource = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, onClick = close),
            contentAlignment = Alignment.Center,
        ) {
        Column(
            Modifier.padding(20.dp).fillMaxWidth()
                .onGloballyPositioned { cardRect = it.boundsInRoot() }
                .graphicsLayer {
                    val r = reveal.value
                    val to = cardRect
                    if (to == null) { alpha = 0f; return@graphicsLayer }
                    if (from != null && !from.isEmpty && to.width > 0f && to.height > 0f) {
                        scaleX = androidx.compose.ui.util.lerp(from.width / to.width, 1f, r)
                        scaleY = androidx.compose.ui.util.lerp(from.height / to.height, 1f, r)
                        translationX = androidx.compose.ui.util.lerp(from.center.x - to.center.x, 0f, r)
                        translationY = androidx.compose.ui.util.lerp(from.center.y - to.center.y, 0f, r)
                    } else {
                        scaleX = 0.92f + 0.08f * r; scaleY = 0.92f + 0.08f * r; alpha = r
                    }
                }
                .clickable(interactionSource = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) {}
                .clip(RoundedCornerShape(16.dp)).background(CardColor).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          Column(Modifier.graphicsLayer { alpha = if (from != null) ((reveal.value - 0.35f) / 0.65f).coerceIn(0f, 1f) else 1f }, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (e.imagePath != null) {
                AsyncImage(
                    File(e.imagePath), contentDescription = "Receipt", contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).clip(RoundedCornerShape(16.dp)).background(BgColor),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(money(e.amountSatang), color = TextColor, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                    Text(epochToDate(e.epochDay).fullLabel(), color = MutedColor, fontSize = 13.sp)
                }
                Row(
                    Modifier.clip(RoundedCornerShape(16.dp)).background(cat.color.copy(alpha = 0.16f)).padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(cat.icon, contentDescription = null, tint = cat.color, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(cat.label, color = cat.color, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            if (e.note.isNotBlank()) Text(e.note, color = TextColor, fontSize = 15.sp)
            SlipFacts(e.time, e.app)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onDelete,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Danger),
                    modifier = Modifier.weight(1f).height(48.dp),
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Delete")
                }
                Button(
                    onClick = close,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = OnAccent),
                    modifier = Modifier.weight(1f).height(48.dp),
                ) { Text("Close", fontWeight = FontWeight.SemiBold) }
            }
          }
        }
        }
    }
}

/** What was read from the slip besides the amount: the time and the bank or wallet, as small chips. */
@Composable
fun SlipFacts(time: String?, app: String?) {
    if (time == null && app == null) return
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (app != null) Fact("From", app)
        if (time != null) Fact("Time", time)
    }
}

@Composable
private fun Fact(label: String, value: String) {
    Row(
        Modifier.clip(RoundedCornerShape(16.dp)).background(Card2Color).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = MutedColor, fontSize = 12.sp)
        Spacer(Modifier.width(6.dp))
        Text(value, color = TextColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}
