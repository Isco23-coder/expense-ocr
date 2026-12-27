package app.expensetracker

import app.expensetracker.ocr.ScanLog
import app.expensetracker.statement.PdfText
import app.expensetracker.statement.PdfReview
import app.expensetracker.statement.PdfLedger
import app.expensetracker.statement.PdfImportState
import app.expensetracker.statement.LedgerMatcher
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
import app.expensetracker.data.paidTime
import app.expensetracker.data.ImageStore
import app.expensetracker.data.Pending
import android.content.Intent
import app.expensetracker.backup.Backup
import app.expensetracker.export.shareFile
import app.expensetracker.importer.Draft
import app.expensetracker.importer.PictureImporter
import app.expensetracker.importer.Prefill
import app.expensetracker.importer.RefundedSaved
import app.expensetracker.importer.StatementItem
import app.expensetracker.importer.StatementMatcher
import app.expensetracker.ocr.ReceiptReader
import app.expensetracker.ocr.ShopMemory
import app.expensetracker.model.Category
import app.expensetracker.model.Currency
import app.expensetracker.ui.Money
import app.expensetracker.update.UpdateState
import app.expensetracker.update.Updater
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Tab { DAY, MONTH }

class ExpenseViewModel(app: Application) : AndroidViewModel(app) {
    private val db = AppDb.get(app)
    private val dao = db.dao()
    private val pendingDao = db.pending()
    private val prefs = app.getSharedPreferences("app", Context.MODE_PRIVATE)
    private val importer = PictureImporter(app)

    /**
     * The wallet on screen. Wallets are separate books: everything below (expenses, pending
     * payments, duplicate checks, exports) only sees the current one. A fresh install has none
     * yet and asks first; an install that already has data is the Baht wallet.
     */
    var profile by mutableStateOf(Currency.of(prefs.getString("profile", null)))
        private set
    var needsSetup by mutableStateOf(!prefs.contains("profile") && !prefs.contains("shrunk-1200"))
        private set
    private val profileFlow = MutableStateFlow(profile)

