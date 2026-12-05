package app.expensetracker

import android.content.Context
import android.os.Build
import java.io.File

/**
 * Keeps the last crash so the app can show it on the next launch (there is no Play Console
 * for a sideloaded app). Only the error and the app/Android version are written; no data.
 */
object CrashLog {
    private fun file(context: Context) = File(context.filesDir, "last-crash.txt")

    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        if (previous is Handler) return
        Thread.setDefaultUncaughtExceptionHandler(Handler(app, previous))
    }

    private class Handler(val app: Context, val previous: Thread.UncaughtExceptionHandler?) : Thread.UncaughtExceptionHandler {
        override fun uncaughtException(t: Thread, e: Throwable) {
            runCatching {
                file(app).writeText(
                    "SlipSnap ${BuildConfig.VERSION_NAME} · Android ${Build.VERSION.RELEASE} · ${Build.MODEL}\n" +
                        "thread ${t.name}\n" + e.stackTraceToString().take(6000)
                )
            }
            previous?.uncaughtException(t, e)
        }
    }

    fun read(context: Context): String? = file(context).takeIf { it.exists() }?.readText()

    fun clear(context: Context) {
        file(context).delete()
    }
}
