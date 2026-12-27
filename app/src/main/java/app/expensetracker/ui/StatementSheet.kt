package app.expensetracker.ui

import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.expensetracker.importer.RefundedSaved
import app.expensetracker.importer.StatementItem
import app.expensetracker.model.Category

/**
 * The lines read from a transaction-list screenshot. New lines start ticked; lines already
 * saved on that day start unticked and say so. Tap a line to tick it, tap its icon to
 * change the category.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatementSheet(items: List<StatementItem>, refunds: Map<java.time.LocalDate, Int>, stillSaved: List<RefundedSaved>, loose: List<String>, onAdd: (List<StatementItem>, Set<Long>) -> Unit, onCancel: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onCancel,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = BgColor,
        shape = RoundedCornerShape(16.dp),
    ) {
        StatementReview(items, onAdd, refunds, stillSaved, loose)
    }
}

/** The body of [StatementSheet]: the list of lines and the Add button. */
@Composable
fun StatementReview(
    items: List<StatementItem>, onAdd: (List<StatementItem>, Set<Long>) -> Unit,
    refunds: Map<java.time.LocalDate, Int> = emptyMap(), stillSaved: List<RefundedSaved> = emptyList(), loose: List<String> = emptyList(),
) {
    val remove = remember { mutableStateMapOf<Long, Boolean>() }
    val removing = remove.filterValues { it }.keys
    val ticked = remember { mutableStateMapOf<Int, Boolean>().apply { items.forEach { put(it.key, !it.alreadySaved && it.hint == null) } } }
    val cats = remember { mutableStateMapOf<Int, Category>().apply { items.forEach { put(it.key, it.category) } } }
    val chosen = items.filter { ticked[it.key] == true }.map { it.copy(category = cats.getValue(it.key)) }
    val already = items.count { it.alreadySaved }

    Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(if (items.isEmpty()) "No new payments" else if (items.size == 1) "1 payment found" else "${items.size} payments found", color = TextColor, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        if (items.isNotEmpty()) Text(
            if (already > 0) "$already already saved on that day — left out. Tap a line to change."
            else if (items.any { it.hint != null }) "Lines the app isn't sure about aren't ticked. Tap a line to change."
            else "All new. Tap a line to leave it out, tap the icon to change the category.",
            color = MutedColor, fontSize = 13.sp,
        )
        DaySummary(items, refunds)
        if (loose.isNotEmpty()) Text(
            "No payment of the same amount was found for: ${loose.joinToString("; ")}. Part of a payment may have been refunded.",
            color = Warn, fontSize = 13.sp,
        )
        LazyColumn(Modifier.weight(1f, fill = false).heightIn(max = 460.dp)) {
            refundedRows(stillSaved, removing) { remove[it] = remove[it] != true }
            itemsIndexed(items, key = { _, it -> it.key }) { i, item ->
                StatementLine(
                    item = item,
                    category = cats.getValue(item.key),
                    on = ticked[item.key] == true,
                    onToggle = { ticked[item.key] = ticked[item.key] != true },
                    onCategory = {
                        val all = Category.entries
                        cats[item.key] = all[(all.indexOf(cats.getValue(item.key)) + 1) % all.size]
                    },
                    modifier = Modifier.staggerIn(i, items),
                    hint = item.hint,
                )
            }
        }
        Button(
            onClick = { onAdd(chosen, removing.toSet()) },
            enabled = chosen.isNotEmpty() || removing.isNotEmpty(),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = OnAccent, disabledContainerColor = Card2Color),
            modifier = Modifier.fillMaxWidth().height(54.dp),
        ) {
            Text(
                applyLabel(chosen, removing.size),
                fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
internal fun StatementLine(
    item: StatementItem,
    category: Category,
    on: Boolean,
    onToggle: () -> Unit,
    onCategory: () -> Unit,
    modifier: Modifier = Modifier,
    hint: String? = null,
) {
    val alpha by animateFloatAsState(if (on || hint != null) 1f else 0.45f, label = "a")
    val box by animateColorAsState(if (on) Accent else Card2Color, label = "box")
    val tint by animateColorAsState(category.color, label = "cat")
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).bouncyClick(onClick = onToggle).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(24.dp).clip(RoundedCornerShape(16.dp)).background(box)
                .border(1.5.dp, if (on) Accent else DimColor, RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (on) Icon(Icons.Rounded.Check, null, tint = OnAccent, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Box(
            Modifier.size(38.dp).graphicsLayer { this.alpha = alpha }.clip(RoundedCornerShape(16.dp))
                .background(tint.copy(alpha = 0.18f)).bouncyClick(onClick = onCategory),
            contentAlignment = Alignment.Center,
        ) {
            Icon(category.icon, category.label, tint = tint, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).graphicsLayer { this.alpha = alpha }) {
            Text(item.name, color = TextColor, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(item.date.shortLabel(), item.time, category.label).joinToString(" · "),
                color = MutedColor, fontSize = 12.sp,
            )
            if (item.alreadySaved) Text("Already saved", color = Warn, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            if (hint != null) Text(hint, color = Warn, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Text(
            money(item.amountSatang), color = TextColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.graphicsLayer { this.alpha = alpha },
        )
    }
}

/** One line per day: how many payments were made, and where each went (new, already saved, paid back). */
@Composable
private fun DaySummary(items: List<StatementItem>, refunds: Map<java.time.LocalDate, Int>) {
    val days = (items.map { it.date } + refunds.keys).distinct().sortedDescending()
    if (days.isEmpty()) return
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(CardColor).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        days.forEach { day ->
            val mine = items.filter { it.date == day }
            val back = refunds[day] ?: 0
            val saved = mine.count { it.alreadySaved }
            val fresh = mine.size - saved
            val parts = buildList {
                add("$fresh new")
                if (saved > 0) add("$saved already saved")
                if (back > 0) add("$back refunded")
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(day.shortLabel(), color = TextColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(64.dp))
                Text(
                    (mine.size + back).let { if (it == 1) "1 payment" else "$it payments" } + " · " + parts.joinToString(" · "),
                    color = MutedColor, fontSize = 13.sp,
                )
            }
        }
    }
}

/** What the main button will do: "Add 3 · ฿500", "Remove 2", or both. */
internal fun applyLabel(chosen: List<StatementItem>, removing: Int): String = when {
    chosen.isEmpty() && removing == 0 -> "Nothing ticked"
    chosen.isEmpty() -> "Remove $removing"
    removing == 0 -> "Add ${chosen.size} · ${money(chosen.sumOf { it.amountSatang })}"
    else -> "Add ${chosen.size} · ${money(chosen.sumOf { it.amountSatang })}, remove $removing"
}

/** Expenses in the wallet whose money came back. Nothing is removed unless it is marked here. */
internal fun LazyListScope.refundedRows(list: List<RefundedSaved>, removing: Set<Long>, onToggle: (Long) -> Unit) {
    if (list.isEmpty()) return
    item(key = "still") {
        Column(Modifier.padding(top = 6.dp, bottom = 4.dp)) {
            Text("Refunded, but still in your records", color = TextColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text("Remove the ones you got your money back for.", color = MutedColor, fontSize = 13.sp)
        }
    }
    items(list, key = { "s${it.id}" }) { r ->
        val on = r.id in removing
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "${money(r.amountSatang)}  ${r.name}", color = if (on) MutedColor else TextColor, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    textDecoration = if (on) TextDecoration.LineThrough else null,
                )
                Text(listOfNotNull(r.date.shortLabel(), r.time).joinToString(" "), color = MutedColor, fontSize = 12.sp)
                Text(r.reason, color = Warn, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
            Spacer(Modifier.width(10.dp))
            Box(
                Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(16.dp)).background(if (on) Accent else Card2Color)
                    .bouncyClick(onClick = { onToggle(r.id) }).padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) { Text(if (on) "Keep" else "Remove", color = if (on) OnAccent else TextColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
        }
    }
}
