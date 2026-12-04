package app.expensetracker

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.expensetracker.data.AppDb
import app.expensetracker.data.Expense
import app.expensetracker.data.ImageStore
import app.expensetracker.data.Pending
import app.expensetracker.ocr.ReceiptReader
import app.expensetracker.ocr.StatementParser
import app.expensetracker.ocr.StatementRow
import app.expensetracker.ui.Category
import app.expensetracker.update.Updater
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.YearMonth

enum class Tab { DAY, MONTH }

/** Values filled in ahead of time, e.g. from a payment notification. */
data class Prefill(val amountSatang: Long, val date: LocalDate, val category: Category?, val note: String, val source: String)

/** A new expense being filled in; imagePath is the receipt copied into app storage. */
data class Draft(
    val id: Long = System.nanoTime(),
    val imagePath: String?,
    val hash: String? = null,
    val prefill: Prefill? = null,
    /** What was read from the picture while importing it. */
    val scanned: ReceiptReader.Result? = null,
    val pendingId: Long? = null,
)

/** One line of a transaction-list screenshot, ready to be ticked and added. */
data class StatementItem(
    val key: Int,
    val date: LocalDate,
    val time: String?,
    val name: String,
    val amountSatang: Long,
    val category: Category,
    /** An expense with this amount is already saved on this day. */
    val alreadySaved: Boolean,
)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val release: Updater.Release) : UpdateState
    data class Downloading(val release: Updater.Release) : UpdateState
    data class Ready(val release: Updater.Release, val apk: File) : UpdateState
    data class Failed(val message: String) : UpdateState
}

class ExpenseViewModel(app: Application) : AndroidViewModel(app) {
    private val db = AppDb.get(app)
    private val dao = db.dao()
    private val pendingDao = db.pending()
    private val prefs = app.getSharedPreferences("app", Context.MODE_PRIVATE)

    val expenses: StateFlow<List<Expense>> =
        dao.all().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Payments caught from notifications, waiting for review. */
    val pending: StateFlow<List<Pending>> =
        pendingDao.all().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    var tab by mutableStateOf(Tab.DAY)
        private set
    var selectedDate: LocalDate by mutableStateOf(LocalDate.now())
        private set
    var month: YearMonth by mutableStateOf(YearMonth.now())
        private set

    /** Pictures and payments waiting to be reviewed, one sheet at a time. */
    private val queue = mutableStateListOf<Draft>()
    val draft: Draft? get() = queue.firstOrNull()

    /** Size of the current batch, so the sheet can show "2 / 5". */
    var batchSize by mutableIntStateOf(0)
        private set
    val batchPosition: Int get() = batchSize - queue.size + 1

    var importing by mutableStateOf(false)
        private set

    /** Lines read from transaction-list screenshots, waiting to be ticked and added. */
    var statement by mutableStateOf<List<StatementItem>?>(null)
        private set

    /** One-line notices for the snackbar. */
    val messages = MutableSharedFlow<String>(extraBufferCapacity = 4)

    /** Fires after each save so the screen can play its little celebration. */
    val saved = MutableSharedFlow<Long>(extraBufferCapacity = 1)

    var update by mutableStateOf<UpdateState>(UpdateState.Idle)
        private set
    var downloadProgress by mutableFloatStateOf(0f)
        private set
    private var downloadJob: Job? = null

    var storage by mutableStateOf(0 to 0L)
        private set

    init {
        viewModelScope.launch(Dispatchers.IO) {
            // Expenses saved before duplicate checks existed get their hash now (from the
            // untouched file, so it matches the original picture)…
            dao.missingHashes().forEach { e ->
                e.imagePath?.let { p -> ImageStore.sha256(File(p))?.let { dao.setHash(e.id, it) } }
            }
            // …and only then are big old pictures shrunk, once.
            if (!prefs.getBoolean("shrunk-webp", false)) {
                val saved = ImageStore.shrinkOld(app)
                prefs.edit().putBoolean("shrunk-webp", true).apply()
                if (saved > 200_000) messages.tryEmit("Compressed old receipts — freed ${ImageStore.formatSize(saved)}")
            }
            ImageStore.removeOrphans(app, dao.imagePaths().toSet())
            refreshStorage()
        }
        checkForUpdate(quiet = true)
    }

    fun showTab(t: Tab) {
        if (t == Tab.MONTH && tab == Tab.DAY) month = YearMonth.from(selectedDate)
        tab = t
    }

    fun selectDate(d: LocalDate) {
        selectedDate = d
    }

    fun openDay(d: LocalDate) {
        selectedDate = d
        month = YearMonth.from(d)
        tab = Tab.DAY
    }

    fun shiftMonth(by: Long) {
        val m = month.plusMonths(by)
        if (!m.isAfter(YearMonth.now())) month = m
    }

    // ---------- adding ----------

