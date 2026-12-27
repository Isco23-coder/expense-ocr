package app.expensetracker.importer

import android.content.Context
import android.net.Uri
import app.expensetracker.data.ImageStore
import app.expensetracker.model.Currency
import app.expensetracker.ocr.ReceiptReader
import app.expensetracker.ocr.ScanLog
import app.expensetracker.ocr.ShopMemory
import app.expensetracker.update.Updater
import app.expensetracker.ocr.StatementParser
import app.expensetracker.ocr.StatementRow
import app.expensetracker.ocr.ThaiNames
import app.expensetracker.ocr.UnreadLine
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.CancellationException

/**
 * Takes pictures in and sorts them, one at a time:
 *
 *  1. the same picture as one already saved (same original bytes) is dropped;
 *  2. a transaction LIST is split into its lines ([rows]); the picture itself is not kept;
 *  3. a single receipt or slip becomes a [Draft] with its guesses filled in;
 *  4. anything else has no payment in it and is dropped.
 *
 * A picture that fails is counted and reported, never thrown, so one bad file cannot
 * stop the batch.
 */
class PictureImporter(private val context: Context) {

    class Batch {
        val drafts = mutableListOf<Draft>()
        val rows = mutableListOf<StatementRow>()
        val unread = mutableListOf<UnreadLine>()
        var lists = 0
        var duplicates = 0
        var unrelated = 0
        var failed = 0
        var lastError: String? = null
    }

    /** [knownHashes] holds the hashes already saved or queued; new ones are added to it. */
    suspend fun import(uris: List<Uri>, knownHashes: MutableSet<String>, currency: Currency = Currency.THB): Batch {
        val batch = Batch()
        // One picture on its own was chosen on purpose: never drop it, let the person type the amount.
        val single = uris.size == 1
        for (uri in uris) {
            try {
                importOne(uri, knownHashes, batch, currency, keepUnreadable = single)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                batch.failed++
                batch.lastError = (e.cause ?: e).toString().take(200)
            }
        }
        return batch
    }

    private suspend fun importOne(uri: Uri, knownHashes: MutableSet<String>, batch: Batch, currency: Currency, keepUnreadable: Boolean) {
        val img = ImageStore.import(context, uri)
        if (img == null) {
            batch.failed++
            return
        }
        if (!knownHashes.add(img.hash)) {
            File(img.path).delete()
            batch.duplicates++
            return
        }
        val scan = ReceiptReader.scan(context, img.path)
        val list = ThaiNames.improve(context, img.path, StatementParser.read(scan.lines, currency = currency))
        val listRows = list.rows
        val single = ShopMemory.apply(context, ReceiptReader.parse(scan, currency))
        ScanLog.write(context, scan, single, currency, Updater.currentVersion, listRows.map { it.name })
        when {
            listRows.isNotEmpty() -> {
                // Rows under no date header take the date printed elsewhere, or today.
                val fallback = single.date ?: LocalDate.now()
                val picture = batch.lists++
                batch.rows += listRows.map { it.copy(date = it.date ?: fallback, dateGuessed = it.date == null, picture = picture) }
                batch.unread += list.unread
                File(img.path).delete()
            }
            single.looksLikePayment || keepUnreadable ->
                batch.drafts += Draft(imagePath = ImageStore.keep(img.path), hash = img.hash, scanned = single)
            else -> {
                File(img.path).delete()
                batch.unrelated++
            }
        }
    }
}
