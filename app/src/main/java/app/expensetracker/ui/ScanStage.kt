package app.expensetracker.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.expensetracker.model.Category
import coil.compose.AsyncImage
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.delay

private val StageBg = Brush.radialGradient(listOf(Color(0xFF1C2C4D), Color(0xFF0B1322)))
private val StageText = Color(0xFFE8EDF5)
private val Unsure = Color(0xFFFFB547)

/**
 * The moment a slip is read: the picture fills the screen, a scan line sweeps down it, and what was found
 * pops out as chips. Then the form slides in. Tap anywhere to skip ahead.
 */
@Composable
fun ScanStage(imagePath: String, amountSatang: Long?, category: Category?, date: LocalDate?, onDone: () -> Unit) {
    val scan = remember { Animatable(0f) }
    var shown by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        scan.animateTo(1f, tween(900, easing = LinearEasing))
        shown = 1; delay(200)
        shown = 2; delay(200)
        shown = 3; delay(700)
        onDone()
    }
    Dialog(onDismissRequest = onDone, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        ScanStageBody(imagePath, amountSatang, category, date, scan.value, shown, onDone)
    }
}

@Composable
internal fun ScanStageBody(imagePath: String, amountSatang: Long?, category: Category?, date: LocalDate?, scanValue: Float, shown: Int, onTap: () -> Unit) {
        Column(
            Modifier.fillMaxSize().background(StageBg)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onTap)
                .padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(64.dp))
            Text(
                if (shown == 0) "Reading the slip" else if (amountSatang != null) "Found it" else "Check this one",
                color = StageText, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.clip(CircleShape).background(Color(0xFF1A2640)).padding(horizontal = 14.dp, vertical = 7.dp),
            )
            Spacer(Modifier.height(20.dp))
            Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFF0B1322))) {
                AsyncImage(File(imagePath), contentDescription = "Slip", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                Canvas(Modifier.fillMaxSize()) {
                    if (scanValue < 1f) {
                        val y = size.height * scanValue
                        drawRect(
                            Brush.verticalGradient(listOf(Color.Transparent, Accent.copy(alpha = 0.35f)), startY = y - 90.dp.toPx(), endY = y),
                            topLeft = Offset(0f, y - 90.dp.toPx()), size = androidx.compose.ui.geometry.Size(size.width, 90.dp.toPx()),
                        )
                        drawRect(Accent, topLeft = Offset(0f, y - 1.5.dp.toPx()), size = androidx.compose.ui.geometry.Size(size.width, 3.dp.toPx()))
                    }
                }
            }
            Spacer(Modifier.height(22.dp))
            Row(Modifier.fillMaxWidth().height(56.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                Pop(shown >= 1) {
                    Chip(amountSatang?.let { money(it) } ?: "No amount found", if (amountSatang != null) Accent else Unsure, Ink = OnAccent, big = true)
                }
                Pop(shown >= 2 && category != null) { Chip(category?.label ?: "", category?.color ?: Accent, Ink = OnAccent) }
                Pop(shown >= 3 && date != null) { Chip(date?.shortLabel() ?: "", Color(0xFF1A2640), Ink = StageText) }
            }
            Spacer(Modifier.height(40.dp))
        }
}

@Composable
private fun Pop(visible: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(visible, enter = scaleIn(spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium)) + fadeIn(tween(120))) { content() }
}

@Composable
private fun Chip(text: String, bg: Color, Ink: Color, big: Boolean = false) {
    Text(
        text, color = Ink, fontSize = if (big) 20.sp else 15.sp, fontWeight = FontWeight.Bold, maxLines = 1,
        modifier = Modifier.clip(CircleShape).background(bg).padding(horizontal = if (big) 18.dp else 14.dp, vertical = if (big) 11.dp else 9.dp),
    )
}
