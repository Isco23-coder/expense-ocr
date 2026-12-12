package app.expensetracker.backup

import android.content.Context
import android.net.Uri
import app.expensetracker.data.Expense
import app.expensetracker.data.ImageStore
import app.expensetracker.model.Currency
import java.io.File
import java.io.InputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * A backup is one zip: `backup.json` (every expense of both wallets) and a `receipts/` folder
 * with the pictures. Paths inside the JSON are names inside the zip, never phone paths, so a
 * backup restores on any phone. Restoring only adds what is missing; it never deletes.
 */
object Backup {
    const val FORMAT = 1
    private const val JSON_NAME = "backup.json"
    private const val PICTURES = "receipts/"
    private const val MAX_JSON = 50L * 1024 * 1024
    private const val MAX_PICTURE = 30L * 1024 * 1024
    private const val MAX_TOTAL = 1024L * 1024 * 1024

    class BackupException(message: String) : Exception(message)

    /** One expense as stored in the file; [image] is its entry name in the zip, if it had a picture. */
    data class Row(val expense: Expense, val image: String?)

    data class Parsed(val wallet: Currency, val rows: List<Row>)

    // ---------- the JSON ----------

    fun toJson(items: List<Expense>, wallet: Currency, version: String, madeAt: Long): String {
        val rows = items.sortedBy { it.id }.map { e ->
            mapOf(
                "wallet" to e.profile,
                "day" to e.epochDay,
                "amount" to e.amountSatang,
                "category" to e.category,
                "note" to e.note,
                "createdAt" to e.createdAt,
                "image" to e.imagePath?.let { PICTURES + File(it).name },
                "hash" to e.imageHash,
                "time" to e.time,
                "app" to e.app,
            )
        }
        return Json.write(
            mapOf("app" to "SlipSnap", "format" to FORMAT, "version" to version, "madeAt" to madeAt, "wallet" to wallet.code, "expenses" to rows)
        )
    }

    fun fromJson(text: String): Parsed {
        val root = try { Json.parse(text) } catch (e: Json.ParseError) { throw BackupException("The backup file is damaged (${e.message})") }
        val m = root as? Map<*, *> ?: throw BackupException("This is not a SlipSnap backup")
        if (m["app"] != "SlipSnap") throw BackupException("This is not a SlipSnap backup")
        val format = m["format"] as? Long ?: throw BackupException("This is not a SlipSnap backup")
        if (format > FORMAT) throw BackupException("This backup was made by a newer version. Update the app first.")
        val list = m["expenses"] as? List<*> ?: throw BackupException("The backup has no expenses list")
        val rows = list.mapIndexed { n, item ->
            val r = item as? Map<*, *> ?: throw BackupException("Expense ${n + 1} is damaged")
            fun long(k: String) = r[k] as? Long ?: throw BackupException("Expense ${n + 1} has no $k")
            Row(
                Expense(
                    amountSatang = long("amount"),
                    category = r["category"] as? String ?: "OTHER",
                    epochDay = long("day"),
                    note = r["note"] as? String ?: "",
                    imageHash = r["hash"] as? String,
                    createdAt = long("createdAt"),
                    profile = Currency.of(r["wallet"] as? String).code,
                    time = r["time"] as? String,
                    app = r["app"] as? String,
                ),
                r["image"] as? String,
            )
        }
        return Parsed(Currency.of(m["wallet"] as? String), rows)
    }

    /** The rows that are not already saved. Same wallet, day, amount, note and time means the same expense. */
    fun newRows(existing: List<Expense>, rows: List<Row>): List<Row> {
        fun key(e: Expense) = listOf(e.profile, e.epochDay, e.amountSatang, e.createdAt, e.note)
        val have = existing.mapTo(HashSet()) { key(it) }
        return rows.filter { have.add(key(it.expense)) }
    }

    // ---------- the zip ----------

    class Made(val file: File, val expenses: Int, val pictures: Int, val missing: Int)

