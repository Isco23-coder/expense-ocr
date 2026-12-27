package app.expensetracker.ocr

import android.content.Context
import android.graphics.BitmapFactory
import app.expensetracker.BuildConfig

/**
 * Puts the real Thai shop names into the rows of a transaction list. ML Kit only knows Latin letters
 * and turns "อ่อนนุช" into noise, so the name's place in the picture is read again by [ThaiReader].
 * Everything here is optional: when the reader can't run, the rows stay as they were.
 */
object ThaiNames {
    private const val SURE = 0.75f
    private const val RUNNING = "thai-running"
    private const val OFF = "thai-off"
    private var reader: ThaiReader? = null

    /** The text is Thai enough to replace what ML Kit read. */
    internal fun isThai(r: ThaiReader.Reading) = r.confidence >= SURE && r.text.count { it in '\u0E01'..'\u0E2E' } >= 2

    private fun open(context: Context): ThaiReader = reader ?: context.assets.run {
        ThaiReader(open("thai-names.ort").use { it.readBytes() }, open("thai-names-letters.txt").bufferedReader().use { it.readLines() })
    }.also { reader = it }

    /** Reads the names again, one picture at a time. */
    @Synchronized
    fun improve(context: Context, path: String, listing: Listing): Listing {
        if (listing.names.all { it == null }) return listing
        val prefs = context.getSharedPreferences("thai", Context.MODE_PRIVATE)
        val version = BuildConfig.VERSION_CODE
        // Still marked as running: it took the whole app down last time. Leave it off until an update.
        if (prefs.getBoolean(RUNNING, false)) prefs.edit().putInt(OFF, version).putBoolean(RUNNING, false).commit()
        if (prefs.getInt(OFF, 0) == version) return listing
        prefs.edit().putBoolean(RUNNING, true).commit()
        return try {
            val bmp = BitmapFactory.decodeFile(path) ?: return listing
            val pixels = IntArray(bmp.width * bmp.height)
            bmp.getPixels(pixels, 0, bmp.width, 0, 0, bmp.width, bmp.height)
            val picture = Pixels(pixels, bmp.width, bmp.height)
            bmp.recycle()
            apply(open(context), picture, listing)
        } catch (e: Throwable) {
            // The engine doesn't load on this phone (UnsatisfiedLinkError), or there is no memory for it.
            if (e is LinkageError) prefs.edit().putInt(OFF, version).commit()
            listing
        } finally {
            prefs.edit().putBoolean(RUNNING, false).commit()
        }
    }

    internal fun apply(reader: ThaiReader, picture: Pixels, listing: Listing): Listing = listing.copy(
        rows = listing.rows.mapIndexed { i, row ->
            val spot = listing.names.getOrNull(i) ?: return@mapIndexed row
            val line = picture.crop(spot.left, spot.top, spot.right, spot.bottom).trimmed() ?: return@mapIndexed row
            val read = reader.read(line)
            if (isThai(read)) renamed(row, read.text) else row
        },
    )

    /** What depends on the name is worked out again: its category, and whether it says the money came back. */
    internal fun renamed(row: StatementRow, name: String): StatementRow {
        val void = Refunds.isVoid(name)
        return row.copy(name = name, category = ReceiptReader.findCategory(name), incoming = row.incoming || void, signUnknown = row.signUnknown && !void)
    }
}
