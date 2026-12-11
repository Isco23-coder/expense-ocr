package app.expensetracker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.rounded.Close
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** One block on screen: its area is its share of the whole. */
class Block(val key: Any, val label: String, val value: Long, val color: Color, val onClick: () -> Unit)

private class Cell(val x: Float, val y: Float, val w: Float, val h: Float)

/** Splits a rectangle between sorted values so each gets area in proportion to its value. */
private fun split(values: List<Float>, x: Float, y: Float, w: Float, h: Float, out: MutableList<Cell>, from: Int = 0, to: Int = values.size) {
    if (to - from == 1) { out.add(Cell(x, y, w, h)); return }
    val total = (from until to).sumOf { values[it].toDouble() }
    var acc = 0.0
    var cut = from
    while (cut < to - 1 && acc + values[cut] / 2.0 < total / 2.0) { acc += values[cut]; cut++ }
    if (cut == from) { acc = values[from].toDouble(); cut = from + 1 }
    val share = (acc / total).toFloat()
    if (w >= h) {
        val w1 = w * share
        split(values, x, y, w1, h, out, from, cut)
        split(values, x + w1, y, w - w1, h, out, cut, to)
    } else {
        val h1 = h * share
        split(values, x, y, w, h1, out, from, cut)
        split(values, x, y + h1, w, h - h1, out, cut, to)
    }
}

/** Blocks that fill the space they are given. Biggest first, so the eye lands on where the money went. */
@Composable
fun BlockMap(blocks: List<Block>, modifier: Modifier = Modifier, gap: Dp = 6.dp) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val w = maxWidth.value
        val h = maxHeight.value
        val sorted = remember(blocks) { blocks.sortedByDescending { it.value } }
        val total = sorted.sumOf { it.value }.coerceAtLeast(1L).toFloat()
        // A tiny purchase still gets a block you can tap.
        val values = sorted.map { it.value.toFloat().coerceAtLeast(total * 0.09f) }
        val cells = remember(sorted, w, h) { ArrayList<Cell>().also { if (sorted.isNotEmpty() && w > 0 && h > 0) split(values, 0f, 0f, w, h, it) } }
        sorted.forEachIndexed { i, b ->
            val c = cells.getOrNull(i) ?: return@forEachIndexed
            val bw = (c.w - gap.value).coerceAtLeast(1f)
            val bh = (c.h - gap.value).coerceAtLeast(1f)
            val roomy = bw >= 96f && bh >= 72f
            val medium = bw >= 64f && bh >= 44f
            val tiny = !medium && bw >= 38f && bh >= 30f
            Column(
                Modifier.offset(c.x.dp, c.y.dp).size(bw.dp, bh.dp)
                    .staggerIn(i, sorted.size)
                    .clip(RoundedCornerShape(if (roomy) 22.dp else 14.dp))
                    .background(b.color)
                    .bouncyClick(onClick = b.onClick)
                    .semantics { contentDescription = "${b.label}, ${money(b.value)}" }
                    .padding(if (roomy) 14.dp else if (tiny && !medium) 3.dp else 8.dp),
                verticalArrangement = if (roomy) Arrangement.SpaceBetween else Arrangement.Top,
            ) {
                if (medium) Text(
                    b.label, color = OnAccent, fontSize = if (roomy) (if (bw * bh > 22000f) 22.sp else 15.sp) else 11.sp,
                    fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (medium || tiny) Text(
                    numberText(money(b.value)), color = OnAccent, fontSize = if (roomy) 15.sp else if (tiny) 10.sp else 11.sp,
                    fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
                )
            }
        }
    }
}

/** One category opened up: its colour fills the space and its purchases are listed inside. */
@Composable
fun CategoryPanel(category: app.expensetracker.model.Category, list: List<app.expensetracker.data.Expense>, showDate: Boolean, onOpen: (app.expensetracker.data.Expense) -> Unit, onClose: () -> Unit) {
    androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().clip(RoundedCornerShape(26.dp)).background(category.color)) {
        androidx.compose.foundation.layout.Row(
            Modifier.fillMaxWidth().bouncyClick(onClick = onClose).padding(start = 18.dp, end = 8.dp, top = 12.dp, bottom = 6.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(category.label, color = OnAccent, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text(numberText(money(list.sumOf { it.amountSatang })), color = OnAccent, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
            androidx.compose.material3.Icon(
                androidx.compose.material.icons.Icons.Rounded.Close, contentDescription = "Back to all categories",
                tint = OnAccent, modifier = Modifier.padding(12.dp).size(22.dp),
            )
        }
        androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
            items(list.size, key = { list[it].id }) { i ->
                val e = list[i]
                androidx.compose.foundation.layout.Row(
                    Modifier.fillMaxWidth().heightIn(min = 52.dp).bouncyClick { onOpen(e) },
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    Text(
                        if (showDate) epochToDate(e.epochDay).shortLabel() else timeOf(e.createdAt),
                        color = OnAccent.copy(alpha = 0.7f), fontSize = 13.sp, modifier = Modifier.width(64.dp),
                    )
                    Text(e.note.ifBlank { category.label }, color = OnAccent, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text(numberText(money(e.amountSatang)), color = OnAccent, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
                androidx.compose.material3.HorizontalDivider(color = OnAccent.copy(alpha = 0.18f))
            }
        }
    }
}

