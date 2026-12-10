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
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import app.expensetracker.R
import app.expensetracker.model.Category
import app.expensetracker.model.Currency

/** Thumb zone: a pale hero on top for reading, a navy deck below for touching. */
val Ink = Color(0xFF101A2B)
val BgColor = Color(0xFFDDE3EA)
val CardColor = Color(0xFFEEF2F6)
val Card2Color = Color(0xFFC9D2DD)
val ToggleColor = Color(0xFFC8D0DB)
val LineColor = Color(0xFFB4BFCC)
val TextColor = Ink
val MutedColor = Color(0xFF4C5A72)
val DimColor = Color(0xFF66758D)
val Deck = Color(0xFF101A2B)
val DeckChip = Color(0xFF1A2640)
val DeckLine = Color(0xFF223052)
val OnDeck = Color(0xFFE8EDF5)
val OnDeckMuted = Color(0xFF8FA0BD)
val Lime = Color(0xFFC6F36B)
val Amber = Color(0xFFFFB547)
/** The wallet's colour: lime for Baht, amber for Kyat. Everything that was lime follows it. */
val Accent: Color get() = Money.currency.accent
val Currency.accent: Color get() = if (this == Currency.MMK) Amber else Lime
val Danger = Color(0xFFB3261E)
val Warn = Color(0xFF8A4B00)
val Good = Color(0xFF0B6B58)

/** Lexend: wide, even letters that stay easy to read at a glance. */
val Lexend = FontFamily(
    Font(R.font.lexend_regular, FontWeight.Normal),
    Font(R.font.lexend_medium, FontWeight.Medium),
    Font(R.font.lexend_medium, FontWeight.SemiBold),
    Font(R.font.lexend_bold, FontWeight.Bold),
    Font(R.font.lexend_bold, FontWeight.ExtraBold),
)
/** Big numbers and headlines. */
val Display = FontFamily(
    Font(R.font.lexend_bold, FontWeight.Normal),
    Font(R.font.lexend_bold, FontWeight.Medium),
    Font(R.font.lexend_bold, FontWeight.Bold),
)
val LabelFont = Lexend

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

/** Every Material text style in Lexend, so fields, buttons and chips never fall back to the phone's own font. */
private val LexendTypography = Typography().let { t ->
    fun TextStyle.l() = copy(fontFamily = Lexend)
    Typography(
        displayLarge = t.displayLarge.l(), displayMedium = t.displayMedium.l(), displaySmall = t.displaySmall.l(),
        headlineLarge = t.headlineLarge.l(), headlineMedium = t.headlineMedium.l(), headlineSmall = t.headlineSmall.l(),
        titleLarge = t.titleLarge.l(), titleMedium = t.titleMedium.l(), titleSmall = t.titleSmall.l(),
        bodyLarge = t.bodyLarge.l(), bodyMedium = t.bodyMedium.l(), bodySmall = t.bodySmall.l(),
        labelLarge = t.labelLarge.l(), labelMedium = t.labelMedium.l(), labelSmall = t.labelSmall.l(),
    )
}

@Composable
fun ExpenseTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        typography = LexendTypography,
        colorScheme = lightColorScheme(
            primary = Accent,
            onPrimary = Ink,
            secondary = Accent,
            onSecondary = Ink,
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
    ) {
        androidx.compose.material3.ProvideTextStyle(androidx.compose.ui.text.TextStyle(fontFamily = Lexend), content)
    }
}
