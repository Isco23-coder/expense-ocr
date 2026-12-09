package app.expensetracker.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.expensetracker.data.Expense
import app.expensetracker.model.Category
import coil.compose.AsyncImage
import java.io.File
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max

data class Slice(val category: Category, val value: Long)

/** A fixed-width comma leaves a hole in a number, so pull what follows it back in. */
fun numberText(text: String): AnnotatedString = AnnotatedString(text)

/** Big-number size that steps down so long totals still fit on one line. */
fun heroSize(satang: Long, max: Int = 44): TextUnit {
    val n = moneyWidth(satang)
    val base = max.toFloat()
    return (if (n <= 7) base else if (n <= 9) base * 0.82f else if (n <= 11) base * 0.64f else base * 0.5f).sp
}

/** Rounded top, zigzag "torn receipt" bottom. [depth] is the height of the teeth. */
class TornBottomShape(private val radius: Dp, private val tooth: Dp, private val depth: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val r = with(density) { radius.toPx() }
        val d = with(density) { depth.toPx() }
        val body = size.height - d
        val n = max(1, Math.round(size.width / with(density) { tooth.toPx() }))
        val step = size.width / n
        val path = Path().apply {
            moveTo(0f, r)
            arcTo(Rect(0f, 0f, 2 * r, 2 * r), 180f, 90f, false)
            lineTo(size.width - r, 0f)
            arcTo(Rect(size.width - 2 * r, 0f, size.width, 2 * r), 270f, 90f, false)
            lineTo(size.width, body)
            var x = size.width
            repeat(n) {
                lineTo(x - step / 2, size.height)
                lineTo(x - step, body)
                x -= step
            }
            close()
        }
        return Outline.Generic(path)
    }
}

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
fun AnimatedMoney(satang: Long, style: TextStyle, modifier: Modifier = Modifier, color: Color = TextColor) {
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
    Text(numberText(money(shown)), style = style.copy(fontFamily = NumFont), color = color, modifier = modifier, maxLines = 1)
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
    val still = LocalInspectionMode.current
    val sweep = rememberEntrance(Unit)
    LaunchedEffect(slices) {
        if (still) return@LaunchedEffect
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

@Composable
fun ProgressLine(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    val still = LocalInspectionMode.current
    val anim = remember { Animatable(if (still) fraction else 0f) }
    LaunchedEffect(fraction) { anim.animateTo(fraction, tween(750, easing = FastOutSlowInEasing)) }
    Box(modifier.fillMaxWidth().height(5.dp).background(Card2Color)) {
        Box(Modifier.fillMaxWidth(anim.value.coerceIn(0f, 1f)).height(5.dp).background(color))
    }
}

@Composable
fun Thumb(e: Expense, size: Int = 44, dark: Boolean = false) {
    val cat = Category.of(e.category)
    Box(
        Modifier.size(size.dp).clip(RoundedCornerShape(14.dp)).background(if (dark) DeckChip else CardColor),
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
                    .clip(CircleShape).background(cat.color).border(1.5.dp, if (dark) Deck else BgColor, CircleShape)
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
    dark: Boolean = false,
) {
    val cat = Category.of(e.category)
    val fg = if (dark) OnDeck else TextColor
    val sub = if (dark) OnDeckMuted else MutedColor
    val rowBg = if (dark) Deck else BgColor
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
                    Modifier.fillMaxSize()
                        .background(Danger.copy(alpha = (0.2f + p * 0.8f).coerceAtMost(1f)))
                        .padding(end = 22.dp),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Icon(
                        Icons.Rounded.DeleteOutline, contentDescription = null, tint = Color.White,
                        modifier = Modifier.graphicsLayer { scaleX = iconScale; scaleY = iconScale; rotationZ = p * -18f },
                    )
                }
            },
        ) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 68.dp).background(rowBg)
                    .clickable(onClick = onClick).padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Thumb(e, 42, dark)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        e.note.ifBlank { cat.label }, color = fg, fontSize = 16.sp,
                        fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    val subText = if (showDate) epochToDate(e.epochDay).shortLabel() else timeOf(e.createdAt)
                    Text("${cat.label}, $subText", color = sub, fontSize = 12.sp, maxLines = 1)
                }
                Text(
                    numberText(money(e.amountSatang)), color = fg, fontSize = 16.sp,
                    fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false,
                )
            }
        }
        HorizontalDivider(color = if (dark) DeckLine else LineColor, thickness = 1.dp)
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, color = TextColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = modifier)
}

@Composable
fun EmptyState(text: String, modifier: Modifier = Modifier, dark: Boolean = false) {
    Column(
        modifier.fillMaxWidth().padding(vertical = 36.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(56.dp).clip(CircleShape).background(if (dark) DeckChip else CardColor),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.AutoMirrored.Rounded.ReceiptLong, contentDescription = null, tint = if (dark) OnDeckMuted else DimColor)
        }
        Text(text, color = if (dark) OnDeckMuted else MutedColor, fontSize = 14.sp, textAlign = TextAlign.Center)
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
    val bg by animateColorAsState(if (selected) slice.category.color else BgColor, label = "bg")
    Column(
        modifier
            .bouncyClick(onClick = onClick)
            .background(bg)
            .border(2.dp, Ink)
            .heightIn(min = 44.dp)
            .padding(horizontal = 10.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MonoLabel(slice.category.label, Modifier.weight(1f), size = 10)
            Text("${(share * 100).toInt()}%", color = Ink, fontSize = 11.sp, fontFamily = NumFont)
        }
        val digits = moneyWidth(slice.value)
        Text(
            numberText(money(slice.value)), color = TextColor, fontSize = if (digits <= 7) 16.sp else if (digits <= 9) 14.sp else 12.sp,
            fontFamily = Display, maxLines = 1, softWrap = false,
        )
        ProgressLine(share, Ink)
    }
}


/** A hairline divider. */
@Composable
fun Rule(thickness: Dp = 1.dp, modifier: Modifier = Modifier, color: Color = LineColor) {
    Box(modifier.fillMaxWidth().height(1.dp).background(color))
}

/** Small supporting text: sentence case, medium weight. */
@Composable
fun MonoLabel(text: String, modifier: Modifier = Modifier, color: Color = Ink, size: Int = 11) {
    Text(
        text, color = color, fontWeight = FontWeight.Medium,
        fontSize = (size + 2).sp, maxLines = 1, modifier = modifier,
    )
}

/** One line of display type, sized in a single pass so it exactly fits the width it is given. */
@Composable
fun FitText(
    text: AnnotatedString,
    maxSize: Float,
    modifier: Modifier = Modifier,
    color: Color = Ink,
    minSize: Float = 18f,
) {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    androidx.compose.foundation.layout.BoxWithConstraints(modifier) {
        val probe = 100f
        val style = TextStyle(fontFamily = Display, fontSize = probe.sp, letterSpacing = (-0.04).em)
        val wide = measurer.measure(text, style, maxLines = 1, softWrap = false).size.width.coerceAtLeast(1)
        val fit = (constraints.maxWidth.toFloat() / wide * probe * 0.97f).coerceIn(minSize, maxSize)
        Text(
            text, color = color, fontFamily = Display, fontSize = fit.sp, letterSpacing = (-0.04).em,
            maxLines = 1, softWrap = false, lineHeight = (fit * 1.05f).sp,
        )
    }
}
