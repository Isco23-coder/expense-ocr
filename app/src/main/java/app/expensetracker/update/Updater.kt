package app.expensetracker.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import app.expensetracker.BuildConfig
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * In-app updates from the public GitHub repo. updates/latest.json there says which version
 * is newest and where its APK is; the APK is downloaded, checked against its SHA-256, and
 * handed to Android's installer. Android itself refuses an APK not signed with the same key.
 */
object Updater {
    data class Release(
        val versionCode: Int,
        val versionName: String,
        val apkUrl: String,
        val sha256: String,
        val size: Long,
        val notes: List<String>,
    )

    val currentVersion: String get() = BuildConfig.VERSION_NAME

    /** The newest release if it is newer than this app, else null. Throws on network errors. */
    suspend fun check(): Release? = withContext(Dispatchers.IO) {
        val json = JSONObject(fetchText("${BuildConfig.UPDATE_URL}?t=${System.currentTimeMillis() / 60_000}"))
        val r = Release(
            versionCode = json.getInt("versionCode"),
            versionName = json.getString("versionName"),
            apkUrl = json.getString("apk"),
            sha256 = json.getString("sha256").lowercase(),
            size = json.optLong("size"),
            notes = json.optJSONArray("notes")?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty(),
        )
        r.takeIf { it.versionCode > BuildConfig.VERSION_CODE }
    }

    /** Downloads the APK, reporting progress 0..1. Returns the verified file. */
    suspend fun download(context: Context, r: Release, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val out = File(dir, "Expenses-${r.versionName}.apk")
        val md = MessageDigest.getInstance("SHA-256")
        val conn = open(r.apkUrl)
        try {
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: r.size
            conn.inputStream.use { input ->
                out.outputStream().use { output ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    var shown = -1
                    while (true) {
                        coroutineContext.ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        md.update(buf, 0, n)
                        done += n
                        if (total > 0) {
                            val pct = (done * 100 / total).toInt().coerceIn(0, 100)
                            if (pct != shown) { shown = pct; onProgress(pct / 100f) }
                        }
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
        val hash = md.digest().joinToString("") { "%02x".format(it) }
        if (hash != r.sha256) {
            out.delete()
            error("The download didn't match. GitHub may still be publishing it — try again in a few minutes.")
        }
        out
    }

    /** False until the person allows this app to install updates (asked once by Android). */
    fun canInstall(context: Context) = context.packageManager.canRequestPackageInstalls()

    fun openInstallPermission(context: Context) {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun install(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", apk)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("Cache-Control", "no-cache")
            if (responseCode !in 200..299) {
                disconnect()
                error(if (responseCode == 404) "No published version found yet." else "Update server answered $responseCode.")
            }
        }

    private fun fetchText(url: String): String {
        val conn = open(url)
        return try { conn.inputStream.bufferedReader().readText() } finally { conn.disconnect() }
    }
}
