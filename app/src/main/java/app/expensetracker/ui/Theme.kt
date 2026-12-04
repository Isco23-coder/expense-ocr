package app.expensetracker.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

val BgColor = Color(0xFF111316)
val CardColor = Color(0xFF1B1E23)
val Card2Color = Color(0xFF23272D)
val ToggleColor = Color(0xFF1D2025)
val LineColor = Color(0xFF262A30)
val TextColor = Color(0xFFF2F3F5)
val MutedColor = Color(0xFFA3A9B3)
val DimColor = Color(0xFF6B717B)
val Lime = Color(0xFFC6F36B)
val Danger = Color(0xFFFF8A7A)
val Warn = Color(0xFFFFC65C)

enum class Category(val label: String, val color: Color, val icon: ImageVector) {
    FOOD("Food", Color(0xFFC6F36B), Icons.Rounded.Restaurant),
    TRANSPORT("Transport", Color(0xFF6FB3FF), Icons.Rounded.DirectionsCar),
    SHOPPING("Shopping", Color(0xFFFFB26B), Icons.Rounded.ShoppingBag),
    BILLS("Bills", Color(0xFFFF8AC8), Icons.Rounded.Receipt),
    HEALTH("Health", Color(0xFF6FE3CF), Icons.Rounded.LocalHospital),
    FUN("Fun", Color(0xFFB9A2FF), Icons.Rounded.SportsEsports),
    OTHER("Other", Color(0xFFA3A9B3), Icons.Rounded.MoreHoriz);

    companion object {
        fun of(key: String): Category = entries.firstOrNull { it.name == key } ?: OTHER
    }
}

@Composable
fun ExpenseTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Lime,
            onPrimary = BgColor,
            secondary = Lime,
            onSecondary = BgColor,
            background = BgColor,
            onBackground = TextColor,
            surface = CardColor,
            onSurface = TextColor,
            surfaceVariant = Card2Color,
            onSurfaceVariant = MutedColor,
            surfaceContainer = CardColor,
            surfaceContainerHigh = Card2Color,
            surfaceContainerHighest = Card2Color,
            surfaceContainerLow = CardColor,
            outline = DimColor,
            outlineVariant = LineColor,
            error = Danger,
        ),
        content = content,
    )
}
