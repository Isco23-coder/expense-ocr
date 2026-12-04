package app.expensetracker.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.expensetracker.data.Expense
import coil.compose.AsyncImage
import java.io.File
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max

data class Slice(val category: Category, val value: Long)

fun slicesOf(items: List<Expense>): List<Slice> =
    items.groupBy { Category.of(it.category) }
        .map { (c, list) -> Slice(c, list.sumOf { it.amountSatang }) }
        .sortedByDescending { it.value }

/** Shrinks a little while pressed and springs back: used on every tappable card. */
@Composable
fun Modifier.bouncyClick(enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.95f else 1f,
        spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium),
        label = "press",
    )
    return this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .clickable(interactionSource = source, indication = null, enabled = enabled, onClick = onClick)
}

/** A baht amount that counts up or down to its new value. */
@Composable
fun AnimatedBaht(satang: Long, style: TextStyle, modifier: Modifier = Modifier, color: Color = TextColor) {
    var from by remember { mutableLongStateOf(satang) }
    var to by remember { mutableLongStateOf(satang) }
    val progress = remember { Animatable(1f) }
    LaunchedEffect(satang) {
        if (satang != to) {
            from += ((to - from) * progress.value).toLong()
            to = satang
            progress.snapTo(0f)
            progress.animateTo(1f, tween(650, easing = FastOutSlowInEasing))
        }
    }
    val shown = from + ((to - from) * progress.value).toLong()
    Text(baht(shown), style = style, color = color, modifier = modifier, maxLines = 1)
}

/** Category donut. Tap a slice to pick that category, tap the middle to clear. */
@Composable
fun Donut(
    slices: List<Slice>,
    selected: Category?,
    onSelect: (Category?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val total = max(slices.sumOf { it.value }, 1L).toFloat()
    val sweep = remember { Animatable(0f) }
    LaunchedEffect(slices) {
        sweep.snapTo(0f)
        sweep.animateTo(1f, tween(850, easing = FastOutSlowInEasing))
    }
    val pop by animateFloatAsState(if (selected != null) 1f else 0f, spring(dampingRatio = 0.55f), label = "pop")
    val currentSlices by rememberUpdatedState(slices)
    val select by rememberUpdatedState(onSelect)
    val currentSelected by rememberUpdatedState(selected)

    Canvas(
        modifier.pointerInput(Unit) {
            detectTapGestures { o ->
                val cx = size.width / 2f
                val cy = size.height / 2f
                val dx = o.x - cx
                val dy = o.y - cy
                if (hypot(dx, dy) < size.width * 0.28f || currentSlices.isEmpty()) {
                    select(null); return@detectTapGestures
                }
                var angle = Math.toDegrees(atan2(dy, dx).toDouble()).toFloat() + 90f
                if (angle < 0f) angle += 360f
                val sum = max(currentSlices.sumOf { it.value }, 1L).toFloat()
                var acc = 0f
                for (s in currentSlices) {
                    val sw = s.value * 360f / sum
                    if (angle <= acc + sw) {
                        select(if (currentSelected == s.category) null else s.category)
                        return@detectTapGestures
                    }
                    acc += sw
                }
            }
        }
    ) {
        val stroke = size.minDimension * 0.15f
        val inset = stroke * 0.75f
        val topLeft = Offset(inset, inset)
        val arc = Size(size.width - inset * 2, size.height - inset * 2)
        drawArc(LineColor, 0f, 360f, false, topLeft, arc, style = Stroke(stroke))
        var start = -90f
        val gap = if (slices.size > 1) 3f else 0f
        slices.forEach { s ->
            val sw = s.value * 360f / total
            val isSel = selected == s.category
            val alpha = if (selected == null || isSel) 1f else 0.3f
            val width = if (isSel) stroke * (1f + 0.45f * pop) else stroke
            drawArc(
                s.category.color.copy(alpha = alpha),
                start + gap / 2,
                max(sw - gap, 0.5f) * sweep.value,
                false, topLeft, arc,
                style = Stroke(width, cap = StrokeCap.Butt),
            )
            start += sw * sweep.value
        }
    }
}

/** One bar per day of the month. Bars grow in a wave; tap one to select it. */
@Composable
fun DayBars(
    values: LongArray,
    today: Int?,
    selected: Int?,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val progress = remember { Animatable(0f) }
    val key = values.toList()
    LaunchedEffect(key) {
        progress.snapTo(0f)
        progress.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
    }
    val peak = max(values.maxOrNull() ?: 0L, 1L).toFloat()
    val select by rememberUpdatedState(onSelect)
    val count = values.size
    Canvas(
        modifier.pointerInput(count) {
            detectTapGestures { o ->
                val i = (o.x / (size.width / count.toFloat())).toInt().coerceIn(0, count - 1)
                select(i)
            }
        }
    ) {
        val slot = size.width / count
        val gap = slot * 0.24f
        val bw = slot - gap
        val minH = 3.dp.toPx()
        for (i in 0 until count) {
            val local = (progress.value * 1.5f - i.toFloat() / count * 0.5f).coerceIn(0f, 1f)
            val eased = FastOutSlowInEasing.transform(local)
            val h = max(size.height * (values[i] / peak) * eased, minH)
            val color = when {
                i == selected -> TextColor
                i == today -> Lime
                selected != null && values[i] > 0 -> Color(0xFF3A3F47)
                values[i] > 0 -> Color(0xFF4A505A)
                else -> Color(0xFF24282E)
            }
            drawRoundRect(color, Offset(i * slot + gap / 2, size.height - h), Size(bw, h), CornerRadius(bw / 2.4f))
        }
    }
}

@Composable
fun ProgressLine(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    val anim = remember { Animatable(0f) }
    LaunchedEffect(fraction) { anim.animateTo(fraction, tween(750, easing = FastOutSlowInEasing)) }
    Box(modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Color(0xFF2A2E35))) {
        Box(Modifier.fillMaxWidth(anim.value.coerceIn(0f, 1f)).height(4.dp).clip(CircleShape).background(color))
    }
}

