package app.expensetracker.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.expensetracker.importer.Draft
import app.expensetracker.model.Category
import coil.compose.AsyncImage
import java.io.File
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private val DeckBg = Brush.radialGradient(listOf(Color(0xFF1C2C4D), Color(0xFF0B1322)))
private val DeckText = Color(0xFFE8EDF5)
private val DeckMuted = Color(0xFF8FA0BD)
private val DeckButton = Color(0xFF1A2640)

internal fun Draft.cardAmount(): Long? = prefill?.amountSatang ?: scanned?.amountSatang
internal fun Draft.cardCategory(): Category = prefill?.category ?: scanned?.category ?: Category.FOOD
internal fun Draft.cardDate(): LocalDate = prefill?.date ?: scanned?.date ?: LocalDate.now()

/**
 * Sorting a batch of slips: one card at a time. Right keeps it, left skips it, up lets you fix the category.
 * The buttons underneath do the same, for anyone who would rather tap.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun SwipeDeckBody(
    top: Draft?, remaining: Int, total: Int, kept: Int, skipped: Int, canUndo: Boolean,
    onKeep: (Long, Category, LocalDate) -> Unit, onSkip: () -> Unit, onUndo: () -> Unit, onEdit: () -> Unit, onClose: () -> Unit,
) {
    run {
        Column(Modifier.fillMaxSize().background(DeckBg).padding(horizontal = 22.dp)) {
            Spacer(Modifier.height(48.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (top != null) "${total - remaining + 1} of $total" else "All sorted",
                    color = DeckText, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.clip(CircleShape).background(DeckButton).padding(horizontal = 14.dp, vertical = 7.dp),
                )
                Spacer(Modifier.weight(1f))
                Box(Modifier.size(44.dp).clip(CircleShape).bouncyClick(onClick = onClose), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = DeckText, modifier = Modifier.size(24.dp))
                }
            }
            if (top == null) {
                Column(Modifier.weight(1f).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Box(Modifier.size(84.dp).clip(CircleShape).background(Accent), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Check, contentDescription = null, tint = OnAccent, modifier = Modifier.size(46.dp))
                    }
                    Spacer(Modifier.height(18.dp))
                    Text("Added $kept", color = DeckText, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                    if (skipped > 0) Text("Skipped $skipped", color = DeckMuted, fontSize = 16.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 34.dp)) {
                    if (canUndo) DeckButton("Undo last", Modifier.weight(1f), primary = false, onClick = onUndo)
                    DeckButton("Done", Modifier.weight(1f), primary = true, onClick = onClose)
                }
            } else {
                var pickCategory by remember(top.id) { mutableStateOf(false) }
                val amount = top.cardAmount()
                val category = top.cardCategory()
                Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 18.dp)) {
                    if (remaining > 2) Box(Modifier.align(Alignment.TopCenter).padding(top = 16.dp).fillMaxWidth(0.84f).fillMaxHeight(0.94f).clip(RoundedCornerShape(26.dp)).background(Color(0x33C9D2DD)))
                    if (remaining > 1) Box(Modifier.align(Alignment.TopCenter).padding(top = 8.dp).fillMaxWidth(0.92f).fillMaxHeight(0.96f).clip(RoundedCornerShape(26.dp)).background(Color(0x66C9D2DD)))
                    DeckCard(
                        top, amount, category, pickCategory,
                        onKeep = { onKeep(it ?: return@DeckCard, category, top.cardDate()) },
                        onSkip = onSkip, onPickCategory = { pickCategory = true }, onEdit = onEdit,
                        modifier = Modifier.fillMaxSize().padding(top = 24.dp),
                    )
                }
                AnimatedVisibility(pickCategory) {
                    Column {
                        Text("Change the category", color = DeckMuted, fontSize = 13.sp)
                        Spacer(Modifier.height(8.dp))
                        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Category.entries.forEach { c ->
                                Text(
                                    c.label, color = OnAccent, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                                    modifier = Modifier.clip(CircleShape).background(c.color)
                                        .bouncyClick { amount?.let { onKeep(it, c, top.cardDate()); pickCategory = false } }
                                        .padding(horizontal = 16.dp, vertical = 11.dp),
                                )
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 30.dp)) {
                    DeckButton("Skip", Modifier.weight(1f), primary = false, onClick = onSkip)
                    DeckButton("Category", Modifier.weight(1f), primary = false, onClick = { pickCategory = !pickCategory })
                    DeckButton("Keep", Modifier.weight(1f), primary = true, enabled = amount != null) { amount?.let { onKeep(it, category, top.cardDate()) } }
                }
                if (canUndo) Text(
                    "Undo last", color = DeckMuted, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 22.dp).clip(CircleShape).bouncyClick(onClick = onUndo).padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun DeckButton(text: String, modifier: Modifier, primary: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier.heightIn(min = 54.dp).clip(RoundedCornerShape(18.dp))
            .background(if (!enabled) DeckButton.copy(alpha = 0.5f) else if (primary) Accent else DeckButton)
            .bouncyClick(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = if (primary && enabled) OnAccent else DeckText, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
}

@Composable
private fun DeckCard(
    d: Draft, amount: Long?, category: Category, picking: Boolean,
    onKeep: (Long?) -> Unit, onSkip: () -> Unit, onPickCategory: () -> Unit, onEdit: () -> Unit, modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val limit = with(density) { 110.dp.toPx() }
    val ox = remember(d.id) { Animatable(0f) }
    val oy = remember(d.id) { Animatable(0f) }
    BoxWithConstraints(modifier) {
        val away = with(density) { maxWidth.toPx() * 1.4f }
        Column(
            Modifier.fillMaxSize()
                .offset { IntOffset(ox.value.roundToInt(), oy.value.roundToInt()) }
                .graphicsLayer { rotationZ = ox.value / 40f }
                .clip(RoundedCornerShape(26.dp)).background(CardColor)
                .pointerInput(d.id, amount) {
                    detectDragGestures(
                        onDragEnd = {
                            scope.launch {
                                val x = ox.value; val y = oy.value
                                when {
                                    x > limit && amount != null -> { ox.animateTo(away, tween(180)); onKeep(amount) }
                                    x < -limit -> { ox.animateTo(-away, tween(180)); onSkip() }
                                    y < -limit && abs(y) > abs(x) -> { onPickCategory(); launch { oy.animateTo(0f, spring(0.6f)) }; ox.animateTo(0f, spring(0.6f)) }
                                    else -> { launch { oy.animateTo(0f, spring(0.55f, Spring.StiffnessMedium)) }; ox.animateTo(0f, spring(0.55f, Spring.StiffnessMedium)) }
                                }
                            }
                        },
                        onDrag = { change, drag -> change.consume(); scope.launch { ox.snapTo(ox.value + drag.x); oy.snapTo(oy.value + drag.y) } },
                    )
                }
                .semantics { contentDescription = "Slip, ${amount?.let { money(it) } ?: "no amount found"}. Swipe right to keep, left to skip." },
        ) {
            Box(Modifier.weight(1f).fillMaxWidth().background(Card2Color)) {
                AsyncImage(File(d.imagePath ?: ""), contentDescription = null, contentScale = ContentScale.Crop, alignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize())
                val keepA = (ox.value / limit).coerceIn(0f, 1f)
                val skipA = (-ox.value / limit).coerceIn(0f, 1f)
                if (keepA > 0.05f) Stamp("KEEP", Good, keepA, Modifier.align(Alignment.TopStart).padding(18.dp))
                if (skipA > 0.05f) Stamp("SKIP", Danger, skipA, Modifier.align(Alignment.TopEnd).padding(18.dp))
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp)) {
                if (amount != null) Text(numberText(money(amount)), color = TextColor, fontSize = 34.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                else {
                    Text("No amount found", color = Warn, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "Type it in", color = TextColor, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 8.dp).clip(CircleShape).background(Accent).bouncyClick(onClick = onEdit).padding(horizontal = 16.dp, vertical = 9.dp),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(11.dp).clip(CircleShape).background(category.color))
                    Spacer(Modifier.width(8.dp))
                    Text("${category.label}, ${d.cardDate().shortLabel()}", color = MutedColor, fontSize = 15.sp)
                }
            }
        }
    }
}

@Composable
private fun Stamp(text: String, color: Color, alpha: Float, modifier: Modifier) {
    Text(
        text, color = color, fontSize = 22.sp, fontWeight = FontWeight.Bold,
        modifier = modifier.graphicsLayer { this.alpha = alpha; rotationZ = if (text == "KEEP") -10f else 10f }
            .clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.85f)).padding(horizontal = 12.dp, vertical = 4.dp),
    )
}

@Composable
fun SwipeDeck(
    top: Draft?, remaining: Int, total: Int, kept: Int, skipped: Int, canUndo: Boolean,
    onKeep: (Long, Category, LocalDate) -> Unit, onSkip: () -> Unit, onUndo: () -> Unit, onEdit: () -> Unit, onClose: () -> Unit,
) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        SwipeDeckBody(top, remaining, total, kept, skipped, canUndo, onKeep, onSkip, onUndo, onEdit, onClose)
    }
}
