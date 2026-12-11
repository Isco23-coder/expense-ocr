package app.expensetracker.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.expensetracker.model.Category
import app.expensetracker.ocr.ReceiptReader.Mark
import app.expensetracker.ocr.ReceiptReader.MarkKind
import coil.compose.AsyncImage
import java.io.File
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay

private val StageBg = Brush.radialGradient(listOf(Color(0xFF1C2C4D), Color(0xFF0B1322)))
private val StageText = Color(0xFFE8EDF5)
private val StageCard = Color(0xFF16233D)
private val StageSlot = Color(0xFF0F1A30)
private val Unsure = Color(0xFFFFB547)

/**
 * The moment a slip is read. A scan line sweeps the picture, boxes snap around the amount, the
 * category and the date it found, then those words lift off the paper and land in a result card.
 * After that the form opens. Tap anywhere to skip ahead.
 */
@Composable
fun ScanStage(imagePath: String, amountSatang: Long?, category: Category?, date: LocalDate?, marks: List<Mark>, onDone: () -> Unit) {
    val scan = remember { Animatable(0f) }
    val lift = remember { Animatable(0f) }
    var shown by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        scan.animateTo(1f, tween(700, easing = LinearEasing))
        shown = 1; delay(260)
        shown = 2; delay(260)
        shown = 3; delay(520)
        lift.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
        delay(550)
        onDone()
    }
    Dialog(onDismissRequest = onDone, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        ScanStageBody(imagePath, amountSatang, category, date, marks, scan.value, shown, lift.value, onDone)
    }
}

/** One thing found on the slip, as it travels from the paper to its place in the result card. */
private class Found(val text: String, val bg: Color, val ink: Color, val big: Boolean, val mark: Mark?)

@Composable
internal fun ScanStageBody(
    imagePath: String, amountSatang: Long?, category: Category?, date: LocalDate?, marks: List<Mark>,
    scanValue: Float, shown: Int, lift: Float, onTap: () -> Unit,
) {
    val items = listOf(
        Found(amountSatang?.let { money(it) } ?: "No amount found", if (amountSatang != null) Accent else Unsure, OnAccent, true, marks.firstOrNull { it.kind == MarkKind.AMOUNT }),
        category?.let { Found(it.label, it.color, OnAccent, false, marks.firstOrNull { m -> m.kind == MarkKind.CATEGORY }) },
        date?.let { Found(it.shortLabel(), Color(0xFF26354F), StageText, false, marks.firstOrNull { m -> m.kind == MarkKind.DATE }) },
    )
    var imgBounds by remember { mutableStateOf(Rect.Zero) }
    val slots = remember { mutableStateOf(List(3) { Rect.Zero }) }
    val sizes = remember { mutableStateOf(List(3) { IntSize.Zero }) }
    // How far along each item's flight is: they leave one after another.
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    fun progress(i: Int) = ((lift - i * 0.1f) / 0.8f).coerceIn(0f, 1f)

    Box(
        Modifier.fillMaxSize().background(StageBg)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onTap),
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(64.dp))
            Text(
                if (shown == 0) "Reading the slip" else if (amountSatang != null) "Found it" else "Check this one",
                color = StageText, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.clip(CircleShape).background(Color(0xFF1A2640)).padding(horizontal = 14.dp, vertical = 7.dp),
            )
            Spacer(Modifier.height(18.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(StageCard).padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Slot(items[0], progress(0) >= 1f, Modifier.weight(1.2f).height(64.dp)) { r -> slots.value = slots.value.toMutableList().also { it[0] = r } }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Slot(items[1], progress(1) >= 1f, Modifier.fillMaxWidth().height(28.dp)) { r -> slots.value = slots.value.toMutableList().also { it[1] = r } }
                    Slot(items[2], progress(2) >= 1f, Modifier.fillMaxWidth().height(28.dp)) { r -> slots.value = slots.value.toMutableList().also { it[2] = r } }
                }
            }
            Spacer(Modifier.height(18.dp))
            Box(
                Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFF0B1322))
                    .onGloballyPositioned { imgBounds = it.boundsInRoot() },
            ) {
                AsyncImage(File(imagePath), contentDescription = "Slip", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                val boxes = items.mapIndexed { i, f ->
                    animateFloatAsState(if (shown >= i + 1 && f?.mark != null) 1f else 0f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium), label = "box$i").value
                }
                Canvas(Modifier.fillMaxSize()) {
                    if (scanValue < 1f) {
                        val y = size.height * scanValue
                        drawRect(
                            Brush.verticalGradient(listOf(Color.Transparent, Accent.copy(alpha = 0.35f)), startY = y - 90.dp.toPx(), endY = y),
                            topLeft = Offset(0f, y - 90.dp.toPx()), size = Size(size.width, 90.dp.toPx()),
                        )
                        drawRect(Accent, topLeft = Offset(0f, y - 1.5.dp.toPx()), size = Size(size.width, 3.dp.toPx()))
                    }
                    items.forEachIndexed { i, f ->
                        val m = f?.mark ?: return@forEachIndexed
                        val a = (boxes[i].coerceIn(0f, 1f)) * (1f - progress(i))
                        if (a <= 0.01f) return@forEachIndexed
                        val r = markRect(m, size.width, size.height)
                        val grow = 6.dp.toPx() + (1f - boxes[i].coerceIn(0f, 1f)) * 16.dp.toPx()
                        drawRoundRect(
                            Accent.copy(alpha = a), topLeft = Offset(r.left - grow, r.top - grow),
                            size = Size(r.width + grow * 2, r.height + grow * 2), cornerRadius = CornerRadius(8.dp.toPx()), style = Stroke(2.5.dp.toPx()),
                        )
                    }
                }
            }
            Spacer(Modifier.height(40.dp))
        }
        // The words in flight, above everything else.
        items.forEachIndexed { i, f ->
            if (f == null) return@forEachIndexed
            val p = progress(i)
            val pop by animateFloatAsState(if (shown >= i + 1) 1f else 0f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium), label = "pop$i")
            if (pop <= 0.01f || p >= 1f || imgBounds == Rect.Zero || slots.value[i] == Rect.Zero) return@forEachIndexed
            val size = sizes.value[i]
            val from = f.mark?.let { m ->
                val r = markRect(m, imgBounds.width, imgBounds.height)
                Offset(imgBounds.left + r.center.x, imgBounds.top + r.center.y)
            } ?: Offset(imgBounds.center.x, imgBounds.center.y)
            val to = slots.value[i].center
            val arc = sin(p * PI.toFloat())
            val x = from.x + (to.x - from.x) * p - size.width / 2f
            val y = from.y + (to.y - from.y) * p - size.height / 2f - arc * density * 60f
            Box(
                Modifier.offset { IntOffset(x.roundToInt(), y.roundToInt()) }
                    .onSizeChanged { s -> sizes.value = sizes.value.toMutableList().also { it[i] = s } }
                    .graphicsLayer { val sc = pop * (1f + 0.14f * arc); scaleX = sc; scaleY = sc; alpha = pop.coerceIn(0f, 1f) }
                    .shadow((10 * arc).dp, CircleShape),
            ) { Chip(f.text, f.bg, f.ink, f.big) }
        }
    }
}

