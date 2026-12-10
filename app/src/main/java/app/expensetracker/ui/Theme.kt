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
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import app.expensetracker.R
import app.expensetracker.model.Category
import app.expensetracker.model.Currency

/** One look of the app. Harbor is pale on top with a navy panel; the others are dark all the way. */
class AppTheme(
    val id: String, val label: String, val dark: Boolean,
    val bg: Color, val card: Color, val card2: Color, val toggle: Color, val line: Color,
    val text: Color, val muted: Color, val dim: Color,
    val deck: Color, val deckChip: Color, val deckLine: Color, val onDeck: Color, val onDeckMuted: Color,
    /** Highlight colour; null means "the wallet's colour" (lime for Baht, amber for Kyat). */
    val accent: Color?, val onAccent: Color,
    val danger: Color, val warn: Color, val good: Color,
)

val HarborTheme = AppTheme(
    "harbor", "Harbor", false,
    bg = Color(0xFFDDE3EA), card = Color(0xFFEEF2F6), card2 = Color(0xFFC9D2DD), toggle = Color(0xFFC8D0DB), line = Color(0xFFB4BFCC),
    text = Color(0xFF101A2B), muted = Color(0xFF4C5A72), dim = Color(0xFF66758D),
    deck = Color(0xFF101A2B), deckChip = Color(0xFF1A2640), deckLine = Color(0xFF223052), onDeck = Color(0xFFE8EDF5), onDeckMuted = Color(0xFF8FA0BD),
    accent = null, onAccent = Color(0xFF101A2B),
    danger = Color(0xFFB3261E), warn = Color(0xFF8A4B00), good = Color(0xFF0B6B58),
)
val NavyTheme = AppTheme(
    "navy", "Deep navy", true,
    bg = Color(0xFF0A1424), card = Color(0xFF122038), card2 = Color(0xFF1C2E4D), toggle = Color(0xFF16253E), line = Color(0xFF243A5E),
    text = Color(0xFFEAF0FA), muted = Color(0xFF8DA1C0), dim = Color(0xFF6A7FA0),
    deck = Color(0xFF122038), deckChip = Color(0xFF1C2E4D), deckLine = Color(0xFF243A5E), onDeck = Color(0xFFEAF0FA), onDeckMuted = Color(0xFF8DA1C0),
    accent = Color(0xFF5CC8FF), onAccent = Color(0xFF06121F),
    danger = Color(0xFFFF8A80), warn = Color(0xFFFFB547), good = Color(0xFF6FD6C4),
)
val PineTheme = AppTheme(
    "pine", "Pine", true,
    bg = Color(0xFF0A1F17), card = Color(0xFF112E22), card2 = Color(0xFF1B4332), toggle = Color(0xFF153627), line = Color(0xFF24503C),
    text = Color(0xFFE6F4EC), muted = Color(0xFF85AE97), dim = Color(0xFF668E78),
    deck = Color(0xFF112E22), deckChip = Color(0xFF1B4332), deckLine = Color(0xFF24503C), onDeck = Color(0xFFE6F4EC), onDeckMuted = Color(0xFF85AE97),
    accent = Color(0xFF7CE0A3), onAccent = Color(0xFF05140D),
    danger = Color(0xFFFF8A80), warn = Color(0xFFFFB547), good = Color(0xFF7CE0A3),
)
val AllThemes = listOf(HarborTheme, NavyTheme, PineTheme)

/** The theme on screen. Every colour below reads it, so changing it repaints the app. */
object Palette {
    var current by mutableStateOf(HarborTheme)
        private set

    fun load(context: Context) {
        val id = context.getSharedPreferences("app", Context.MODE_PRIVATE).getString("theme", null)
        current = AllThemes.firstOrNull { it.id == id } ?: HarborTheme
    }

    /** Switches without saving; used by previews and tests. */
    fun use(theme: AppTheme) { current = theme }

    fun set(context: Context, theme: AppTheme) {
        current = theme
        context.getSharedPreferences("app", Context.MODE_PRIVATE).edit().putString("theme", theme.id).apply()
    }
}

val Ink: Color get() = Palette.current.text
val BgColor: Color get() = Palette.current.bg
val CardColor: Color get() = Palette.current.card
val Card2Color: Color get() = Palette.current.card2
val ToggleColor: Color get() = Palette.current.toggle
val LineColor: Color get() = Palette.current.line
val TextColor: Color get() = Palette.current.text
val MutedColor: Color get() = Palette.current.muted
val DimColor: Color get() = Palette.current.dim
val Deck: Color get() = Palette.current.deck
val DeckChip: Color get() = Palette.current.deckChip
val DeckLine: Color get() = Palette.current.deckLine
val OnDeck: Color get() = Palette.current.onDeck
val OnDeckMuted: Color get() = Palette.current.onDeckMuted
/** Text and icons that sit on the highlight colour. */
val OnAccent: Color get() = Palette.current.onAccent
val Lime = Color(0xFFC6F36B)
val Amber = Color(0xFFFFB547)
/** The wallet's colour: lime for Baht, amber for Kyat. Everything that was lime follows it. */
val Accent: Color get() = Palette.current.accent ?: Money.currency.accent
val Currency.accent: Color get() = if (this == Currency.MMK) Amber else Lime
val Danger: Color get() = Palette.current.danger
val Warn: Color get() = Palette.current.warn
val Good: Color get() = Palette.current.good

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
        colorScheme = (if (Palette.current.dark) darkColorScheme() else lightColorScheme()).copy(
            primary = Accent,
            onPrimary = OnAccent,
            secondary = Accent,
            onSecondary = OnAccent,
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