    /**
     * Copies pictures in (compressed), reads them, and sorts them:
     *  - the same picture as one already saved (same original bytes) is dropped;
     *  - a transaction LIST is split into its lines, each checked against what is already
     *    saved on that day (see [statement]);
     *  - a single receipt or slip goes into the review queue with its guesses filled in;
     *  - anything else (no payment in it) is dropped with a message, nothing is saved.
     */
    fun enqueue(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            importing = true
            var dupes = 0
            var failed = 0
            var unrelated = 0
            var error: String? = null
            val added = mutableListOf<Draft>()
            val rows = mutableListOf<StatementRow>()
            withContext(Dispatchers.IO) {
                val seen = HashSet(dao.hashes())
                queue.mapNotNullTo(seen) { it.hash }
                for (uri in uris) try {
                    val img = ImageStore.import(getApplication(), uri)
                    if (img == null) { failed++; continue }
                    if (!seen.add(img.hash)) {
                        File(img.path).delete()
                        dupes++
                        continue
                    }
                    val scan = ReceiptReader.scan(getApplication(), img.path)
                    val list = StatementParser.parse(scan.lines)
                    val single = ReceiptReader.parse(scan.text)
                    when {
                        list.isNotEmpty() -> {
                            // Rows without a date header take the date printed elsewhere, or today.
                            val fallback = single.date ?: LocalDate.now()
                            rows += list.map { if (it.date == null) it.copy(date = fallback) else it }
                            File(img.path).delete()
                        }
                        single.looksLikePayment ->
                            added += Draft(imagePath = ImageStore.keep(img.path), hash = img.hash, scanned = single)
                        else -> {
                            File(img.path).delete()
                            unrelated++
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    // One bad picture must not close the app; say what happened instead.
                    failed++
                    error = (e.cause ?: e).toString().take(200)
                }
                cleanCameraCache()
            }
            val (items, incoming) = withContext(Dispatchers.IO) {
                runCatching { checkRows(rows) }.getOrElse { e -> error = e.toString().take(160); emptyList<StatementItem>() to 0 }
            }
            importing = false
            addToQueue(added)
            val notes = buildList {
                if (dupes > 0) add(if (dupes == 1) "1 picture was already added — skipped" else "$dupes pictures were already added — skipped")
                if (unrelated > 0) add(if (unrelated == 1) "That picture isn't a receipt or payment — not added" else "$unrelated pictures aren't receipts or payments — not added")
                if (failed > 0) add(if (failed == 1) "1 picture couldn't be opened" else "$failed pictures couldn't be opened")
                error?.let { add("Error: $it") }
                if (items.isNotEmpty() && items.none { !it.alreadySaved }) {
                    add("All ${items.size} payments in the list are already saved" + if (incoming > 0) " ($incoming incoming skipped)" else "")
                }
            }
            if (items.any { !it.alreadySaved }) statement = items
            if (notes.isNotEmpty()) messages.tryEmit(notes.joinToString(" · "))
        }
    }

    /**
     * Drops incoming money and lines repeated across overlapping screenshots, then marks each
     * line already saved when that day has an expense of the same amount. Two 26 ฿ rides on
     * one day with one saved: one is marked saved, the other is new.
     */
    private suspend fun checkRows(rows: List<StatementRow>): Pair<List<StatementItem>, Int> {
        val incoming = rows.count { it.incoming }
        val unique = rows.filter { !it.incoming }.distinctBy { listOf(it.date, it.time, it.amountSatang, it.name) }
        val savedCount = mutableMapOf<Pair<Long, Long>, Int>()
        val items = unique.mapIndexed { i, r ->
            val day = r.date!!.toEpochDay()
            val key = day to r.amountSatang
            val left = savedCount.getOrPut(key) { dao.amountsOn(day).count { it == r.amountSatang } }
            savedCount[key] = left - 1
            StatementItem(
                key = i,
                date = r.date,
                time = r.time,
                name = r.name.ifBlank { "Payment" },
                amountSatang = r.amountSatang,
                category = r.category ?: Category.OTHER,
                alreadySaved = left > 0,
            )
        }.sortedWith(compareByDescending<StatementItem> { it.date }.thenByDescending { it.time })
        return items to incoming
    }

    /** Adds the ticked lines of a transaction list. */
    fun saveStatement(chosen: List<StatementItem>) {
        val all = statement ?: return
        statement = null
        if (chosen.isEmpty()) return
        viewModelScope.launch {
            runCatching { dao.insertAll(chosen.map {
                Expense(
                    amountSatang = it.amountSatang,
                    category = it.category.name,
                    epochDay = it.date.toEpochDay(),
                    note = listOfNotNull(it.name, it.time).joinToString(" · "),
                )
            }) }.onFailure { messages.tryEmit("Couldn't save: $it") }
        }
        saved.tryEmit(chosen.sumOf { it.amountSatang })
        val skipped = all.count { it.alreadySaved && it !in chosen }
        messages.tryEmit("Added ${chosen.size}" + if (skipped > 0) " · skipped $skipped already saved" else "")
        val latest = chosen.maxOf { it.date }
        selectedDate = latest
        month = YearMonth.from(latest)
    }

    fun closeStatement() {
        statement = null
    }

    /** Puts every waiting notification payment into the review queue. */
    fun reviewPending() {
        val inQueue = queue.mapNotNullTo(HashSet()) { it.pendingId }
        addToQueue(pending.value.filter { it.id !in inQueue }.map { p ->
            Draft(
                imagePath = null,
                pendingId = p.id,
                prefill = Prefill(
                    amountSatang = p.amountSatang,
                    date = LocalDate.ofEpochDay(p.epochDay),
                    category = p.category?.let { Category.of(it) },
                    note = p.merchant,
                    source = p.app,
                ),
            )
        })
    }

    private fun addToQueue(drafts: List<Draft>) {
        if (drafts.isEmpty()) return
        if (queue.isEmpty()) batchSize = 0
        batchSize += drafts.size
        queue.addAll(drafts)
    }

    fun startManual() {
        if (queue.isEmpty()) addToQueue(listOf(Draft(imagePath = null)))
    }

    /** Skips the item on screen and moves on to the next one. */
    fun skipDraft() {
        val d = queue.removeFirstOrNull() ?: return
        discard(d)
    }

    /** Stops the batch. Pictures are dropped; notification payments stay waiting for later. */
    fun cancelAll() {
        val left = queue.toList()
        queue.clear()
        viewModelScope.launch(Dispatchers.IO) { left.forEach { d -> d.imagePath?.let { File(it).delete() } } }
        val pics = left.count { it.imagePath != null }
        if (left.size > 1 && pics > 0) messages.tryEmit("Stopped — $pics pictures not added")
    }

    private fun discard(d: Draft) {
        viewModelScope.launch(Dispatchers.IO) {
            d.imagePath?.let { File(it).delete() }
            d.pendingId?.let { pendingDao.delete(it) }
        }
    }

    fun save(amountSatang: Long, category: Category, date: LocalDate, note: String) {
        val d = queue.removeFirstOrNull() ?: return
        viewModelScope.launch {
            dao.insert(
                Expense(
                    amountSatang = amountSatang,
                    category = category.name,
                    epochDay = date.toEpochDay(),
                    note = note,
                    imagePath = d.imagePath,
                    imageHash = d.hash,
                )
            )
            d.pendingId?.let { pendingDao.delete(it) }
            refreshStorage()
        }
        saved.tryEmit(amountSatang)
        selectedDate = date
        month = YearMonth.from(date)
    }

    fun delete(e: Expense) {
        viewModelScope.launch { dao.delete(e) }
    }

    fun restore(e: Expense) {
        viewModelScope.launch { dao.insert(e) }
    }

    /** Removes the receipt image once a delete can no longer be undone. */
    fun purgeImage(e: Expense) {
        val p = e.imagePath ?: return
        viewModelScope.launch(Dispatchers.IO) {
            File(p).delete()
            refreshStorage()
        }
    }

    fun refreshStorage() {
        viewModelScope.launch(Dispatchers.IO) { storage = ImageStore.usage(getApplication()) }
    }

    private fun cleanCameraCache() {
        File(getApplication<Application>().cacheDir, "camera").listFiles()?.forEach { it.delete() }
    }

    // ---------- notifications ----------

    fun notificationAccess(): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(getApplication()).contains(getApplication<Application>().packageName)

    // ---------- updates ----------

    fun checkForUpdate(quiet: Boolean = false) {
        if (update is UpdateState.Checking || update is UpdateState.Downloading) return
        viewModelScope.launch {
            if (!quiet) update = UpdateState.Checking
            update = runCatching { Updater.check() }.fold(
                onSuccess = { r -> if (r != null) UpdateState.Available(r) else if (quiet) UpdateState.Idle else UpdateState.UpToDate },
                onFailure = { e -> if (quiet) UpdateState.Idle else UpdateState.Failed(e.message ?: "Couldn't reach the update server.") },
            )
        }
    }

    fun downloadUpdate() {
        val r = when (val s = update) {
            is UpdateState.Available -> s.release
            is UpdateState.Failed -> return checkForUpdate()
            else -> return
        }
        downloadProgress = 0f
        update = UpdateState.Downloading(r)
        downloadJob = viewModelScope.launch {
            update = runCatching { Updater.download(getApplication(), r) { downloadProgress = it } }.fold(
                onSuccess = { UpdateState.Ready(r, it) },
                onFailure = {
                    if (it is CancellationException) UpdateState.Idle
                    else UpdateState.Failed(it.message ?: "Download failed.")
                },
            )
        }
    }

    fun dismissUpdate() {
        downloadJob?.cancel()
        update = UpdateState.Idle
    }
}