/** Where a mark sits on the picture, once the picture is fitted into a [w] by [h] box. */
private fun markRect(m: Mark, w: Float, h: Float): Rect {
    val scale = minOf(w / m.imageW, h / m.imageH)
    val ox = (w - m.imageW * scale) / 2f
    val oy = (h - m.imageH * scale) / 2f
    return Rect(ox + m.left * scale, oy + m.top * scale, ox + m.right * scale, oy + m.bottom * scale)
}

/** A place in the result card. It is empty until its word lands, then shows the value. */
@Composable
private fun Slot(item: Found?, landed: Boolean, modifier: Modifier, onPlaced: (Rect) -> Unit) {
    val pop by animateFloatAsState(if (landed) 1f else 0f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium), label = "land")
    Box(
        modifier.clip(RoundedCornerShape(14.dp)).background(StageSlot).onGloballyPositioned { onPlaced(it.boundsInRoot()) },
        contentAlignment = Alignment.Center,
    ) {
        if (item != null && pop > 0.01f) {
            Text(
                item.text, color = if (item.big) item.bg else StageText, maxLines = 1,
                fontSize = if (item.big) 24.sp else 14.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.graphicsLayer { scaleX = pop; scaleY = pop; alpha = pop.coerceIn(0f, 1f) },
            )
        }
    }
}

@Composable
private fun Chip(text: String, bg: Color, Ink: Color, big: Boolean = false) {
    Text(
        text, color = Ink, fontSize = if (big) 20.sp else 15.sp, fontWeight = FontWeight.Bold, maxLines = 1,
        modifier = Modifier.clip(CircleShape).background(bg).padding(horizontal = if (big) 18.dp else 14.dp, vertical = if (big) 11.dp else 9.dp),
    )
}
