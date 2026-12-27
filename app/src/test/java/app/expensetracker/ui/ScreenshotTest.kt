package app.expensetracker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import app.expensetracker.Tab
import app.expensetracker.data.Expense
import app.expensetracker.importer.StatementItem
import app.expensetracker.model.Category
import app.expensetracker.model.Currency
import java.time.LocalDate
import java.time.YearMonth
import androidx.compose.foundation.layout.Row
import org.junit.After
import org.junit.Rule
import org.junit.Test

/**
 * Renders the main screens with sample data. Run `./gradlew recordPaparazziDebug` to refresh
 * the pictures in `app/src/test/snapshots/images`, which the README shows.
 */
class ScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_6, showSystemUi = false, maxPercentDifference = 0.1)

    private val today = LocalDate.now()

    /** The wallet is a global; put it back so the other pictures are not tinted. */
    @After fun resetWallet() { Money.currency = Currency.THB }

    private val sample: List<Expense> = buildList {
        fun add(daysAgo: Long, baht: Long, cat: Category, note: String) =
            add(Expense(id = size + 1L, amountSatang = baht * 100, category = cat.name, epochDay = today.minusDays(daysAgo).toEpochDay(), note = note))
        add(0, 25, Category.TRANSPORT, "Grab · 01:27")
        add(0, 89, Category.FOOD, "LINE MAN · 12:40")
        add(0, 145, Category.FOOD, "Café Amazon")
        add(0, 320, Category.SHOPPING, "Lotus's")
        val pattern = listOf(420L, 0L, 265L, 890L, 310L, 150L, 1280L, 540L, 0L, 230L, 615L, 380L, 95L, 760L, 0L, 410L, 330L, 1040L, 270L, 180L, 0L, 505L, 640L, 220L, 350L, 0L, 980L, 445L, 300L, 125L, 222L, 80L, 26L, 150L)
        val cats = listOf(Category.FOOD, Category.TRANSPORT, Category.SHOPPING, Category.FOOD, Category.BILLS, Category.FOOD, Category.FUN)
        pattern.forEachIndexed { i, b -> if (b > 0) add(i + 1L, b, cats[i % cats.size], "") }
    }

    @Composable
    private fun Frame(tab: Tab, title: String, content: @Composable () -> Unit) {
        // Entrance animations start finished in inspection mode (see rememberEntrance).
        CompositionLocalProvider(LocalInspectionMode provides true) { ExpenseTheme {
            Box(Modifier.fillMaxSize().background(BgColor)) {
                Column(Modifier.fillMaxSize()) {
                    Header(tab = tab, wallet = Money.currency, onWallet = {}, onTab = {}, onSettings = {})
                    Box(Modifier.weight(1f)) { content() }
                }
                Box(Modifier.align(Alignment.BottomCenter)) {
                    ActionPill(busy = false, onScreenshot = {}, onCamera = {}, onManual = {})
                }
            }
        } }
    }

    @Test fun day() = paparazzi.snapshot {
        Frame(Tab.DAY, YearMonth.from(today).title()) {
            DayScreen(all = sample, date = today, onSelectDate = {}, onOpenMonth = {}, onOpen = {}, onDelete = {})
        }
    }

    @Test fun month() = paparazzi.snapshot {
        val month = YearMonth.from(today.minusMonths(1))
        Frame(Tab.MONTH, month.title()) {
            MonthScreen(all = sample, month = month, onShift = {}, onOpenDay = {}, onOpen = {}, onDelete = {})
        }
    }

    @Test fun transactionList() = paparazzi.snapshot {
        val d = today
        val y = today.minusDays(1)
        fun item(key: Int, date: LocalDate, time: String, name: String, baht: Long, cat: Category, saved: Boolean = false) =
            StatementItem(key, date, time, name, baht * 100, cat, saved)
        val items = listOf(
            item(0, d, "01:27", "Grab", 25, Category.TRANSPORT, saved = true),
            item(1, d, "00:40", "Transfer to NARIN P***", 105, Category.OTHER),
            item(2, y, "22:52", "7-ELEVEN", 222, Category.FOOD),
            item(3, y, "22:46", "Transfer to Mr. Anan K***", 80, Category.OTHER),
            item(4, y, "22:32", "Grab", 26, Category.TRANSPORT),
            item(5, y, "17:11", "Grab", 150, Category.TRANSPORT),
            item(6, y, "11:19", "LINE MAN", 89, Category.FOOD),
        )
        Frame(Tab.DAY, YearMonth.from(today).title()) {
            DayScreen(all = sample, date = today, onSelectDate = {}, onOpenMonth = {}, onOpen = {}, onDelete = {})
        }
        // The review sheet over the dimmed home screen, as it appears after sharing a list.
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.BottomCenter) {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                        .background(CardColor).padding(top = 22.dp)
                ) {
                    StatementReview(items, onAdd = { _, _ -> })
                }
            }
        }
    }

    // ---- wallets ----

    private val kyat: List<Expense> = sample.map {
        // Kyat amounts run about a thousand times bigger than baht ones.
        it.copy(amountSatang = it.amountSatang * 40, profile = "MMK", note = it.note.replace("Café Amazon", "Tea shop").replace("Lotus's", "City Mart"))
    }

    @Test fun walletSetup() = paparazzi.snapshot {
        CompositionLocalProvider(LocalInspectionMode provides true) { ExpenseTheme { WalletSetup(onPick = {}) } }
    }

    @Test fun walletSwitcher() = paparazzi.snapshot {
        Frame(Tab.DAY, YearMonth.from(today).title()) {
            DayScreen(all = sample, date = today, onSelectDate = {}, onOpenMonth = {}, onOpen = {}, onDelete = {})
        }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.BottomCenter) {
            CompositionLocalProvider(LocalInspectionMode provides true) { ExpenseTheme {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(CardColor).padding(top = 22.dp)
                ) {
                    ProfileList(Currency.THB, mapOf(Currency.THB to 1_243_000L, Currency.MMK to 48_600_000L), onPick = {})
                }
            } }
        }
    }

    @Test fun dayKyat() = paparazzi.snapshot {
        Money.currency = Currency.MMK
        Frame(Tab.DAY, YearMonth.from(today).title()) {
            DayScreen(all = kyat, date = today, onSelectDate = {}, onOpenMonth = {}, onOpen = {}, onDelete = {})
        }
    }

    @Test fun monthKyat() = paparazzi.snapshot {
        Money.currency = Currency.MMK
        val month = YearMonth.from(today.minusMonths(1))
        Frame(Tab.MONTH, month.title()) {
            MonthScreen(all = kyat, month = month, onShift = {}, onOpenDay = {}, onOpen = {}, onDelete = {})
        }
    }

    @Test fun banners() = paparazzi.snapshot {
        val r = app.expensetracker.update.Updater.Release(23, "1.9.2", "", "", 1L, listOf("Fixed the download bar"))
        CompositionLocalProvider(LocalInspectionMode provides true) { ExpenseTheme {
            Column(Modifier.fillMaxSize().background(BgColor).padding(top = 40.dp)) {
                UpdateBanner(app.expensetracker.update.UpdateState.Available(r), { 0f }, {}, {}, {})
                UpdateBanner(app.expensetracker.update.UpdateState.Downloading(r), { 0.42f }, {}, {}, {})
                UpdateBanner(app.expensetracker.update.UpdateState.Ready(r, java.io.File("x")), { 1f }, {}, {}, {})
                PendingBanner(listOf(app.expensetracker.data.Pending(sourceKey = "a", app = "K PLUS", amountSatang = 12000, epochDay = 0, merchant = "7-Eleven", category = null, text = "", postedAt = 0)), {})
            }
        } }
    }

    @Composable private fun themed(t: AppTheme, block: @Composable () -> Unit) {
        androidx.compose.runtime.DisposableEffect(t) { Palette.use(t); onDispose { Palette.use(HarborTheme) } }
        Palette.use(t)
        block()
    }

    @Test fun dayNavy() = paparazzi.snapshot {
        themed(NavyTheme) { Frame(Tab.DAY, "") { DayScreen(all = sample, date = today, onSelectDate = {}, onOpenMonth = {}, onOpen = {}, onDelete = {}) } }
    }
    @Test fun monthPine() = paparazzi.snapshot {
        themed(PineTheme) {
            val month = YearMonth.from(today.minusMonths(1))
            Frame(Tab.MONTH, "") { MonthScreen(all = sample, month = month, onShift = {}, onOpenDay = {}, onOpen = {}, onDelete = {}) }
        }
    }
    @Test fun walletSwitcherPine() = paparazzi.snapshot {
        themed(PineTheme) {
            Frame(Tab.DAY, YearMonth.from(today).title()) {
                DayScreen(all = sample, date = today, onSelectDate = {}, onOpenMonth = {}, onOpen = {}, onDelete = {})
            }
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.BottomCenter) {
                CompositionLocalProvider(LocalInspectionMode provides true) { ExpenseTheme {
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(CardColor).padding(top = 22.dp)
                    ) {
                        ProfileList(Currency.THB, mapOf(Currency.THB to 1_243_000L, Currency.MMK to 48_600_000L), onPick = {})
                    }
                } }
            }
        }
    }

    @Test fun dayCardOpen() = paparazzi.snapshot {
        CompositionLocalProvider(LocalInspectionMode provides true) { ExpenseTheme {
            Box(Modifier.fillMaxSize().background(BgColor).padding(16.dp)) {
                Box(Modifier.fillMaxWidth().height(430.dp).clip(RoundedCornerShape(22.dp)).background(CardColor)) {
                    DayCardBody(today, sample.filter { it.epochDay == today.toEpochDay() }, 1f, {}, {}, {})
                }
            }
        } }
    }

    @Test fun bannersNavy() = paparazzi.snapshot {
        themed(NavyTheme) {
            val r = app.expensetracker.update.Updater.Release(23, "1.9.2", "", "", 1L, listOf("Fixed the download bar"))
            CompositionLocalProvider(LocalInspectionMode provides true) { ExpenseTheme {
                Column(Modifier.fillMaxSize().background(BgColor).padding(top = 40.dp)) {
                    UpdateBanner(app.expensetracker.update.UpdateState.Downloading(r), { 0.42f }, {}, {}, {})
                    PendingBanner(listOf(app.expensetracker.data.Pending(sourceKey = "a", app = "K PLUS", amountSatang = 12000, epochDay = 0, merchant = "7-Eleven", category = null, text = "", postedAt = 0)), {})
                }
            } }
        }
    }

    @Test fun scanStage() = paparazzi.snapshot {
        CompositionLocalProvider(LocalInspectionMode provides true) { ExpenseTheme {
            ScanStageBody("/none.png", 32000L, Category.SHOPPING, today, emptyList(), 1f, 3, 1f, {})
        } }
    }

    @Test fun scanStageBoxes() = paparazzi.snapshot {
        val marks = listOf(
            app.expensetracker.ocr.ReceiptReader.Mark(app.expensetracker.ocr.ReceiptReader.MarkKind.AMOUNT, 200, 700, 800, 860, 1000, 1600),
            app.expensetracker.ocr.ReceiptReader.Mark(app.expensetracker.ocr.ReceiptReader.MarkKind.CATEGORY, 100, 300, 600, 360, 1000, 1600),
            app.expensetracker.ocr.ReceiptReader.Mark(app.expensetracker.ocr.ReceiptReader.MarkKind.DATE, 100, 400, 700, 460, 1000, 1600),
        )
        CompositionLocalProvider(LocalInspectionMode provides true) { ExpenseTheme {
            ScanStageBody("/none.png", 32000L, Category.SHOPPING, today, marks, 1f, 3, 0.45f, {})
        } }
    }

    @Test fun blobReading() = paparazzi.snapshot {
        CompositionLocalProvider(LocalInspectionMode provides true) { ExpenseTheme {
            BlobStageBody(null, 1f, 120f, 0f, 0f, 0f, 1.03f) {}
        } }
    }

    @Test fun blobCard() = paparazzi.snapshot {
        CompositionLocalProvider(LocalInspectionMode provides true) { ExpenseTheme {
            BlobStageBody(BlobResult(32000L, Category.SHOPPING, today), 1f, 0f, 1f, 1f, 1f, 1f) {}
        } }
    }

    @Test fun blobCheck() = paparazzi.snapshot {
        CompositionLocalProvider(LocalInspectionMode provides true) { ExpenseTheme {
            BlobStageBody(BlobResult(32000L, Category.SHOPPING, today), 1f, 0f, 1f, 1f, 0f, 1f) {}
        } }
    }

    @Test fun swipeDeck() = paparazzi.snapshot {
        val d = app.expensetracker.importer.Draft(
            imagePath = "/none.png",
            prefill = app.expensetracker.importer.Prefill(32000L, today, Category.SHOPPING, "", "slip"),
        )
        CompositionLocalProvider(LocalInspectionMode provides true) { ExpenseTheme {
            SwipeDeckBody(d, 12, 12, 0, 0, false, { _, _, _ -> }, {}, {}, {}, {})
        } }
    }

    private fun pdfReview(problems: List<String>) = app.expensetracker.statement.PdfReview(
        rows = 214, from = LocalDate.of(2026, 12, 1), to = LocalDate.of(2026, 12, 25),
        missing = listOf(
            Triple(25, "10:15", 27140L to null),
            Triple(24, "22:45", 18800L to null), Triple(24, "15:41", 88900L to null),
        ).mapIndexed { i, (d, t, a) ->
            app.expensetracker.statement.PdfReview.Entry(StatementItem(i, LocalDate.of(2026, 12, d), t, if (i % 2 == 0) "Online payment" else "Card payment", a.first, Category.OTHER, false), a.second)
        },
        check = listOf(app.expensetracker.statement.PdfReview.Entry(StatementItem(8, LocalDate.of(2026, 12, 25), "00:56", "Card payment", 23400, Category.OTHER, false), "Maybe refunded: ฿234 came back 25 Dec 03:34"), app.expensetracker.statement.PdfReview.Entry(StatementItem(9, LocalDate.of(2026, 12, 25), "00:29", "PromptPay transfer", 4500, Category.OTHER, false), "Saved 25 Dec: Lunch")),
        saved = 193, paidBack = 5, moneyIn = 11, problems = problems, profile = "THB",
    )

    @Composable
    private fun PdfSheet(content: @Composable () -> Unit) = CompositionLocalProvider(LocalInspectionMode provides true) {
        ExpenseTheme {
            Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.BottomCenter) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)).background(BgColor).padding(top = 22.dp)) { content() }
            }
        }
    }

    @Test fun pdfReview() = paparazzi.snapshot { PdfSheet { PdfReviewBody(pdfReview(emptyList()), { _, _ -> }, {}) } }

    @Test fun pdfReviewNavyProblem() = paparazzi.snapshot {
        themed(NavyTheme) {
            PdfSheet { PdfReviewBody(pdfReview(listOf("The balance jumps by ฿188.00 between 24/12 19:56 and 24/12 22:46 (page 14). A row may be missing there.")), { _, _ -> }, {}) }
        }
    }

    @Test fun pdfPassword() = paparazzi.snapshot { CompositionLocalProvider(LocalInspectionMode provides true) { ExpenseTheme { PdfPasswordDialog(true, {}, {}) } } }

    @Test fun importChoice() = paparazzi.snapshot { PdfSheet { ImportChoice({}, {}) } }

    @Test fun refundedList() = paparazzi.snapshot {
        val d = LocalDate.of(2026, 12, 26)
        fun item(k: Int, t: String, n: String, a: Long, c: Category, hint: String? = null) = StatementItem(k, d, t, n, a, c, false, hint)
        PdfSheet {
            StatementReview(
                listOf(item(0, "16:20", "WWW.2C2P.COM*2C2P BOLT BA...", 11200, Category.TRANSPORT), item(1, "11:47", "Lotus's", 20550, Category.SHOPPING),
                    item(2, "11:20", "SHOPEEP*SHOPEE", 57000, Category.SHOPPING, "Maybe refunded 26 Dec 14:02")),
                { _, _ -> }, mapOf(d to 2),
                listOf(app.expensetracker.importer.RefundedSaved(1, "WWW.2C2P.COM*2C2P BOLT BA...", 26100, d, "15:49", "Refunded 26 Dec 16:07")),
                listOf("Couldn't read the amount at 26 Dec 16:50. Add it by hand, or take the screenshot again."),
            )
        }
    }
}
