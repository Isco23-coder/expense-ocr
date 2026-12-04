package app.expensetracker.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Receipt pictures live in the app's private files folder (filesDir/receipts), not in the
 * database: the database only keeps the file path. A picture is first copied at [MAX_SIDE] px
 * so the text reader sees it sharply, then the copy that is kept is shrunk to [KEEP_SIDE] px
 * WebP: a phone screenshot becomes about 25–40 KB and its text stays readable.
 */
object ImageStore {
    private const val MAX_SIDE = 1920
    private const val QUALITY = 82
    private const val KEEP_SIDE = 1440
    private const val KEEP_QUALITY = 60

    data class Imported(val path: String, val hash: String)

    fun dir(context: Context) = File(context.filesDir, "receipts").apply { mkdirs() }

    /**
     * Copies a picture in, compressed. The hash is taken from the ORIGINAL bytes, so the
     * same screenshot shared twice is recognised even though the stored copy is re-encoded.
     */
    fun import(context: Context, uri: Uri): Imported? = runCatching {
        val dir = dir(context)
        val tmp = File(dir, "in_${UUID.randomUUID()}.tmp")
        val md = MessageDigest.getInstance("SHA-256")
        context.contentResolver.openInputStream(uri)!!.use { raw ->
            DigestInputStream(raw, md).use { input -> tmp.outputStream().use { input.copyTo(it) } }
        }
        val out = File(dir, "${UUID.randomUUID()}.jpg")
        if (!compress(tmp, out, MAX_SIDE, jpeg = true, QUALITY)) tmp.copyTo(out, overwrite = true)
        tmp.delete()
        Imported(out.absolutePath, md.digest().toHex())
    }.getOrNull()

    /** Makes the small copy that is kept, once the picture has been read. Returns its path. */
    fun keep(path: String): String {
        val src = File(path)
        val out = File(src.parentFile, src.nameWithoutExtension + ".webp")
        return if (compress(src, out, KEEP_SIDE, jpeg = false, KEEP_QUALITY) && out.length() < src.length()) {
            src.delete()
            out.absolutePath
        } else {
            out.delete()
            path
        }
    }

    /**
     * Re-encodes pictures saved by older versions the same way, in place (the file name and
     * so the database path stay the same). Returns bytes saved.
     */
    fun shrinkOld(context: Context): Long {
        var saved = 0L
        dir(context).listFiles()?.filter { it.isFile && !it.name.endsWith(".tmp") }?.forEach { f ->
            val tmp = File(f.parentFile, f.name + ".tmp")
            val before = f.length()
            if (compress(f, tmp, KEEP_SIDE, jpeg = false, KEEP_QUALITY) && tmp.length() < before && tmp.renameTo(f)) {
                saved += before - f.length()
            }
            tmp.delete()
        }
        return saved
    }

    /** Deletes stray files that no expense points to (left by a crash or an old cancelled import). */
    fun removeOrphans(context: Context, keep: Set<String>) {
        val dayAgo = System.currentTimeMillis() - 24 * 3600_000L
        dir(context).listFiles()?.forEach { f ->
            if (f.absolutePath !in keep && f.lastModified() < dayAgo) f.delete()
        }
    }

    fun usage(context: Context): Pair<Int, Long> {
        val files = dir(context).listFiles()?.filter { it.isFile }.orEmpty()
        return files.size to files.sumOf { it.length() }
    }

    fun sha256(file: File): String? = runCatching {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        md.digest().toHex()
    }.getOrNull()

    private fun compress(src: File, dst: File, maxSide: Int, jpeg: Boolean, quality: Int): Boolean = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(src.path, bounds)
        val longest = max(bounds.outWidth, bounds.outHeight)
        if (longest <= 0) return false
        var sample = 1
        while (longest / (sample * 2) >= maxSide) sample *= 2
        var bmp = BitmapFactory.decodeFile(src.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return false

        val scale = maxSide.toFloat() / max(bmp.width, bmp.height)
        val m = Matrix()
        if (scale < 1f) m.postScale(scale, scale)
        // Camera photos are often stored sideways with a rotation tag; bake the rotation in.
        val rotation = runCatching { ExifInterface(src.path).rotationDegrees }.getOrDefault(0)
        if (rotation != 0) m.postRotate(rotation.toFloat())
        if (!m.isIdentity) {
            val w = bmp.width
            val h = bmp.height
            val scaled = Bitmap.createBitmap(bmp, 0, 0, w, h, m, true)
            if (scaled !== bmp) bmp.recycle()
            bmp = scaled
        }
        val format = when {
            jpeg -> Bitmap.CompressFormat.JPEG
            Build.VERSION.SDK_INT >= 30 -> Bitmap.CompressFormat.WEBP_LOSSY
            else -> @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP
        }
        dst.outputStream().use { bmp.compress(format, quality, it) }
        bmp.recycle()
        dst.length() > 0
    }.getOrDefault(false)

    private fun ByteArray.toHex() = joinToString("") { "%02x".format(it) }

    fun formatSize(bytes: Long): String = when {
        bytes >= 1_000_000 -> "${(bytes / 100_000.0).roundToInt() / 10.0} MB"
        bytes >= 1_000 -> "${bytes / 1_000} KB"
        else -> "$bytes B"
    }
}
