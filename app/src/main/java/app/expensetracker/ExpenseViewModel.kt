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
    val pendingId: Long? = null,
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
            if (!prefs.getBoolean("shrunk", false)) {
                val saved = ImageStore.shrinkOld(app)
                prefs.edit().putBoolean("shrunk", true).apply()
                if (saved > 1_000_000) messages.tryEmit("Compressed old receipts — freed ${ImageStore.formatSize(saved)}")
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
     * Copies pictures in (compressed) and queues them for review. A picture whose original
     * bytes match one already saved, or one already in this batch, is dropped as a duplicate.
     */
    fun enqueue(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            importing = true
            var dupes = 0
            var failed = 0
            val added = mutableListOf<Draft>()
            withContext(Dispatchers.IO) {
                val seen = HashSet(dao.hashes())
                queue.mapNotNullTo(seen) { it.hash }
                for (uri in uris) {
                    val img = ImageStore.import(getApplication(), uri)
                    if (img == null) { failed++; continue }
                    if (!seen.add(img.hash)) {
                        File(img.path).delete()
                        dupes++
                    } else {
                        added += Draft(imagePath = img.path, hash = img.hash)
                    }
                }
                cleanCameraCache()
            }
            importing = false
            addToQueue(added)
            val notes = buildList {
                if (dupes > 0) add(if (dupes == 1) "1 picture was already added — skipped" else "$dupes pictures were already added — skipped")
                if (failed > 0) add(if (failed == 1) "1 picture couldn't be opened" else "$failed pictures couldn't be opened")
            }
            if (notes.isNotEmpty()) messages.tryEmit(notes.joinToString(" · "))
        }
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
