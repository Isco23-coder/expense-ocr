package app.expensetracker.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.expensetracker.model.Category
import java.time.LocalDate
import kotlinx.coroutines.delay

private val BlobDim = Color(0xE60B1722)
private val Soft = Color(0xFF1B3C0A)

/** What was read from the slip. [found] is false while it is still being read. */
class BlobResult(val amountSatang: Long?, val category: Category?, val date: LocalDate?)

/**
 * One lime shape carries the whole add: the Snap button becomes a circle that rings while the slip
 * is read, turns into a check, then opens into a card with what was found. After that the form
 * opens, and saving sends the amount into the day total (see [SuccessBurst]).
 * Tap anywhere to skip ahead once the result is in.
 */
@Composable
fun BlobStage(result: BlobResult?, importing: Boolean, onDone: () -> Unit, onGone: () -> Unit, from: androidx.compose.ui.geometry.Rect? = null) {
    val morph = remember { Animatable(0f) }
    val ring = remember { Animatable(0f) }
    val check = remember { Animatable(0f) }
    val card = remember { Animatable(0f) }
    val done by rememberUpdatedState(onDone)
    val gone by rememberUpdatedState(onGone)
    LaunchedEffect(Unit) { morph.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessLow)) }
    LaunchedEffect(result != null) {
        if (result == null) return@LaunchedEffect
        while (morph.value < 0.98f) delay(16)
        ring.animateTo(1f, tween(320))
        check.animateTo(1f, tween(300))
        delay(120)
        card.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessLow))
        delay(1000)
        done()
    }
    LaunchedEffect(importing, result != null) {
        if (!importing && result == null) { delay(200); gone() }
    }
    val spin by rememberInfiniteTransition(label = "spin").animateFloat(0f, 360f, infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart), label = "a")
    val breathe by rememberInfiniteTransition(label = "br").animateFloat(1f, 1.07f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "b")
    Dialog(onDismissRequest = { if (result != null) done() }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        BlobStageBody(result, morph.value, spin, ring.value, check.value, card.value, breathe, from) { if (result != null) done() }
    }
}

@Composable
internal fun BlobStageBody(
    result: BlobResult?, morph: Float, spin: Float, ring: Float, check: Float, card: Float, breathe: Float,
    from: androidx.compose.ui.geometry.Rect? = null, onTap: () -> Unit,
) {
    val dens = androidx.compose.ui.platform.LocalDensity.current
    BoxWithConstraints(
        Modifier.fillMaxSize().background(BlobDim.copy(alpha = BlobDim.alpha * morph))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onTap),
    ) {
        val w = maxWidth
        val h = maxHeight
        // Where the shape is: the Snap button, then a circle in the middle, then a card around it.
        // The shape starts exactly where the Snap button is, when its position is known.
        val pillW = from?.let { with(dens) { it.width.toDp() } } ?: (w - 40.dp)
        val pillH = from?.let { with(dens) { it.height.toDp() } } ?: 54.dp
        val pillCx = from?.let { with(dens) { it.center.x.toDp() } } ?: (w / 2)
        val circle = 88.dp
        val cardW = minOf(w - 56.dp, 320.dp)
        val cardH = 176.dp
        val centerY = h * 0.42f
        val pillTop = from?.let { with(dens) { it.top.toDp() } } ?: (h - pillH - 24.dp)
        fun shape(m: Float, c: Float): List<Dp> {
            val sw = lerp(pillW, circle, m.coerceIn(0f, 1f))
            val sh = lerp(pillH, circle, m.coerceIn(0f, 1f))
            val cx = lerp(pillCx, w / 2, m.coerceIn(0f, 1f))
            val cy = lerp(pillTop + pillH / 2, centerY, m.coerceIn(0f, 1f))
            val fw = lerp(sw, cardW, c); val fh = lerp(sh, cardH, c)
            return listOf(cx - fw / 2, cy - fh / 2, fw, fh)
        }
        val (x, y, bw, bh) = shape(morph, card)
        val radius = minOf(bh / 2, lerp(lerp(20.dp, circle / 2, morph.coerceIn(0f, 1f)), 28.dp, card))
        val ringAlpha = (morph * (1f - check)).coerceIn(0f, 1f) * (1f - card)
        val pulse = if (result == null && card == 0f) breathe else 1f

        // The ring around the circle: turns while reading, closes when the slip is read.
        Canvas(Modifier.offset(w / 2 - 56.dp, centerY - 56.dp).size(112.dp).alpha(ringAlpha)) {
            val sweep = if (ring > 0f) 360f * ring else 90f
            val start = if (ring > 0f) -90f else spin - 90f
            drawArc(Accent, start, sweep, false, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round), topLeft = Offset(4.dp.toPx(), 4.dp.toPx()), size = Size(size.width - 8.dp.toPx(), size.height - 8.dp.toPx()))
        }
        androidx.compose.foundation.layout.Box(
            Modifier.offset(x, y).size(bw, bh).graphicsLayer { scaleX = pulse; scaleY = pulse }
                .clip(RoundedCornerShape(radius)).background(Accent),
            contentAlignment = Alignment.Center,
        ) {
            if (check > 0f && card < 0.35f) Canvas(Modifier.size(40.dp).alpha(1f - card * 2.5f)) {
                val p = Path().apply { moveTo(size.width * 0.18f, size.height * 0.54f); lineTo(size.width * 0.42f, size.height * 0.76f); lineTo(size.width * 0.82f, size.height * 0.28f) }
                val m = PathMeasure().apply { setPath(p, false) }
                val seg = Path()
                m.getSegment(0f, m.length * check, seg, true)
                drawPath(seg, OnAccent, style = Stroke(5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            if (card > 0.4f && result != null) Column(
                Modifier.width(cardW).padding(horizontal = 22.dp).alpha(((card - 0.4f) / 0.6f).coerceIn(0f, 1f)).graphicsLayer { translationY = (1f - card) * 24f },
                horizontalAlignment = Alignment.Start,
            ) {
                val found = result.amountSatang != null
                Text(if (found) "Found it" else "Check this one", color = Soft, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Text(
                    result.amountSatang?.let { money(it) } ?: "No amount found", color = OnAccent,
                    fontFamily = Display, fontSize = if (found) 44.sp else 30.sp, letterSpacing = (-1).sp, textAlign = TextAlign.Start,
                )
                val line = listOfNotNull(result.category?.label, result.date?.shortLabel()).joinToString(", ")
                if (line.isNotEmpty()) Text(line, color = OnAccent, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                if (!found) Text("You'll type it on the next screen", color = Soft, fontSize = 13.sp)
            }
        }
        if (result == null) Text(
            "Reading the slip", color = Color(0xFFE8EDF5), fontSize = 14.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.offset(w / 2 - 70.dp, centerY + 72.dp).width(140.dp).alpha(morph), textAlign = TextAlign.Center,
        )
    }
}
