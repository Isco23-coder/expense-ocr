package app.expensetracker.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import app.expensetracker.data.Expense
import app.expensetracker.model.Category
import java.time.LocalDate
import kotlin.math.roundToInt

/** The day a bar was tapped on, and where that bar sits on screen (root coordinates). */
class OpenDay(val date: LocalDate, val bar: Rect)

/**
 * A day opening out of its bar: the card starts as the bar's own rectangle and grows into the
 * space under the chart, so it is clear which bar it came from. [reveal] runs 0→1.
 */
@Composable
internal fun DayCardOverlay(
    open: OpenDay, rows: List<Expense>, reveal: Float, target: Rect, origin: Offset,
    onOpen: (Expense) -> Unit, onOpenDay: () -> Unit, onClose: () -> Unit,
) {
    val d = LocalDensity.current
    val r = reveal.coerceIn(0f, 1f)
    val left = lerp(open.bar.left, target.left, r) - origin.x
    val top = lerp(open.bar.top, target.top, r) - origin.y
    val w = lerp(open.bar.width, target.width, r)
    val h = lerp(open.bar.height, target.height, r)
    Box(
        Modifier.offset { IntOffset(left.roundToInt(), top.roundToInt()) }
            .size(with(d) { w.toDp() }, with(d) { h.toDp() })
            .clip(RoundedCornerShape(lerp(2f, 22f, r).dp))
            .background(lerpColor(Accent, CardColor, (r * 2.5f).coerceAtMost(1f)))
            .border(1.dp, Accent.copy(alpha = 0.5f * (1f - r)), RoundedCornerShape(lerp(2f, 22f, r).dp)),
    ) {
        // The content keeps its final size and is revealed by the growing frame.
        Box(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).requiredSize(with(d) { target.width.toDp() }, with(d) { target.height.toDp() })) {
            DayCardBody(open.date, rows, r, onOpen, onOpenDay, onClose)
        }
    }
}

/** What is inside the card: the day, its total, its rows, and a way into the full day. */
@Composable
internal fun DayCardBody(
    date: LocalDate, rows: List<Expense>, reveal: Float,
    onOpen: (Expense) -> Unit, onOpenDay: () -> Unit, onClose: () -> Unit,
) {
    val total = rows.sumOf { it.amountSatang }
    val head = ((reveal - 0.55f) / 0.45f).coerceIn(0f, 1f)
    Column(Modifier.fillMaxSize().padding(14.dp)) {
        Row(Modifier.fillMaxWidth().graphicsLayer { alpha = head }, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(date.longLabel(), color = TextColor, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(
                    "${money(total)} · ${rows.size} ${if (rows.size == 1) "expense" else "expenses"}",
                    color = MutedColor, fontSize = 13.sp,
                )
            }
            Box(
                Modifier.size(40.dp).clip(CircleShape).bouncyClick { onClose() }.semantics { contentDescription = "Close the day" },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Close, contentDescription = null, tint = MutedColor, modifier = Modifier.size(20.dp)) }
        }
        Spacer(Modifier.height(10.dp))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            rows.forEachIndexed { i, e ->
                val p = ((reveal - 0.5f - i.coerceAtMost(6) * 0.06f) / 0.35f).coerceIn(0f, 1f)
                val cat = Category.of(e.category)
                Row(
                    Modifier.fillMaxWidth().graphicsLayer { alpha = p; translationY = (1f - p) * 14.dp.toPx() }
                        .clip(RoundedCornerShape(14.dp)).background(Card2Color).bouncyClick { onOpen(e) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(cat.color))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(e.note.ifBlank { cat.label }, color = TextColor, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(cat.label + (e.time?.let { " · $it" } ?: ""), color = MutedColor, fontSize = 12.sp)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(numberText(money(e.amountSatang)), color = TextColor, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Box(
            Modifier.fillMaxWidth().height(44.dp).graphicsLayer { alpha = head }.clip(RoundedCornerShape(22.dp)).background(Accent).bouncyClick { onOpenDay() },
            contentAlignment = Alignment.Center,
        ) { Text("Open this day", color = OnAccent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
    }
}
