package app.expensetracker.ui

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

/** Dark ink that reads on a wallet's colour. */
private val Currency.ink: Color get() = if (this == Currency.MMK) Color(0xFF2B1A04) else Color(0xFF1E2A08)

private fun Currency.sample(): String = if (this == Currency.MMK) money(4_500_000, this) else money(125_000, this)

/** First launch: two wallets to choose from, each in its own colour. */
@Composable
fun WalletSetup(onPick: (Currency) -> Unit) {
    Column(
        Modifier.fillMaxSize().background(BgColor).statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 28.dp),
    ) {
        Text("SLIPSNAP", color = MutedColor, fontSize = 11.sp, letterSpacing = 1.8.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(14.dp))
        Text("Pick your first wallet", color = TextColor, fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp, lineHeight = 34.sp)
        Spacer(Modifier.height(8.dp))
        Text(
            "Each wallet is its own book, with its own expenses and no conversion between them.",
            color = MutedColor, fontSize = 14.sp, lineHeight = 20.sp,
        )
        Spacer(Modifier.height(28.dp))
        Currency.entries.forEach { c ->
            WalletCard(c, onClick = { onPick(c) })
            Spacer(Modifier.height(16.dp))
        }
        Spacer(Modifier.weight(1f))
        Text(
            "You can open the other wallet any time from the top of the home screen.",
            color = DimColor, fontSize = 13.sp, lineHeight = 18.sp,
        )
    }
}

@Composable
private fun WalletCard(c: Currency, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(168.dp).clip(RoundedCornerShape(24.dp)).background(c.accent).bouncyClick(onClick = onClick).padding(22.dp),
    ) {
        Text("WALLET", color = c.ink.copy(alpha = 0.6f), fontSize = 11.sp, letterSpacing = 1.6.sp, fontWeight = FontWeight.SemiBold)
        Text(
            "${c.symbol} ${c.label}", color = c.ink, fontSize = 38.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp,
            modifier = Modifier.align(Alignment.CenterStart),
        )
        Text(
            "${c.code} · ${c.country}", color = c.ink.copy(alpha = 0.75f), fontSize = 14.sp, fontFamily = NumFont,
            modifier = Modifier.align(Alignment.BottomStart),
        )
        Text(
            c.sample(), color = c.ink.copy(alpha = 0.55f), fontSize = 14.sp, fontFamily = NumFont,
            modifier = Modifier.align(Alignment.BottomEnd),
        )
    }
}

/** Round badge with the currency symbol, in the wallet's colour. */
@Composable
private fun Badge(c: Currency, size: Int, on: Boolean = true) {
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(if (on) c.accent else Card2Color),
        contentAlignment = Alignment.Center,
    ) {
        Text(c.symbol, color = if (on) BgColor else MutedColor, fontSize = (size * 0.46f).sp, fontWeight = FontWeight.ExtraBold)
    }
}

/** The small pill above the header that shows the wallet in use and opens the switcher. */
@Composable
fun ProfileChip(c: Currency, onClick: () -> Unit) {
    Row(
        Modifier.clip(CircleShape).background(CardColor).border(1.dp, LineColor, CircleShape).bouncyClick(onClick = onClick)
            .padding(start = 5.dp, end = 10.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Badge(c, 24)
        Spacer(Modifier.width(8.dp))
        Text(c.label, color = TextColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Switch wallet", tint = MutedColor, modifier = Modifier.size(18.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileSheet(current: Currency, totals: Map<Currency, Long>, onPick: (Currency) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = CardColor,
    ) {
        ProfileList(current, totals) { onPick(it); onDismiss() }
    }
}

@Composable
fun ProfileList(current: Currency, totals: Map<Currency, Long>, onPick: (Currency) -> Unit) {
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Currency.entries.forEach { c ->
            val on = c == current
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .background(if (on) c.accent.copy(alpha = 0.10f) else Color.Transparent)
                    .border(if (on) BorderStroke(1.5.dp, c.accent) else BorderStroke(1.5.dp, Color.Transparent), RoundedCornerShape(16.dp))
                    .bouncyClick { onPick(c) }.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Badge(c, 46, on)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Thai Baht".takeIf { c == Currency.THB } ?: "Myanmar Kyat", color = TextColor, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text("${c.code} · this month", color = MutedColor, fontSize = 12.5.sp)
                }
                Text(money(totals[c] ?: 0L, c), color = TextColor, fontSize = 15.sp, fontFamily = NumFont, fontWeight = FontWeight.Medium, maxLines = 1)
            }
        }
        Text(
            "Separate records. Nothing is converted.", color = DimColor, fontSize = 12.5.sp,
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}
