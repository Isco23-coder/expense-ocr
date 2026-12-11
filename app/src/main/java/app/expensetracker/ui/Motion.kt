package app.expensetracker.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.expensetracker.model.Category
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * A 0→1 value for an entrance animation. Previews and screenshot tests draw a single frame,
 * so there it starts at 1 and the content is shown as it ends up.
 */
@Composable
fun rememberEntrance(key: Any?): Animatable<Float, AnimationVector1D> {
    val still = LocalInspectionMode.current
    return remember(key) { Animatable(if (still) 1f else 0f) }
}

/**
 * Rows slide up and fade in one after another. [trigger] restarts the cascade (e.g. the day
 * shown); rows added later on the same screen just appear through animateItem.
 */
fun Modifier.staggerIn(index: Int, trigger: Any?): Modifier = composed {
    val anim = rememberEntrance(trigger)
    LaunchedEffect(trigger) {
        delay(40L * index.coerceAtMost(10))
        anim.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow))
    }
    graphicsLayer {
        alpha = anim.value.coerceIn(0f, 1f)
        translationY = (1f - anim.value) * 28.dp.toPx()
    }
}

/** A slow up-and-down drift, for empty-state icons. */
fun Modifier.floating(): Modifier = composed {
    val t = rememberInfiniteTransition(label = "float")
    val y by t.animateFloat(
        -4f, 4f,
        infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "y",
    )
    graphicsLayer { translationY = y.dp.toPx() }
}

/** A soft light band that sweeps across, for things that want attention (an update). */
fun Modifier.shimmer(color: Color = Color.White.copy(alpha = 0.10f)): Modifier = composed {
    val t = rememberInfiniteTransition(label = "shimmer")
    val x by t.animateFloat(
        -1f, 2f,
        infiniteRepeatable(tween(2200, delayMillis = 600, easing = LinearEasing)),
        label = "x",
    )
    drawWithContent {
        drawContent()
        val w = size.width
        drawRect(
            Brush.linearGradient(
                listOf(Color.Transparent, color, Color.Transparent),
                start = Offset(w * x - w * 0.3f, 0f),
                end = Offset(w * x + w * 0.3f, size.height),
            )
        )
    }
}

/** A dot with a ring that keeps pulsing outwards. */
@Composable
fun PulsingDot(color: Color, modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "pulse")
    val p by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing)), label = "p")
    Canvas(modifier.size(18.dp)) {
        val r = size.minDimension / 2
        drawCircle(color.copy(alpha = (1f - p) * 0.5f), radius = r * (0.35f + 0.65f * p))
        drawCircle(color, radius = r * 0.35f)
    }
}

/**
 * The little celebration after a save: a lime disc pops in with a tick, a ring and sparks
 * fly out, and the amount floats up. Calls [onDone] when finished.
 */
@Composable
fun SuccessBurst(amount: Long, onDone: () -> Unit, modifier: Modifier = Modifier) {
    val pop = remember { Animatable(0f) }
    val ring = remember { Animatable(0f) }
    val fade = remember { Animatable(1f) }
    val fly = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { delay(450); fly.animateTo(1f, tween(520, easing = FastOutSlowInEasing)) }
        launch { pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow)) }
        launch { ring.animateTo(1f, tween(650, easing = FastOutSlowInEasing)) }
        delay(900)
        fade.animateTo(0f, tween(260))
        onDone()
    }
    Box(modifier.fillMaxSize().graphicsLayer { alpha = fade.value }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(220.dp)) {
            val c = center
            val base = 40.dp.toPx()
            val rr = base + ring.value * 70.dp.toPx()
            drawCircle(Accent.copy(alpha = (1f - ring.value) * 0.7f), radius = rr, style = Stroke(width = 3.dp.toPx() * (1f - ring.value) + 0.5f))
            for (i in 0 until 10) {
                val a = Math.toRadians(i * 36.0 + 18)
                val d = base + ring.value * 80.dp.toPx()
                val col = if (i % 2 == 0) Accent else Category.entries[i % Category.entries.size].color
                drawCircle(
                    col.copy(alpha = 1f - ring.value),
                    radius = 4.dp.toPx() * (1f - ring.value * 0.6f),
                    center = Offset(c.x + cos(a).toFloat() * d, c.y + sin(a).toFloat() * d),
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.size(80.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value }
                    .drawWithContent {
                        drawCircle(Accent)
                        drawContent()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Check, contentDescription = "Saved", tint = OnAccent, modifier = Modifier.size(44.dp))
            }
            Spacer(Modifier.height(14.dp))
            // The amount floats up toward the day total, which counts up to meet it.
            Text(
                "+ ${money(amount)}",
                color = OnAccent, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.graphicsLayer {
                    val t = fly.value
                    alpha = ring.value * (1f - t)
                    translationY = (1f - ring.value) * 24.dp.toPx() - t * 380.dp.toPx()
                    translationX = -t * 90.dp.toPx()
                    scaleX = 1f - t * 0.3f; scaleY = 1f - t * 0.3f
                }.clip(CircleShape).background(Accent).padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
}
