package app.expensetracker.ui

import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.expensetracker.model.Currency

private fun Currency.sample(): String = if (this == Currency.MMK) money(4_500_000, this) else money(125_000, this)

private val Currency.fullName: String get() = if (this == Currency.MMK) "Myanmar Kyat" else "Thai Baht"

/** First launch: two halves in the two wallet colours; tap one. */
@Composable
fun WalletSetup(onPick: (Currency) -> Unit) {
    Column(Modifier.fillMaxSize().background(BgColor)) {
        Currency.entries.forEachIndexed { i, c ->
            Box(
                Modifier.weight(1f).fillMaxWidth().background(c.accent).bouncyClick(onClick = { onPick(c) })
                    .semantics { contentDescription = "Start a wallet in ${c.fullName}" }
                    .then(if (i == 0) Modifier.statusBarsPadding() else Modifier.navigationBarsPadding())
                    .padding(24.dp),
            ) {
                MonoLabel("${c.country} · ${c.code}", Modifier.align(Alignment.TopStart), color = OnAccent)
                MonoLabel("Tap to start", Modifier.align(Alignment.TopEnd), color = OnAccent)
                Column(Modifier.align(Alignment.BottomStart)) {
                    FitText(
                        buildAnnotatedString { append(c.label) }, maxSize = 96f, modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(6.dp))
                    MonoLabel("Starts at ${c.sample()}", size = 11, color = OnAccent)
                }
            }
            if (i == 0) Rule()
        }
    }
}

/** The wallet in use, in the top bar; opens the switcher. */
@Composable
fun ProfileChip(c: Currency, onClick: () -> Unit) {
    Row(
        Modifier.heightIn(min = 44.dp).clip(CircleShape).background(c.accent).bouncyClick(onClick = onClick).padding(start = 14.dp, end = 6.dp)
            .semantics { contentDescription = "Wallet ${c.label}. Switch wallet" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(c.symbol, color = OnAccent, fontFamily = Display, fontSize = 15.sp)
        Spacer(Modifier.width(6.dp))
        Text(c.label, color = OnAccent, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = OnAccent, modifier = Modifier.size(20.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileSheet(current: Currency, totals: Map<Currency, Long>, onPick: (Currency) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = BgColor,
        shape = RectangleShape,
        dragHandle = null,
    ) {
        ProfileList(current, totals) { onPick(it); onDismiss() }
    }
}

@Composable
fun ProfileList(current: Currency, totals: Map<Currency, Long>, onPick: (Currency) -> Unit) {
    Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
        Rule()
        MonoLabel("Wallets", Modifier.padding(horizontal = 20.dp, vertical = 16.dp))
        Currency.entries.forEach { c ->
            val on = c == current
            val fg = if (on) OnAccent else Ink
            Rule()
            Row(
                Modifier.fillMaxWidth().background(if (on) (c.accent) else BgColor).bouncyClick { onPick(c) }
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(Modifier.weight(1f)) {
                    MonoLabel(if (on) "Active · ${c.country}" else c.country, size = 10, color = fg)
                    Spacer(Modifier.height(4.dp))
                    Text("${c.symbol} ${c.label}", color = fg, fontFamily = Display, fontSize = 34.sp, letterSpacing = (-1).sp)
                }
                Column(horizontalAlignment = Alignment.End) {
                    MonoLabel("This month", size = 10, color = fg)
                    Text(numberText(money(totals[c] ?: 0L, c)), color = fg, fontFamily = Display, fontSize = 18.sp, maxLines = 1, softWrap = false)
                }
            }
        }
        Rule()
        Text(
            "Separate records. Nothing is converted.", color = MutedColor, fontSize = 13.sp,
            modifier = Modifier.fillMaxWidth().padding(20.dp),
        )
    }
}
