package app.expensetracker.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.DayOfWeek
import app.expensetracker.model.Currency
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.ceil
import kotlinx.coroutines.delay

/** Calendar tints, in the colour of the wallet being shown. */
private fun heatColors(): List<Color> = if (Money.currency == Currency.MMK) listOf(
    Color(0xFF20242A),
    Color(0xFF3F3015),
    Color(0xFF7A5A18),
    Color(0xFFC48A2E),
    Accent,
) else listOf(
    Color(0xFF20242A),
    Color(0xFF34411F),
    Color(0xFF55712A),
    Color(0xFF8DB443),
    Accent,
)

/** 0 for no spending, then 1–4 by how close the day is to the month's biggest day. */
private fun level(v: Long, peak: Long): Int =
    if (v <= 0L) 0 else ceil(4.0 * v / peak.coerceAtLeast(1)).toInt().coerceIn(1, 4)

private fun shortMoney(satang: Long): String {
    val b = satang / 100
    return when {
        b <= 0 -> ""
        b >= 10_000_000 -> "${b / 1_000_000}M"
        b >= 1_000_000 -> "${(b / 100_000) / 10.0}M".replace(".0M", "M")
        b >= 10_000 -> "${b / 1000}k"
        b >= 1_000 -> "${(b / 100) / 10.0}k".replace(".0k", "k")
        else -> b.toString()
    }
}

/**
 * The month as a calendar where each day is tinted by how much was spent. Days pop in one
 * after another when the month changes; tap a day to select it.
 */
@Composable
fun HeatCalendar(
    month: YearMonth,
    dayTotals: LongArray,
    today: Int?,
    selected: Int?,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val peak = dayTotals.maxOrNull() ?: 0L
    val lead = month.atDay(1).dayOfWeek.value - 1 // Monday first
    val cells = lead + dayTotals.size
    val rows = (cells + 6) / 7
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DayOfWeek.entries.forEach {
                Text(
                    it.getDisplayName(TextStyle.NARROW, Locale.ENGLISH), color = DimColor, fontSize = 11.sp,
                    textAlign = TextAlign.Center, modifier = Modifier.weight(1f),
                )
            }
        }
        for (r in 0 until rows) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (c in 0 until 7) {
                    val i = r * 7 + c - lead
                    if (i !in dayTotals.indices) {
                        Spacer(Modifier.weight(1f).height(42.dp))
                    } else {
                        HeatCell(
                            day = i + 1,
                            value = dayTotals[i],
                            lvl = level(dayTotals[i], peak),
                            future = today != null && i > today,
                            isToday = i == today,
                            isSelected = i == selected,
                            order = i,
                            trigger = month,
                            onClick = { onSelect(i) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Less", color = DimColor, fontSize = 11.sp, modifier = Modifier.padding(end = 2.dp))
            heatColors().forEach { Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(it)) }
            Text("More", color = DimColor, fontSize = 11.sp, modifier = Modifier.padding(start = 2.dp))
        }
    }
}

@Composable
private fun HeatCell(
    day: Int,
    value: Long,
    lvl: Int,
    future: Boolean,
    isToday: Boolean,
    isSelected: Boolean,
    order: Int,
    trigger: Any,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Pop in, in reading order, each time the month changes.
    val pop = rememberEntrance(trigger)
    LaunchedEffect(trigger) {
        delay(14L * order)
        pop.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow))
    }
    val bg by animateColorAsState(heatColors()[lvl], tween(500), label = "bg")
    val ring by animateColorAsState(
        when {
            isSelected -> TextColor
            isToday -> Accent
            else -> Color.Transparent
        },
        label = "ring",
    )
    val ringWidth by animateDpAsState(if (isSelected) 2.dp else 1.5.dp, label = "rw")
    val fg = if (lvl >= 3) BgColor else TextColor
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier.height(44.dp)
            .graphicsLayer {
                val p = pop.value
                alpha = p.coerceIn(0f, 1f) * if (future) 0.35f else 1f
                scaleX = 0.6f + 0.4f * p
                scaleY = 0.6f + 0.4f * p
            }
            .clip(shape).background(bg).border(ringWidth, ring, shape)
            .bouncyClick(enabled = !future, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 5.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text("$day", color = fg, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, lineHeight = 11.sp)
        Text(
            shortMoney(value), color = fg.copy(alpha = 0.8f), fontSize = 10.sp, lineHeight = 10.sp, fontFamily = NumFont,
            textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * Average spending per weekday for the month (days still to come are left out), as seven
 * bars that grow in; the most expensive weekday is lit.
 */
@Composable
fun WeeklyRhythm(month: YearMonth, dayTotals: LongArray, daysCounted: Int, modifier: Modifier = Modifier) {
    val avg = remember(month, dayTotals.toList(), daysCounted) {
        val sums = LongArray(7)
        val counts = IntArray(7)
        for (i in 0 until daysCounted.coerceAtMost(dayTotals.size)) {
            val w = month.atDay(i + 1).dayOfWeek.value - 1
            sums[w] += dayTotals[i]
            counts[w]++
        }
        LongArray(7) { averageMoney(sums[it], counts[it]) }
    }
    val top = avg.indices.maxByOrNull { avg[it] } ?: 0
    val peak = avg[top].coerceAtLeast(1L)
    val grow = rememberEntrance(month)
    LaunchedEffect(month) { grow.animateTo(1f, tween(800, delayMillis = 250, easing = FastOutSlowInEasing)) }
    val topName = DayOfWeek.of(top + 1).getDisplayName(TextStyle.FULL, Locale.ENGLISH)

    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardColor).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text("Weekly rhythm", color = TextColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text("${topName}s cost most · avg ${money(avg[top])}", color = MutedColor, fontSize = 12.sp)
        }
        Row(Modifier.fillMaxWidth().height(78.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (w in 0 until 7) {
                val frac = avg[w].toFloat() / peak
                val local = (grow.value * 1.4f - w * 0.06f).coerceIn(0f, 1f)
                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                        Box(
                            Modifier.fillMaxWidth().fillMaxHeight((0.1f + 0.9f * frac) * local + 0.001f)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (w == top && avg[w] > 0) Accent else Color(0xFF2E333A))
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        DayOfWeek.of(w + 1).getDisplayName(TextStyle.NARROW, Locale.ENGLISH),
                        color = if (w == top) TextColor else DimColor, fontSize = 10.sp,
                        fontWeight = if (w == top) FontWeight.Bold else FontWeight.Normal,
                    )
                }
            }
        }
    }
}
