package app.expensetracker.ui

import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.layout.heightIn
import app.expensetracker.model.Currency
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import app.expensetracker.ocr.ScanLog
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.expensetracker.ExpenseViewModel
import app.expensetracker.Tab
import app.expensetracker.data.Expense
import app.expensetracker.update.UpdateState
import app.expensetracker.update.Updater
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(vm: ExpenseViewModel = viewModel()) {
    val all by vm.expenses.collectAsStateWithLifecycle()
    val pending by vm.pending.collectAsStateWithLifecycle()
    var settings by remember { mutableStateOf(false) }
    var burst by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var cameraUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var viewing by remember { mutableStateOf<Expense?>(null) }
    var snapRect by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    var jumpPicker by remember { mutableStateOf(false) }
    var wallets by remember { mutableStateOf(false) }

    val pickImages = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_BATCH)) { uris ->
        vm.enqueue(uris)
    }
    val pickPdf = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.openPdf(uri)
    }
    var importChoice by remember { mutableStateOf(false) }
    val pickBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        settings = false
        if (uri != null) vm.restore(uri)
    }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = cameraUri
        if (ok && uri != null) vm.enqueue(listOf(uri))
    }

    val delete: (Expense) -> Unit = { e ->
        vm.delete(e)
        viewing = null
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar("Expense deleted", actionLabel = "Undo", duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) vm.restore(e) else vm.purgeImage(e)
        }
    }

    LaunchedEffect(Unit) {
        vm.saved.collect { amount -> burst = System.nanoTime() to amount }
    }
    val install: (File) -> Unit = { apk ->
        if (Updater.canInstall(context)) Updater.install(context, apk)
        else {
            // Android asks once: "Allow from this source". Then tap Install again.
            Updater.openInstallPermission(context)
            scope.launch { snackbar.showSnackbar("Allow \"Install unknown apps\", then tap Install again") }
        }
    }
    LaunchedEffect(Unit) {
        vm.messages.collect { msg ->
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(msg, duration = SnackbarDuration.Short)
        }
    }

    Box(Modifier.fillMaxSize().background(BgColor)) {
        Column(Modifier.fillMaxSize()) {
            Header(
                tab = vm.tab, wallet = vm.profile, onWallet = { wallets = true },
                onTab = vm::showTab, onSettings = { settings = true; vm.refreshStorage() },
            )
            Column(Modifier.weight(1f).widthIn(max = 640.dp).fillMaxWidth().align(Alignment.CenterHorizontally)) {
                val showUpdate = vm.update is UpdateState.Available || vm.update is UpdateState.Downloading || vm.update is UpdateState.Ready
                AnimatedVisibility(
                    showUpdate,
                    enter = expandVertically(spring(dampingRatio = 0.8f)) + fadeIn() + slideInVertically { -it / 2 },
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    UpdateBanner(
                        vm.update, { vm.downloadProgress },
                        onUpdate = vm::downloadUpdate,
                        onInstall = { (vm.update as? UpdateState.Ready)?.let { install(it.apk) } },
                        onClose = vm::dismissUpdate,
                    )
                }
                AnimatedVisibility(
                    pending.isNotEmpty() && vm.draft == null,
                    enter = expandVertically(spring(dampingRatio = 0.8f)) + fadeIn() + slideInVertically { -it / 2 },
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    PendingBanner(pending, onReview = vm::reviewPending)
                }
                AnimatedContent(
                    targetState = vm.tab,
                    modifier = Modifier.weight(1f),
                    transitionSpec = {
                        val dir = if (targetState > initialState) 1 else -1
                        (slideInHorizontally(spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)) { it * dir / 3 } +
                            fadeIn(tween(260, delayMillis = 60))) togetherWith
                            (slideOutHorizontally(tween(260)) { -it * dir / 4 } + fadeOut(tween(160))) using
                            SizeTransform(clip = false)
                    },
                    label = "tab",
                ) { t ->
                    when (t) {
                        Tab.DAY -> DayScreen(
                            all = all,
                            date = vm.selectedDate,
                            onSelectDate = vm::selectDate,
                            onOpenMonth = { vm.showTab(Tab.MONTH) },
                            onOpen = { viewing = it },
                            onDelete = delete,
                            onPickDate = { jumpPicker = true },
                        )
                        Tab.MONTH -> MonthScreen(
                            all = all,
                            month = vm.month,
                            onShift = vm::shiftMonth,
                            onOpenDay = vm::openDay,
                            onOpen = { viewing = it },
                            onDelete = delete,
                        )
                    }
                }
            }
        }

        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            SnackbarHost(snackbar) { data ->
                Snackbar(
                    data,
                    containerColor = DeckChip,
                    contentColor = OnDeck,
                    actionColor = Accent,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
            }
            ActionPill(
                onSnapBounds = { snapRect = it },
                busy = vm.importing,
                onScreenshot = { importChoice = true },
                onCamera = {
                    val uri = newCameraUri(context)
                    cameraUri = uri
                    takePhoto.launch(uri)
                },
                onManual = vm::startManual,
            )
        }
    }

    burst?.let { (id, amount) ->
        key(id) { SuccessBurst(amount, onDone = { if (burst?.first == id) burst = null }) }
    }

    vm.statement?.let { items ->
        key(items) { StatementSheet(items, vm.statementRefunds, vm.statementStillSaved, vm.statementWarnings, onAdd = vm::saveStatement, onCancel = vm::closeStatement) }
    }
    var staged by remember { mutableStateOf<Long?>(null) }
    var editId by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(vm.draft?.id) { if (editId != null && vm.draft?.id != editId) editId = null }
    if (vm.statement == null && vm.deckActive && editId == null) {
        SwipeDeck(
            top = vm.draft, remaining = vm.deckCards, total = vm.deckTotal, kept = vm.deckKept, skipped = vm.deckSkipped,
            canUndo = vm.canUndoSwipe,
            onKeep = vm::swipeKeep, onSkip = vm::swipeSkip, onUndo = vm::undoSwipe,
            onEdit = { editId = vm.draft?.id }, onClose = vm::closeDeck,
        )
    }
    val slipDraft = vm.draft?.takeIf { it.imagePath != null && vm.batchSize <= 1 && staged != it.id && !vm.deckActive && vm.statement == null }
    if (vm.importing || slipDraft != null) {
        var dismissed by remember { mutableStateOf(false) }
        LaunchedEffect(vm.importing) { if (vm.importing) dismissed = false }
        if (!dismissed) BlobStage(
            from = snapRect,
            result = slipDraft?.let { d -> BlobResult(d.prefill?.amountSatang ?: d.scanned?.amountSatang, d.prefill?.category ?: d.scanned?.category, d.prefill?.date ?: d.scanned?.date) },
            importing = vm.importing,
            onDone = { slipDraft?.let { staged = it.id } },
            onGone = { dismissed = true },
        )
    }
    if (vm.statement == null && (!vm.deckActive || editId != null)) vm.draft?.let { d ->
        key(d.id) {
            if (d.imagePath != null && vm.batchSize <= 1 && staged != d.id) {
                // The lime shape (BlobStage, below) is on screen until this slip's form opens.
            } else AddExpenseSheet(
                imagePath = d.imagePath,
                prefill = d.prefill,
                scanned = d.scanned,
                initialDate = if (d.imagePath == null && vm.tab == Tab.DAY) vm.selectedDate else LocalDate.now(),
                existing = all,
                position = vm.batchPosition,
                total = vm.batchSize,
                onSkip = { if (vm.deckActive) vm.swipeSkip().also { editId = null } else vm.skipDraft() },
                onCancel = { if (vm.deckActive) editId = null else vm.cancelAll() },
                onSave = vm::save,
            )
        }
    }
    viewing?.let { e -> ExpenseDetail(e, onDismiss = { viewing = null }, onDelete = { delete(e) }, from = remember(e) { RowOrigin.take() }) }
    if (importChoice) ImportChoiceSheet(
        onPictures = { importChoice = false; pickImages.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        onPdf = { importChoice = false; pickPdf.launch(arrayOf("application/pdf")) },
        onDismiss = { importChoice = false },
    )
    vm.pdf?.let { key(it) { PdfImportFlow(it, onPassword = vm::unlockPdf, onAdd = vm::savePdf, onClose = vm::closePdf) } }
    if (settings) {
        var shopCount by remember { mutableIntStateOf(app.expensetracker.ocr.ShopMemory.count(context)) }
        SettingsSheet(
            update = vm.update,
            progress = vm.downloadProgress,
            storage = vm.storage,
            notificationAccess = vm::notificationAccess,
            onCheckUpdate = { vm.checkForUpdate() },
            onUpdate = vm::downloadUpdate,
            onInstall = { (vm.update as? UpdateState.Ready)?.let { install(it.apk) } },
            onBackup = { settings = false; vm.backup { context.startActivity(it) } },
            onRestore = { pickBackup.launch(arrayOf("*/*")) },
            onCopyScan = {
                val text = ScanLog.read(context)
                if (text == null) Toast.makeText(context, "No picture has been scanned yet", Toast.LENGTH_SHORT).show()
                else {
                    (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                        .setPrimaryClip(ClipData.newPlainText("SlipSnap scan", text))
                    Toast.makeText(context, "Copied. Paste it into a message.", Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { settings = false },
            shopCount = shopCount,
            onForgetShops = { app.expensetracker.ocr.ShopMemory.clear(context); shopCount = 0 },
        )
    }
    if (wallets) {
        val totals by remember { vm.monthTotals() }.collectAsStateWithLifecycle(emptyMap())
        ProfileSheet(vm.profile, totals, onPick = vm::switchProfile, onDismiss = { wallets = false })
    }
    if (vm.needsSetup) WalletSetup(onPick = vm::switchProfile)
    if (jumpPicker) {
        DateDialog(vm.selectedDate, onDismiss = { jumpPicker = false }, onPick = vm::openDay)
    }
}

/** Top bar on the pale hero: wallet, Day/Month, settings. */
@Composable
internal fun Header(tab: Tab, wallet: Currency, onWallet: () -> Unit, onTab: (Tab) -> Unit, onSettings: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(BgColor).statusBarsPadding().padding(start = 20.dp, end = 12.dp, top = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProfileChip(wallet, onWallet)
        Spacer(Modifier.weight(1f))
        Row(Modifier.clip(CircleShape).background(ToggleColor).padding(3.dp)) {
            Tab.entries.forEach { t ->
                val on = t == tab
                Box(
                    Modifier.heightIn(min = 40.dp).clip(CircleShape).background(if (on) (if (Palette.current.dark) Accent else Deck) else Color.Transparent)
                        .bouncyClick { onTab(t) }.padding(horizontal = 16.dp)
                        .semantics { contentDescription = if (t == Tab.DAY) "Day view" else "Month view"; selected = on },
                    contentAlignment = Alignment.Center,
                ) { Text(if (t == Tab.DAY) "Day" else "Month", color = if (on) (if (Palette.current.dark) OnAccent else OnDeck) else Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium) }
            }
        }
        Spacer(Modifier.width(4.dp))
        Box(Modifier.size(48.dp).bouncyClick(onClick = onSettings), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = Ink, modifier = Modifier.size(24.dp))
        }
    }
}

/** Bottom buttons over the deck: type it, pick a picture, or snap a receipt. */
@Composable
internal fun ActionPill(busy: Boolean, onScreenshot: () -> Unit, onCamera: () -> Unit, onManual: () -> Unit, onSnapBounds: (androidx.compose.ui.geometry.Rect) -> Unit = {}) {
    Column(
        Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, BgColor, BgColor)))
            .navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 14.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BarCell("Type", Icons.Rounded.Edit, Modifier.weight(1f), onClick = onManual)
            BarCell("Import", Icons.Rounded.Upload, Modifier.weight(1f), enabled = !busy, onClick = onScreenshot)
        }
        Spacer(Modifier.height(10.dp))
        BarCell("Snap a slip", Icons.Rounded.CameraAlt, Modifier.fillMaxWidth().onGloballyPositioned { onSnapBounds(it.boundsInRoot()) }, primary = true, busy = busy, enabled = !busy, onClick = onCamera)
    }
}

@Composable
private fun BarCell(
    label: String, icon: ImageVector, modifier: Modifier, primary: Boolean = false, busy: Boolean = false,
    enabled: Boolean = true, onClick: () -> Unit,
) {
    val fg = if (primary) OnAccent else OnDeck
    Row(
        modifier.heightIn(min = if (primary) 62.dp else 52.dp)
            .clip(RoundedCornerShape(if (primary) 20.dp else 16.dp))
            .background(if (primary) Accent else DeckChip)
            .bouncyClick(enabled = enabled, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        if (busy) CircularProgressIndicator(color = fg, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
        else Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(if (primary) 24.dp else 20.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, color = fg, fontSize = if (primary) 17.sp else 15.sp, fontWeight = FontWeight.Bold)
    }
}

private const val MAX_BATCH = 30

private fun newCameraUri(context: Context): Uri {
    val dir = File(context.cacheDir, "camera").apply { mkdirs() }
    val file = File(dir, "shot_${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.files", file)
}
