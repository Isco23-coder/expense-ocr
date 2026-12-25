package app.expensetracker

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.content.IntentCompat
import app.expensetracker.ui.CrashDialog
import app.expensetracker.ui.ExpenseTheme
import app.expensetracker.ui.HomeScreen
import app.expensetracker.ui.Palette
import androidx.compose.runtime.DisposableEffect

class MainActivity : ComponentActivity() {
    private val vm: ExpenseViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        CrashLog.install(this)
        super.onCreate(savedInstanceState)
        Palette.load(this)
        // On a rotation the shared pictures were already taken in.
        if (savedInstanceState == null) handleShare(intent)
        setContent {
            val dark = Palette.current.dark
            DisposableEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                    navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
                )
                onDispose {}
            }
            ExpenseTheme {
                HomeScreen(vm)
                CrashDialog()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShare(intent)
    }

    /** Pictures shared into the app from another app go straight into the review queue. */
    private fun handleShare(intent: Intent?) {
        if (intent == null) return
        if (intent.type == "application/pdf" && intent.action == Intent.ACTION_SEND) {
            val uri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java) ?: intent.clipData?.getItemAt(0)?.uri
            uri?.let(vm::openPdf)
            intent.action = null
            return
        }
        if (intent.type?.startsWith("image/") != true) return
        val uris: List<Uri> = when (intent.action) {
            Intent.ACTION_SEND ->
                listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
            Intent.ACTION_SEND_MULTIPLE ->
                IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
            else -> emptyList()
        }.ifEmpty {
            val clip = intent.clipData ?: return@ifEmpty emptyList()
            (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri }
        }
        vm.enqueue(uris)
        // Don't take the same pictures in again if the activity is recreated from this intent.
        intent.action = null
    }
}
