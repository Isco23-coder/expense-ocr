package app.expensetracker.ui

import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.foundation.border
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.expensetracker.BuildConfig
import app.expensetracker.data.ImageStore
import app.expensetracker.data.Pending
import app.expensetracker.update.UpdateState
import app.expensetracker.update.Updater

/** "Version 1.3 is ready" card: Update → progress → Install. */
@Composable
fun UpdateBanner(state: UpdateState, progress: Float, onUpdate: () -> Unit, onInstall: () -> Unit, onClose: () -> Unit) {
    val release = when (state) {
        is UpdateState.Available -> state.release
        is UpdateState.Downloading -> state.release
        is UpdateState.Ready -> state.release
        else -> null
    } ?: return
    Row(
        Modifier.padding(horizontal = 20.dp).padding(bottom = 12.dp).fillMaxWidth()
            .background(Accent).border(2.dp, Ink)
            .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = Ink, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Version ${release.versionName} is ready", color = TextColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            AnimatedContent(state is UpdateState.Downloading, label = "sub") { downloading ->
                if (downloading) {
                    Column {
                        Text("Downloading… ${(progress * 100).toInt()}%", color = MutedColor, fontSize = 12.sp)
                        Spacer(Modifier.height(5.dp))
                        Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Card2Color)) {
                            val shown by animateFloatAsState(progress, tween(250), label = "dl")
                            Box(Modifier.fillMaxWidth(shown).height(4.dp).clip(CircleShape).background(Accent))
                        }
                    }
                } else {
                    Text(
                        release.notes.firstOrNull() ?: "Tap to see what's new",
                        color = MutedColor, fontSize = 12.sp, maxLines = 1,
                    )
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        AnimatedContent(state::class, transitionSpec = { (fadeIn() + slideInVertically { it }) togetherWith (fadeOut() + slideOutVertically { -it }) }, label = "btn") { kind ->
            when (kind) {
                UpdateState.Downloading::class -> CircularProgressIndicator(
                    progress = { progress }, color = Accent, trackColor = Card2Color, strokeWidth = 3.dp,
                    modifier = Modifier.padding(horizontal = 12.dp).size(26.dp),
                )
                UpdateState.Ready::class -> PillButton("Install", filled = true, onClick = onInstall)
                else -> PillButton("Update", filled = true, onClick = onUpdate)
            }
        }
        if (state !is UpdateState.Downloading) {
            Box(Modifier.size(36.dp).clip(CircleShape).bouncyClick(onClick = onClose), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Close, contentDescription = "Later", tint = MutedColor, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun PillButton(text: String, filled: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.heightIn(min = 44.dp).background(if (filled) Ink else Color.Transparent).border(2.dp, Ink)
            .bouncyClick(onClick = onClick).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) { MonoLabel(text, color = if (filled) Accent else Ink, size = 12) }
}

/** "3 payments caught from K PLUS" card with a pulsing dot. */
@Composable
fun PendingBanner(items: List<Pending>, onReview: () -> Unit) {
    if (items.isEmpty()) return
    val total = items.sumOf { it.amountSatang }
    Row(
        Modifier.padding(horizontal = 20.dp).padding(bottom = 12.dp).fillMaxWidth()
            .background(CardColor).border(2.dp, Ink).bouncyClick(onClick = onReview)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PulsingDot(Warn)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            AnimatedContent(items.size, transitionSpec = {
                (slideInVertically { -it } + fadeIn()) togetherWith (slideOutVertically { it } + fadeOut())
            }, label = "count") { n ->
                Text(
                    if (n == 1) "1 payment to check" else "$n payments to check",
                    color = TextColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                )
            }
            Text(
                "${money(total)} · from ${items.map { it.app }.distinct().joinToString(", ")}",
                color = MutedColor, fontSize = 12.sp, maxLines = 1,
            )
        }
        PillButton("Review", filled = true, onClick = onReview)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    update: UpdateState,
    progress: Float,
    storage: Pair<Int, Long>,
    notificationAccess: () -> Boolean,
    onCheckUpdate: () -> Unit,
    onUpdate: () -> Unit,
    onInstall: () -> Unit,
    onBackup: () -> Unit,
    onRestore: () -> Unit,
    onCopyScan: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var listening by remember { mutableStateOf(notificationAccess()) }
    // Coming back from Android's settings screen: see whether access was granted.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { listening = notificationAccess() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = BgColor,
        shape = RectangleShape,
        dragHandle = null,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 28.dp)) {
            Column(Modifier.fillMaxWidth().background(Accent).padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 22.dp)) {
                MonoLabel("Version ${Updater.currentVersion}")
                Spacer(Modifier.height(8.dp))
                FitText(androidx.compose.ui.text.AnnotatedString("Settings"), maxSize = 56f, modifier = Modifier.fillMaxWidth())
            }
            Rule()

            // ---- updates ----
            SettingCard(Icons.Rounded.SystemUpdate, "App updates", "This is version ${Updater.currentVersion}") {
                AnimatedContent(update, contentKey = { it::class }, label = "upd") { s ->
                    when (s) {
                        is UpdateState.Checking -> StatusLine("Checking…", MutedColor, busy = true)
                        is UpdateState.UpToDate -> ActionLine("You have the newest version", Ink, "Check again", onCheckUpdate)
                        is UpdateState.Failed -> ActionLine(s.message, Danger, "Try again", onCheckUpdate)
                        is UpdateState.Available -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            ActionLine("Version ${s.release.versionName} is available", Ink, "Update", onUpdate)
                            s.release.notes.forEach { Text("• $it", color = MutedColor, fontSize = 13.sp) }
                        }
                        is UpdateState.Downloading -> StatusLine("Downloading ${s.release.versionName}… ${(progress * 100).toInt()}%", MutedColor, busy = true)
                        is UpdateState.Ready -> ActionLine("Downloaded — ready to install", Ink, "Install", onInstall)
                        UpdateState.Idle -> ActionLine("Updates are checked when the app opens", MutedColor, "Check now", onCheckUpdate)
                    }
                }
            }

            // ---- notifications (see BuildConfig.PAYMENT_NOTIFICATIONS) ----
            if (BuildConfig.PAYMENT_NOTIFICATIONS) SettingCard(
                Icons.Rounded.NotificationsActive, "Payment notifications",
                "Catches payments from K PLUS, TrueMoney and Krungsri. You confirm each one before it's saved. Other notifications are ignored.",
            ) {
                val dot by animateColorAsState(if (listening) Accent else DimColor, label = "dot")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (listening) PulsingDot(dot) else Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(7.dp).clip(CircleShape).background(dot))
                    }
                    Spacer(Modifier.width(6.dp))
                    AnimatedContent(listening, label = "on") { on ->
                        Text(if (on) "On" else "Off", color = if (on) Ink else MutedColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.weight(1f))
                    PillButton(if (listening) "Settings" else "Turn on") {
                        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    }
                }
                if (!listening) {
                    Text(
                        "If Android says \"Restricted setting\": open App info → ⋮ (top right) → Allow restricted settings, then tap Turn on again.",
                        color = MutedColor, fontSize = 12.sp,
                    )
                    Text(
                        "Open App info", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).bouncyClick {
                            context.startActivity(
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                            )
                        }.padding(vertical = 4.dp),
                    )
                }
            }

            // ---- backup ----
            SettingCard(
                Icons.Rounded.Backup, "Backup",
                "One zip with every expense of both wallets and all receipt pictures. Save it to Drive or send it to yourself. Restoring only adds what is missing.",
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillButton("Back up", filled = true, onClick = onBackup)
                    PillButton("Restore", onClick = onRestore)
                }
            }

            // ---- scanner ----
            SettingCard(
                Icons.Rounded.Receipt, "Scanner",
                "If a slip is read wrongly, copy what the scanner read from the last picture and send it to the developer. It stays on this phone until you send it.",
            ) {
                PillButton("Copy last scan", onClick = onCopyScan)
            }

            // ---- storage ----
            SettingCard(
                Icons.Rounded.Image, "Receipt pictures",
                "Kept privately inside the app (not in your gallery). Each one is shrunk to at most 1920 px and saved as JPEG — usually 150–400 KB.",
            ) {
                Text(
                    "${storage.first} pictures · ${ImageStore.formatSize(storage.second)}",
                    color = TextColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun SettingCard(icon: ImageVector, title: String, sub: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, color = TextColor, fontFamily = Display, fontSize = 20.sp, letterSpacing = (-0.4).sp)
            Text(sub, color = MutedColor, fontSize = 13.sp, lineHeight = 18.sp)
            content()
        }
        Rule(2.dp)
    }
}

@Composable
private fun StatusLine(text: String, color: Color, busy: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(36.dp)) {
        if (busy) {
            CircularProgressIndicator(color = Ink, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(10.dp))
        }
        Text(text, color = color, fontSize = 14.sp)
    }
}

@Composable
private fun ActionLine(text: String, color: Color, action: String, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = color, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        PillButton(action, onClick = onClick)
    }
}
