package app.expensetracker.ui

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
    var jumpPicker by remember { mutableStateOf(false) }
    var wallets by remember { mutableStateOf(false) }

    val pickImages = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_BATCH)) { uris ->
        vm.enqueue(uris)
    }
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
        Column(Modifier.align(Alignment.TopCenter).widthIn(max = 560.dp).fillMaxSize().statusBarsPadding()) {
            Row(Modifier.padding(start = 20.dp, top = 10.dp)) { ProfileChip(vm.profile) { wallets = true } }
            Header(
                tab = vm.tab,
                title = if (vm.tab == Tab.DAY) YearMonth.from(vm.selectedDate).title() else vm.month.title(),
                onTitleClick = { jumpPicker = true },
                onTab = vm::showTab,
                onSettings = { settings = true; vm.refreshStorage() },
            )
            val showUpdate = vm.update is UpdateState.Available || vm.update is UpdateState.Downloading || vm.update is UpdateState.Ready
            AnimatedVisibility(
                showUpdate,
                enter = expandVertically(spring(dampingRatio = 0.8f)) + fadeIn() + slideInVertically { -it / 2 },
                exit = shrinkVertically() + fadeOut(),
            ) {
                UpdateBanner(
                    vm.update, vm.downloadProgress,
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
                        fadeIn(tween(260, delayMillis = 60)) +
                        scaleIn(tween(320), initialScale = 0.96f)) togetherWith
                        (slideOutHorizontally(tween(260)) { -it * dir / 4 } +
                            fadeOut(tween(160)) +
                            scaleOut(tween(260), targetScale = 0.96f)) using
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

        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(150.dp)
                .background(Brush.verticalGradient(listOf(Color.Transparent, BgColor.copy(alpha = 0.92f), BgColor)))
        )
        Column(
            Modifier.align(Alignment.BottomCenter).widthIn(max = 560.dp).navigationBarsPadding().padding(bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            SnackbarHost(snackbar) { data ->
                Snackbar(
                    data,
                    containerColor = Card2Color,
                    contentColor = TextColor,
                    actionColor = Accent,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
            ActionPill(
                busy = vm.importing,
                onScreenshot = {
                    pickImages.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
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
        key(items) { StatementSheet(items, onAdd = vm::saveStatement, onCancel = vm::closeStatement) }
    }
    if (vm.statement == null) vm.draft?.let { d ->
        key(d.id) {
            AddExpenseSheet(
                imagePath = d.imagePath,
                prefill = d.prefill,
                scanned = d.scanned,
                initialDate = if (d.imagePath == null && vm.tab == Tab.DAY) vm.selectedDate else LocalDate.now(),
                existing = all,
                position = vm.batchPosition,
                total = vm.batchSize,
                onSkip = vm::skipDraft,
                onCancel = vm::cancelAll,
                onSave = vm::save,
            )
        }
    }
    viewing?.let { e -> ExpenseDetail(e, onDismiss = { viewing = null }, onDelete = { delete(e) }) }
    if (settings) {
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

@Composable
internal fun Header(tab: Tab, title: String, onTitleClick: () -> Unit, onTab: (Tab) -> Unit, onSettings: () -> Unit) {
    // The big title and the switch must share one line, so they grow with system text only a little.
    val base = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale = minOf(base.fontScale, 1.1f))) {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).bouncyClick(onClick = onTitleClick)) {
            Text(LocalDate.now().longLabel(), color = MutedColor, fontSize = 13.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                AnimatedContent(
                    title,
                    transitionSpec = {
                        (slideInVertically { it } + fadeIn()) togetherWith (slideOutVertically { -it } + fadeOut())
                    },
                    label = "title",
                ) {
                    Text(it, color = TextColor, fontSize = 26.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp, maxLines = 1, softWrap = false)
                }
                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Pick a date", tint = MutedColor, modifier = Modifier.size(20.dp))
            }
        }
        SettingsButton(onSettings)
        Spacer(Modifier.width(6.dp))
        TabToggle(tab, onTab)
    }
    }
}

/** Gear that spins a little each time it's tapped. */
@Composable
private fun SettingsButton(onClick: () -> Unit) {
    var turns by remember { mutableIntStateOf(0) }
    val angle by animateFloatAsState(turns * 120f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow), label = "gear")
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(ToggleColor)
            .bouncyClick { turns++; onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Rounded.Settings, contentDescription = "Settings", tint = MutedColor,
            modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = angle },
        )
    }
}

/** Day / Month switch with a lime pill that springs between the two. */
@Composable
private fun TabToggle(tab: Tab, onTab: (Tab) -> Unit) {
    val w = 60.dp
    val x by animateDpAsState(
        if (tab == Tab.DAY) 0.dp else w,
        spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow),
        label = "indicator",
    )
    Box(Modifier.clip(CircleShape).background(ToggleColor).padding(4.dp)) {
        Box(Modifier.offset(x = x).size(w, 38.dp).clip(CircleShape).background(TextColor))
        Row {
            Tab.entries.forEach { t ->
                val color by animateColorAsState(if (t == tab) BgColor else MutedColor, label = "tabText")
                Box(
                    Modifier.size(w, 38.dp).clip(CircleShape).bouncyClick { onTab(t) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (t == Tab.DAY) "Day" else "Month",
                        color = color, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
internal fun ActionPill(busy: Boolean, onScreenshot: () -> Unit, onCamera: () -> Unit, onManual: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(34.dp)).background(Card2Color).padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(52.dp).clip(RoundedCornerShape(26.dp)).bouncyClick(onClick = onManual),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Edit, contentDescription = "Add without a picture", tint = MutedColor, modifier = Modifier.size(20.dp))
        }
        Row(
            Modifier.height(56.dp).clip(RoundedCornerShape(28.dp)).bouncyClick(enabled = !busy, onClick = onScreenshot)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Upload, contentDescription = null, tint = TextColor, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("Screenshot", color = TextColor, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
        Row(
            Modifier.height(56.dp).clip(RoundedCornerShape(28.dp)).background(Accent)
                .bouncyClick(enabled = !busy, onClick = onCamera).padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AnimatedVisibility(busy) {
                CircularProgressIndicator(color = BgColor, strokeWidth = 2.dp, modifier = Modifier.size(18.dp).padding(end = 2.dp))
            }
            AnimatedVisibility(!busy) {
                Icon(Icons.Rounded.CameraAlt, contentDescription = null, tint = BgColor, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(8.dp))
            Text("Camera", color = BgColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

private const val MAX_BATCH = 30

private fun newCameraUri(context: Context): Uri {
    val dir = File(context.cacheDir, "camera").apply { mkdirs() }
    val file = File(dir, "shot_${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.files", file)
}