    /** Writes the backup zip to [file]. Call off the main thread. */
    fun write(file: File, items: List<Expense>, wallet: Currency, version: String): Made {
        var pictures = 0
        var missing = 0
        val present = items.map { e ->
            val f = e.imagePath?.let(::File)
            if (e.imagePath != null && f?.isFile != true) missing++
            if (f?.isFile == true) e else e.copy(imagePath = null)
        }
        ZipOutputStream(file.outputStream().buffered()).use { zip ->
            zip.putNextEntry(ZipEntry(JSON_NAME))
            zip.write(toJson(present, wallet, version, System.currentTimeMillis()).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            present.mapNotNull { it.imagePath }.distinct().forEach { path ->
                zip.putNextEntry(ZipEntry(PICTURES + File(path).name))
                File(path).inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
                pictures++
            }
        }
        return Made(file, items.size, pictures, missing)
    }

    class Restored(val toAdd: List<Expense>, val duplicates: Int, val missingPictures: Int)

    /**
     * Reads a backup and copies the pictures of the new expenses into the app. Returns what to
     * insert (picture paths already point at the copies). Call off the main thread.
     */
    fun read(context: Context, input: InputStream, existing: List<Expense>): Restored =
        read(context.cacheDir, ImageStore.dir(context), input, existing)

    /** [read] with the folders given, so it can run without a phone. */
    internal fun read(cacheDir: File, picturesDir: File, input: InputStream, existing: List<Expense>): Restored {
        val temp = File(cacheDir, "restore-${UUID.randomUUID()}").apply { mkdirs() }
        try {
            var json: String? = null
            val pictures = HashMap<String, File>()
            var total = 0L
            ZipInputStream(input.buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.isDirectory) continue
                    val name = entry.name
                    if (name == JSON_NAME) {
                        json = String(readLimited(zip, MAX_JSON), Charsets.UTF_8)
                    } else if (name.startsWith(PICTURES) && safeName(name.removePrefix(PICTURES))) {
                        val out = File(temp, UUID.randomUUID().toString())
                        out.outputStream().use { o -> total += copyLimited(zip, o, MAX_PICTURE) }
                        if (total > MAX_TOTAL) throw BackupException("The backup is too big")
                        pictures[name] = out
                    }
                }
            }
            val parsed = fromJson(json ?: throw BackupException("This zip has no backup.json: it is not a SlipSnap backup"))
            val fresh = newRows(existing, parsed.rows)
            var missing = 0
            val dir = picturesDir.apply { mkdirs() }
            val toAdd = fresh.map { row ->
                val src = row.image?.let { pictures[it] }
                if (row.image != null && src == null) missing++
                val kept = src?.let {
                    val ext = row.image!!.substringAfterLast('.', "jpg").lowercase().takeIf { e -> e in setOf("jpg", "jpeg", "webp", "png") } ?: "jpg"
                    File(dir, "${UUID.randomUUID()}.$ext").also { dst -> it.copyTo(dst) }
                }
                row.expense.copy(imagePath = kept?.absolutePath)
            }
            return Restored(toAdd, parsed.rows.size - fresh.size, missing)
        } finally {
            temp.deleteRecursively()
        }
    }

    /** A plain file name: nothing that could point outside the receipts folder. */
    internal fun safeName(n: String) = n.isNotEmpty() && n.length <= 120 && n.all { it.isLetterOrDigit() || it == '.' || it == '-' || it == '_' } && !n.startsWith(".")

    private fun readLimited(input: InputStream, max: Long): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        copyLimited(input, out, max)
        return out.toByteArray()
    }

    private fun copyLimited(input: InputStream, out: java.io.OutputStream, max: Long): Long {
        val buf = ByteArray(32 * 1024)
        var n = 0L
        while (true) {
            val r = input.read(buf)
            if (r < 0) break
            n += r
            if (n > max) throw BackupException("The backup has a file that is too big")
            out.write(buf, 0, r)
        }
        return n
    }
}
