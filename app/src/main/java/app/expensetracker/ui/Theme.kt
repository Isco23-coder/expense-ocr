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
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import app.expensetracker.R
import app.expensetracker.model.Category
import app.expensetracker.model.Currency

val BgColor = Color(0xFF0E1013)
val CardColor = Color(0xFF171A1E)
val Card2Color = Color(0xFF20242A)
val ToggleColor = Color(0xFF171A1E)
val LineColor = Color(0xFF22262C)
val TextColor = Color(0xFFF2F3F5)
val MutedColor = Color(0xFFA3A9B3)
val DimColor = Color(0xFF8A909A)
val Lime = Color(0xFFC6F36B)
val Amber = Color(0xFFFFB547)
/** The wallet's colour: lime for Baht, amber for Kyat. Everything that was lime follows it. */
val Accent: Color get() = Money.currency.accent
val Currency.accent: Color get() = if (this == Currency.MMK) Amber else Lime
val Danger = Color(0xFFFF8A7A)
val Warn = Color(0xFFFFC65C)
val Good = Color(0xFF6FD6C4)

/** Digits and ฿ amounts: fixed-width figures so columns of money line up. */
val NumFont = FontFamily(
    Font(R.font.geist_mono_medium, FontWeight.Normal),
    Font(R.font.geist_mono_medium, FontWeight.Medium),
    Font(R.font.geist_mono_semibold, FontWeight.SemiBold),
    Font(R.font.geist_mono_semibold, FontWeight.Bold),
)

val Category.color: Color
    get() = when (this) {
        Category.FOOD -> Color(0xFFE9C46A)
        Category.TRANSPORT -> Color(0xFF7DB4FF)
        Category.SHOPPING -> Color(0xFFF08F6B)
        Category.BILLS -> Color(0xFFEC8DB8)
        Category.HEALTH -> Color(0xFF6FD6C4)
        Category.FUN -> Color(0xFFB7A4FF)
        Category.OTHER -> Color(0xFFA3A9B3)
    }

val Category.icon: ImageVector
    get() = when (this) {
        Category.FOOD -> Icons.Rounded.Restaurant
        Category.TRANSPORT -> Icons.Rounded.DirectionsCar
        Category.SHOPPING -> Icons.Rounded.ShoppingBag
        Category.BILLS -> Icons.Rounded.Receipt
        Category.HEALTH -> Icons.Rounded.LocalHospital
        Category.FUN -> Icons.Rounded.SportsEsports
        Category.OTHER -> Icons.Rounded.MoreHoriz
    }

@Composable
fun ExpenseTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent,
            onPrimary = BgColor,
            secondary = Accent,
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