    init {
        Money.currency = profile
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val expenses: StateFlow<List<Expense>> =
        profileFlow.flatMapLatest { dao.all(it.code) }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Payments caught from notifications, waiting for review. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val pending: StateFlow<List<Pending>> =
        profileFlow.flatMapLatest { pendingDao.all(it.code) }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** This month's total in each wallet, for the switcher. */
    fun monthTotals(): Flow<Map<Currency, Long>> {
        val m = YearMonth.now()
        return dao.totals(m.atDay(1).toEpochDay(), m.atEndOfMonth().toEpochDay())
            .map { rows -> rows.associate { Currency.of(it.profile) to it.total } }
    }

    /** Opens a wallet. Pictures still waiting for review belong to the one they were taken in, so they are dropped. */
    fun switchProfile(c: Currency) {
        if (c == profile && !needsSetup) return
        needsSetup = false
        prefs.edit().putString("profile", c.code).apply()
        if (c != profile) {
            if (queue.isNotEmpty()) cancelAll()
            statement = null
            closePdf()
            profile = c
            Money.currency = c
            profileFlow.value = c
        }
    }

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
    /** Per day, how many payments in the picture were paid straight back (shown in the import summary). */
    var statementRefunds by mutableStateOf<Map<LocalDate, Int>>(emptyMap())
        private set
    /** What the person should know about the picture: unread lines, refunds without a payment. */
    var statementWarnings by mutableStateOf<List<String>>(emptyList())
        private set
    /** Saved expenses the picture shows as refunded. */
    var statementStillSaved by mutableStateOf<List<RefundedSaved>>(emptyList())
        private set

    /** The statement PDF being imported, or null. */
    var pdf by mutableStateOf<PdfImportState?>(null)
        private set
    private var pdfBytes: ByteArray? = null
    private var pdfJob: Job? = null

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
            if (!prefs.getBoolean("shrunk-1200", false)) {
                val saved = ImageStore.shrinkOld(app)
                prefs.edit().putBoolean("shrunk-1200", true).apply()
                if (saved > 50_000) messages.tryEmit("Compressed old receipts — freed ${ImageStore.formatSize(saved)}")
            }
            ImageStore.removeOrphans(app, dao.imagePaths().toSet())
            refreshStorage()
            backfillDetails(app)
        }
        checkForUpdate(quiet = true)
    }

    /**
     * Slips saved before the reader knew the shop, time and bank are read again, once, from their
     * stored pictures. Only empty fields are filled; the amount, category, date and your notes stay.
     */
    private suspend fun backfillDetails(context: Application) {
        if (prefs.getBoolean("details-1190", false)) return
        var filled = 0
        dao.unreadDetails().forEach { e ->
            val path = e.imagePath ?: return@forEach
            if (!File(path).isFile) return@forEach
            val r = ReceiptReader.parse(ReceiptReader.scan(context, path), Currency.of(e.profile))
            if (r.time != null || r.app != null || (e.note.isBlank() && r.payee != null)) {
                dao.setDetails(e.id, r.time, r.app, r.payee ?: "")
                filled++
            }
        }
        prefs.edit().putBoolean("details-1190", true).apply()
        if (filled > 0) messages.tryEmit("Read the shop, time or bank on $filled saved slips")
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

    /** Takes pictures in (see [PictureImporter]) and routes them to the right sheet. */
    fun enqueue(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            importing = true
            val batch = withContext(Dispatchers.IO) {
                val known = HashSet(dao.hashes()).apply { queue.mapNotNullTo(this) { it.hash } }
                importer.import(uris, known, profile).also { cleanCameraCache() }
            }
            val matched = withContext(Dispatchers.IO) {
                runCatching { StatementMatcher.match(batch.rows) { day -> dao.savedOn(day, profile.code).map { StatementMatcher.Saved(it.amountSatang, it.paidTime(), it.id, it.note) } } }
                    .onFailure { batch.lastError = it.toString().take(200) }
                    .getOrDefault(StatementMatcher.Result(emptyList(), 0))
            }
            importing = false
            addToQueue(batch.drafts)
            if (matched.items.any { !it.alreadySaved } || matched.stillSaved.isNotEmpty()) {
                statementRefunds = matched.refundedByDay
                statementStillSaved = matched.stillSaved
                statementWarnings = importWarnings(batch, matched)
                statement = matched.items
            }
            importSummary(batch, matched)?.let { messages.tryEmit(it) }
        }
    }

    private fun importWarnings(b: PictureImporter.Batch, m: StatementMatcher.Result): List<String> = buildList {
        val unread = StatementMatcher.unread(b.unread, b.rows)
        if (unread.isNotEmpty()) add("Couldn't read the amount at ${unread.joinToString(", ")}. Add it by hand, or take the screenshot again.")
        if (m.loose.isNotEmpty()) add("No payment of the same amount was found for: ${m.loose.joinToString("; ")}. Part of a payment may have been refunded.")
    }

    private fun importSummary(b: PictureImporter.Batch, m: StatementMatcher.Result): String? = buildList {
        fun plural(n: Int, one: String, many: String) = if (n == 1) one else many.replace("#", "$n")
        if (b.duplicates > 0) add(plural(b.duplicates, "1 picture was already added — skipped", "# pictures were already added — skipped"))
        if (b.unrelated > 0) add(plural(b.unrelated, "That picture isn't a receipt or payment — not added", "# pictures aren't receipts or payments — not added"))
        if (b.failed > 0) add(plural(b.failed, "1 picture couldn't be opened", "# pictures couldn't be opened"))
        b.lastError?.let { add("Error: $it") }
        val sheet = m.items.any { !it.alreadySaved } || m.stillSaved.isNotEmpty()
        if (!sheet) addAll(importWarnings(b, m))
        if (b.rows.isNotEmpty() && m.items.isEmpty() && m.refundedByDay.isEmpty() && !sheet && b.lastError == null) add("The list only shows money coming in, so nothing was added")
        if (m.items.isEmpty() && m.refundedByDay.isNotEmpty() && m.stillSaved.isEmpty()) add("Every payment in the list was refunded, so nothing was added")
        if (m.items.isNotEmpty() && m.items.all { it.alreadySaved } && m.stillSaved.isEmpty()) {
            add("All ${m.items.size} payments in the list are already saved" + if (m.incoming > 0) " (${m.incoming} incoming skipped)" else "")
        }
    }.takeIf { it.isNotEmpty() }?.joinToString(" · ")

    /** Adds the ticked lines of a transaction list and removes the refunded expenses that were marked. */
    fun saveStatement(chosen: List<StatementItem>, remove: Set<Long>) {
        val all = statement ?: return
        statement = null
        val skipped = all.count { it.alreadySaved && it !in chosen }
        applyImport(
            chosen.map {
                Expense(
                    amountSatang = it.amountSatang, category = it.category.name, epochDay = it.date.toEpochDay(),
                    note = listOfNotNull(it.name, it.time).joinToString(" · "), time = it.time, profile = profile.code,
                )
            },
            remove, if (skipped > 0) "skipped $skipped already saved" else null,
        )
    }

    /** Saves and removes together, or changes nothing, and only then says so. */
    private fun applyImport(add: List<Expense>, remove: Set<Long>, extra: String?) {
        if (add.isEmpty() && remove.isEmpty()) return
        viewModelScope.launch {
            val gone = runCatching { dao.byIds(remove.toList()).also { dao.apply(add, it) } }.getOrElse {
                messages.tryEmit("Nothing was changed: $it")
                return@launch
            }
            gone.forEach { purgeImage(it) }
            if (add.isNotEmpty()) saved.tryEmit(add.sumOf { it.amountSatang })
            messages.tryEmit(listOfNotNull(
                if (add.isNotEmpty()) "Added ${add.size}" else null,
                if (gone.isNotEmpty()) "Removed ${gone.size} refunded" else null, extra,
            ).joinToString(" · "))
            add.maxOfOrNull { it.epochDay }?.let { selectedDate = LocalDate.ofEpochDay(it); month = YearMonth.from(selectedDate) }
        }
    }

    fun closeStatement() {
        statement = null
    }

    // ---------- statement PDF ----------

    /** Opens a statement file. It is held in memory only while it is being reviewed. */
    fun openPdf(uri: Uri) {
        if (needsSetup) return
        if (profile != Currency.THB) {
            pdf = PdfImportState.Failed("TrueMoney statements are in baht. Switch to the Baht wallet first, then import it again.")
            return
        }
        pdf = PdfImportState.Reading
        pdfJob?.cancel()
        pdfJob = viewModelScope.launch {
            val bytes = withContext(Dispatchers.IO) {
                runCatching { getApplication<Application>().contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
            }
            if (bytes == null) {
                pdf = PdfImportState.Failed("The file couldn't be opened. Save it to your phone and try again.")
                return@launch
            }
            pdfBytes = bytes
            readPdf(bytes, "")
        }
    }

    fun unlockPdf(password: String) {
        val bytes = pdfBytes ?: return closePdf()
        pdf = PdfImportState.Reading
        pdfJob?.cancel()
        pdfJob = viewModelScope.launch { readPdf(bytes, password) }
    }

    private suspend fun readPdf(bytes: ByteArray, password: String) {
        val app = getApplication<Application>()
        val book = profile.code
        val next = withContext(Dispatchers.IO) {
            try {
                val pages = PdfText.read(app, bytes, password)
                val ledger = PdfLedger.parse(pages)
                if (ledger.rows.isEmpty() || ledger.problems.isNotEmpty()) ScanLog.writeText(app, PdfLedger.maskedLayout(pages))
                if (ledger.rows.isEmpty()) PdfImportState.Failed(
                    if (pages.all { it.isEmpty() }) "This PDF is made of pictures, so its text can't be read exactly. Download the statement from the TrueMoney app instead."
                    else "No TrueMoney payment table was found in this PDF. If it is a TrueMoney statement, use Copy last scan in Settings and send it to the developer. Names and amounts are masked."
                ) else {
                    // A day of margin on both sides, for payments around midnight.
                    val from = ledger.rows.minOf { it.at }.toLocalDate().toEpochDay() - 1
                    val to = ledger.rows.maxOf { it.at }.toLocalDate().toEpochDay() + 1
                    val saved = dao.savedBetween(from, to, book).map { LedgerMatcher.Saved(it.amountSatang, it.epochDay, it.paidTime(), it.note, it.id) }
                    PdfImportState.Ready(PdfReview.of(ledger, saved, book))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: PdfText.PasswordNeeded) {
                PdfImportState.Password(wrong = password.isNotEmpty())
            } catch (e: Throwable) {
                PdfImportState.Failed("This PDF couldn't be read (${e.javaClass.simpleName}). Download it again and retry.")
            }
        }
        if (next !is PdfImportState.Password) pdfBytes = null
        pdf = next
    }

    /** Saves the ticked payments and removes the refunded ones that were marked. */
    fun savePdf(review: PdfReview, chosen: List<StatementItem>, remove: Set<Long>) {
        if (pdf == null) return
        closePdf()
        applyImport(chosen.map {
            Expense(
                amountSatang = it.amountSatang, category = it.category.name, epochDay = it.date.toEpochDay(),
                note = it.name, time = it.time, profile = review.profile,
            )
        }, remove, null)
    }

    fun closePdf() {
        pdfJob?.cancel()
        pdfBytes = null
        pdf = null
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
        // Several pictures at once are sorted by swiping cards instead of filling a form for each.
        if (!deckActive && queue.size > 1 && queue.all { it.imagePath != null }) {
            deckActive = true
            decisions.clear()
            deckKept = 0
            deckSkipped = 0
        }
    }

    // ---------- swipe deck ----------

    /** What was done with a card, so the last one can be taken back. */
    private class Decision(val draft: Draft, var expense: Expense?)

    private val decisions = ArrayDeque<Decision>()
    var deckActive by mutableStateOf(false)
        private set
    var deckKept by mutableIntStateOf(0)
        private set
    var deckSkipped by mutableIntStateOf(0)
        private set
    val deckCards: Int get() = queue.size
    val deckTotal: Int get() = batchSize
    val canUndoSwipe: Boolean get() = decisions.isNotEmpty()

    /** Keeps the card on top: saves it as an expense. */
    fun swipeKeep(amountSatang: Long, category: Category, date: LocalDate) {
        val d = queue.removeFirstOrNull() ?: return
        d.scanned?.let { ShopMemory.learn(getApplication(), it.shopKeys, category) }
        val e = Expense(
            amountSatang = amountSatang, category = category.name, epochDay = date.toEpochDay(), note = d.scanned?.payee ?: "",
            imagePath = d.imagePath, imageHash = d.hash, profile = profile.code,
            time = d.scanned?.time, app = d.scanned?.app,
        )
        val decision = Decision(d, e)
        decisions.addLast(decision)
        deckKept++
        viewModelScope.launch {
            val id = dao.insert(e)
            decision.expense = e.copy(id = id)
            refreshStorage()
        }
    }

    /** Skips the card on top. Its picture is only deleted when the deck is closed, so it can come back. */
    fun swipeSkip() {
        val d = queue.removeFirstOrNull() ?: return
        decisions.addLast(Decision(d, null))
        deckSkipped++
    }

    /** Takes back the last keep or skip and puts that card on top again. */
    fun undoSwipe() {
        val last = decisions.removeLastOrNull() ?: return
        val e = last.expense
        if (e != null) {
            deckKept--
            viewModelScope.launch { dao.delete(e); refreshStorage() }
        } else deckSkipped--
        queue.add(0, last.draft)
    }

    /** Ends the deck: skipped pictures are dropped and the screen moves to the newest kept day. */
    fun closeDeck() {
        val skipped = decisions.filter { it.expense == null }.map { it.draft }
        val kept = decisions.mapNotNull { it.expense }
        skipped.forEach { discard(it) }
        val left = queue.toList()
        queue.clear()
        viewModelScope.launch(Dispatchers.IO) { left.forEach { d -> d.imagePath?.let { File(it).delete() } } }
        decisions.clear()
        deckActive = false
        batchSize = 0
        if (kept.isNotEmpty()) {
            saved.tryEmit(kept.sumOf { it.amountSatang })
            val latest = kept.maxOf { it.epochDay }.let { LocalDate.ofEpochDay(it) }
            selectedDate = latest
            month = YearMonth.from(latest)
        }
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
        d.scanned?.let { ShopMemory.learn(getApplication(), it.shopKeys, category) }
        viewModelScope.launch {
            dao.insert(
                Expense(
                    amountSatang = amountSatang,
                    category = category.name,
                    epochDay = date.toEpochDay(),
                    note = note,
                    imagePath = d.imagePath,
                    imageHash = d.hash,
                    profile = profile.code,
                    time = d.scanned?.time, app = d.scanned?.app,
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

    // ---------- backup ----------

    private var backupBusy = false

    /** Writes the backup zip and hands the share sheet for it to [onReady]. */
    fun backup(onReady: (Intent) -> Unit) {
        if (backupBusy) return
        backupBusy = true
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val dir = File(getApplication<Application>().cacheDir, "exports").apply { mkdirs() }
                    dir.listFiles()?.forEach { it.delete() }
                    val file = File(dir, "SlipSnap-backup-${LocalDate.now()}.zip")
                    val made = Backup.write(file, dao.everything(), profile, Updater.currentVersion)
                    shareFile(getApplication(), file, "application/zip", "SlipSnap backup", "Save your backup") to made
                }
            }.onSuccess { (intent, made) ->
                onReady(intent)
                messages.tryEmit(
                    "Backup of ${made.expenses} expenses and ${made.pictures} pictures" +
                        if (made.missing > 0) " · ${made.missing} pictures were missing" else ""
                )
            }.onFailure { messages.tryEmit("Couldn't make the backup: ${(it.message ?: it.toString()).take(120)}") }
            backupBusy = false
        }
    }

    /** Adds what a backup file has and the app doesn't. Nothing is deleted or changed. */
    fun restore(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val existing = dao.everything()
                    val stream = getApplication<Application>().contentResolver.openInputStream(uri)
                        ?: throw Backup.BackupException("The file couldn't be opened")
                    stream.use { Backup.read(getApplication(), it, existing) }
                }
            }.onSuccess { r ->
                dao.insertAll(r.toAdd)
                refreshStorage()
                val byWallet = Currency.entries.mapNotNull { c ->
                    r.toAdd.count { it.profile == c.code }.takeIf { it > 0 }?.let { "${c.label} $it" }
                }
                messages.tryEmit(
                    if (r.toAdd.isEmpty()) "Nothing new: all ${r.duplicates} expenses were already here"
                    else "Restored ${r.toAdd.size} (${byWallet.joinToString(" · ")})" +
                        (if (r.duplicates > 0) " · ${r.duplicates} already here" else "") +
                        (if (r.missingPictures > 0) " · ${r.missingPictures} pictures missing" else "")
                )
            }.onFailure {
                messages.tryEmit(
                    if (it is Backup.BackupException) it.message ?: "Couldn't restore"
                    else "Couldn't read that file as a backup"
                )
            }
        }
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
                onFailure = { e -> if (quiet) UpdateState.Idle else UpdateState.Failed(Updater.explain(e)) },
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
                    else UpdateState.Failed(Updater.explain(it))
                },
            )
        }
    }

    fun dismissUpdate() {
        downloadJob?.cancel()
        update = UpdateState.Idle
    }
}
