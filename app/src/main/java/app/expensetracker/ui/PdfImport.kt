package app.expensetracker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.expensetracker.importer.StatementItem
import app.expensetracker.model.Category
import app.expensetracker.statement.PdfImportState
import app.expensetracker.statement.PdfReview

/** What to import: pictures of slips, or a whole statement file. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportChoiceSheet(onPictures: () -> Unit, onPdf: () -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = BgColor, shape = RoundedCornerShape(16.dp)) {
        ImportChoice(onPictures, onPdf)
    }
}

@Composable
fun ImportChoice(onPictures: () -> Unit, onPdf: () -> Unit) {
    Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Import", color = TextColor, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        ChoiceRow(Icons.Rounded.Image, "Pictures", "Slips and screenshots from your gallery", onPictures)
        ChoiceRow(Icons.Rounded.Description, "Statement PDF", "A whole month from TrueMoney. Finds what you haven't recorded.", onPdf)
    }
}

@Composable
private fun ChoiceRow(icon: ImageVector, title: String, text: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CardColor).bouncyClick(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Ink, modifier = Modifier.size(26.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = TextColor, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(text, color = MutedColor, fontSize = 13.sp)
        }
    }
}

/** Every step of a statement import: reading, password, the review, or why it could not be read. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfImportFlow(state: PdfImportState, onPassword: (String) -> Unit, onAdd: (PdfReview, List<StatementItem>, Set<Long>) -> Unit, onClose: () -> Unit) {
    when (state) {
        is PdfImportState.Reading -> AlertDialog(
            onDismissRequest = {},
            confirmButton = {},
            containerColor = CardColor,
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(color = Accent, strokeWidth = 3.dp, modifier = Modifier.size(26.dp))
                    Spacer(Modifier.width(16.dp))
                    Text("Reading the statement…", color = TextColor, fontSize = 16.sp)
                }
            },
        )
        is PdfImportState.Password -> PdfPasswordDialog(state.wrong, onPassword, onClose)
        is PdfImportState.Failed -> AlertDialog(
            onDismissRequest = onClose,
            containerColor = CardColor,
            title = { Text("Nothing was imported", color = TextColor) },
            text = { Text(state.message, color = MutedColor, fontSize = 14.sp) },
            confirmButton = { TextButton(onClick = onClose) { Text("OK", color = Ink) } },
        )
        is PdfImportState.Ready -> ModalBottomSheet(
            onDismissRequest = onClose,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = BgColor,
            shape = RoundedCornerShape(16.dp),
        ) { PdfReviewBody(state.review, onAdd = { add, remove -> onAdd(state.review, add, remove) }, onClose = onClose) }
    }
}

@Composable
fun PdfPasswordDialog(wrong: Boolean, onOpen: (String) -> Unit, onCancel: () -> Unit) {
    var text by remember { mutableStateOf("") }
    var show by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = CardColor,
        title = { Text("This PDF is locked", color = TextColor) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Enter the password your bank or wallet set for it. It is used once and not saved.", color = MutedColor, fontSize = 14.sp)
                OutlinedTextField(
                    value = text, onValueChange = { text = it }, singleLine = true,
                    label = { Text("PDF password") },
                    isError = wrong,
                    supportingText = if (wrong) ({ Text("That password didn't open it. Try again.") }) else null,
                    visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (text.isNotEmpty()) onOpen(text) }),
                    trailingIcon = {
                        IconButton(onClick = { show = !show }) {
                            Icon(if (show) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (show) "Hide password" else "Show password", tint = MutedColor)
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = TextColor, unfocusedTextColor = TextColor, errorTextColor = TextColor,
                        focusedBorderColor = Ink, focusedLabelColor = Ink, cursorColor = Ink,
                        unfocusedBorderColor = DimColor, unfocusedLabelColor = MutedColor,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onOpen(text) }, enabled = text.isNotEmpty()) { Text("Open", color = if (text.isNotEmpty()) Ink else DimColor) } },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancel", color = MutedColor) } },
    )
}

/** What the statement has that the wallet doesn't. Nothing is saved until Add is tapped. */
@Composable
fun PdfReviewBody(review: PdfReview, onAdd: (List<StatementItem>, Set<Long>) -> Unit, onClose: () -> Unit) {
    val remove = remember { mutableStateMapOf<Long, Boolean>() }
    val removing = remove.filterValues { it }.keys
    val nothing = review.check.isEmpty() && review.missing.isEmpty() && review.stillSaved.isEmpty()
    val all = review.check + review.missing
    val ticked = remember { mutableStateMapOf<Int, Boolean>().apply { review.missing.forEach { put(it.item.key, true) } } }
    val cats = remember { mutableStateMapOf<Int, Category>().apply { all.forEach { put(it.item.key, it.item.category) } } }
    val chosen = all.filter { ticked[it.item.key] == true }.map { it.item.copy(category = cats.getValue(it.item.key)) }
    val days = remember(review) { review.missing.groupBy { it.item.date }.toSortedMap(compareByDescending { it }) }

    @Composable
    fun line(e: PdfReview.Entry) = StatementLine(
        item = e.item, category = cats.getValue(e.item.key), on = ticked[e.item.key] == true,
        onToggle = { ticked[e.item.key] = ticked[e.item.key] != true },
        onCategory = {
            val c = Category.entries
            cats[e.item.key] = c[(c.indexOf(cats.getValue(e.item.key)) + 1) % c.size]
        },
        hint = e.hint,
    )

    Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            when (val n = review.missing.size) {
                0 -> if (review.check.isEmpty()) "Nothing is missing" else "Nothing is clearly missing"
                1 -> "1 missing payment"
                else -> "$n missing payments"
            },
            color = TextColor, fontSize = 20.sp, fontWeight = FontWeight.Bold,
        )
        Proof(review)
        if (!nothing) LazyColumn(Modifier.weight(1f, fill = false).heightIn(max = 520.dp)) {
            refundedRows(review.stillSaved, removing) { remove[it] = remove[it] != true }
            if (review.check.isNotEmpty()) {
                item(key = "check") {
                    DayHead("Check these first", null)
                    Text(
                        "These may be saved already or refunded, so they aren't ticked. Tick the ones you want to add.",
                        color = MutedColor, fontSize = 13.sp, modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
                items(review.check, key = { it.item.key }) { line(it) }
            }
            days.forEach { (day, entries) ->
                item(key = "d$day") { DayHead(day.fullLabel(), money(entries.sumOf { it.item.amountSatang })) }
                items(entries, key = { it.item.key }) { line(it) }
            }
        }
        Button(
            onClick = { if (nothing) onClose() else onAdd(chosen, removing.toSet()) },
            enabled = nothing || chosen.isNotEmpty() || removing.isNotEmpty(),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = OnAccent, disabledContainerColor = Card2Color, disabledContentColor = MutedColor),
            modifier = Modifier.fillMaxWidth().height(54.dp),
        ) {
            Text(
                if (nothing) "Close" else applyLabel(chosen, removing.size),
                fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun DayHead(title: String, total: String?) {
    Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 4.dp)) {
        Text(title, color = TextColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        if (total != null) Text(total, color = MutedColor, fontSize = 14.sp)
    }
}

/** Whether the balances prove the reading, and where every row of the statement went. */
@Composable
private fun Proof(r: PdfReview) {
    val ok = r.problems.isEmpty()
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CardColor).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.Warning, null, tint = if (ok) Ink else Warn, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                if (ok) "Every balance adds up" else "Some of this statement couldn't be proven",
                color = if (ok) TextColor else Warn, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            )
        }
        Text(
            "${r.rows} rows, ${r.from.shortLabel()} to ${r.to.shortLabel()}: " + buildList {
                add("${r.missing.size} missing")
                if (r.check.isNotEmpty()) add("${r.check.size} to check")
                add("${r.saved} already saved")
                if (r.paidBack > 0) add("${r.paidBack} refunded")
                if (r.moneyIn > 0) add("${r.moneyIn} money in")
            }.joinToString(", "),
            color = MutedColor, fontSize = 13.sp,
        )
        if (!ok) {
            r.problems.take(3).forEach { Text(it, color = TextColor, fontSize = 13.sp) }
            if (r.problems.size > 3) Text("And ${r.problems.size - 3} more like this.", color = MutedColor, fontSize = 13.sp)
            Text("The rows below are right, but check your statement for others.", color = MutedColor, fontSize = 13.sp)
        }
    }
}