@Composable
fun Thumb(e: Expense, size: Int = 44) {
    val cat = Category.of(e.category)
    Box(
        Modifier.size(size.dp).clip(RoundedCornerShape(12.dp)).background(Card2Color),
        contentAlignment = Alignment.Center,
    ) {
        if (e.imagePath != null) {
            AsyncImage(
                model = File(e.imagePath),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                Modifier.align(Alignment.BottomEnd).padding(3.dp).size(10.dp)
                    .clip(CircleShape).background(cat.color).border(1.5.dp, BgColor, CircleShape)
            )
        } else {
            Icon(cat.icon, contentDescription = null, tint = cat.color, modifier = Modifier.size(20.dp))
        }
    }
}

/** One expense. Swipe it left (or tap the bin) to delete. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpenseRow(
    e: Expense,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    showDate: Boolean = false,
) {
    val cat = Category.of(e.category)
    val latestDelete by rememberUpdatedState(onDelete)
    val swipe = rememberSwipeToDismissBoxState(
        confirmValueChange = { v ->
            if (v == SwipeToDismissBoxValue.EndToStart) latestDelete()
            v == SwipeToDismissBoxValue.EndToStart
        },
        positionalThreshold = { it * 0.4f },
    )
    Column(modifier) {
        SwipeToDismissBox(
            state = swipe,
            enableDismissFromStartToEnd = false,
            backgroundContent = {
                val p = swipe.progress.takeIf { swipe.dismissDirection == SwipeToDismissBoxValue.EndToStart } ?: 0f
                val armed = swipe.targetValue == SwipeToDismissBoxValue.EndToStart
                val iconScale by animateFloatAsState(if (armed) 1.25f else 0.8f + p * 0.4f, spring(dampingRatio = 0.4f), label = "bin")
                Box(
                    Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp))
                        .background(Danger.copy(alpha = (0.15f + p * 0.6f).coerceAtMost(0.75f)))
                        .padding(end = 22.dp),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Icon(
                        Icons.Rounded.DeleteOutline, contentDescription = null, tint = TextColor,
                        modifier = Modifier.graphicsLayer { scaleX = iconScale; scaleY = iconScale; rotationZ = p * -18f },
                    )
                }
            },
        ) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(BgColor).clickable(onClick = onClick)
                    .padding(vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Thumb(e)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        e.note.ifBlank { cat.label }, color = TextColor, fontSize = 15.sp,
                        fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    val sub = if (showDate) epochToDate(e.epochDay).shortLabel() else timeOf(e.createdAt)
                    Text("${cat.label} · $sub", color = MutedColor, fontSize = 12.sp, maxLines = 1)
                }
                Text(baht(e.amountSatang), color = TextColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete expense", tint = Danger)
                }
            }
        }
        HorizontalDivider(color = LineColor, thickness = 1.dp)
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, color = TextColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = modifier)
}

@Composable
fun EmptyState(text: String, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().padding(vertical = 36.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.floating().size(56.dp).clip(CircleShape).background(CardColor),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.AutoMirrored.Rounded.ReceiptLong, contentDescription = null, tint = DimColor)
        }
        Text(text, color = MutedColor, fontSize = 14.sp, textAlign = TextAlign.Center)
    }
}

/** Category card used on both tabs: name, amount, share bar. Selected = outlined. */
@Composable
fun CategoryCard(
    slice: Slice,
    share: Float,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val border by animateColorAsState(if (selected) slice.category.color else Color.Transparent, label = "border")
    val bg by animateColorAsState(if (selected) slice.category.color.copy(alpha = 0.12f) else CardColor, label = "bg")
    Column(
        modifier
            .bouncyClick(onClick = onClick)
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .border(1.5.dp, border, RoundedCornerShape(16.dp))
            .heightIn(min = 44.dp)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(slice.category.color))
            Spacer(Modifier.width(6.dp))
            Text(slice.category.label, color = MutedColor, fontSize = 12.sp, modifier = Modifier.weight(1f), maxLines = 1)
            Text("${(share * 100).toInt()}%", color = MutedColor, fontSize = 12.sp)
        }
        Text(baht(slice.value), color = TextColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        ProgressLine(share, slice.category.color)
    }
}
