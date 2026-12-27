package app.expensetracker.ocr

import android.content.Context
import android.net.Uri
import app.expensetracker.model.Category
import app.expensetracker.model.Currency
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File
import java.time.LocalDate
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/**
 * Reads a receipt photo or a bank-transfer screenshot on the device and guesses
 * the amount, the date and a category. Every guess is only a suggestion: the
 * person confirms or corrects it before saving.
 */
object ReceiptReader {

    /**
     * [looksLikePayment] is false for pictures that are not a receipt or a payment (a photo,
     * a chat, a random screen): no amount, or a stray number with nothing money-like around it.
     */
    data class Result(
        val amountSatang: Long?, val date: LocalDate?, val category: Category?, val looksLikePayment: Boolean,
        /** Where on the picture the amount, category and date were read from (empty when unknown). */
        val marks: List<Mark> = emptyList(),
        /** What stays the same on this shop's slips, so a category you chose can be remembered for it. */
        val shopKeys: List<String> = emptyList(),
        /** Who was paid, as printed on the slip (null when it could not be read). */
        val payee: String? = null,
        /** The time of payment, "21:04". */
        val time: String? = null,
        /** The bank or wallet the slip came from, e.g. "TrueMoney" or "Krungsri". */
        val app: String? = null,
    )

    enum class MarkKind { AMOUNT, CATEGORY, DATE }

    /** The text a value was read from, in picture pixels; [imageW] and [imageH] are the picture's size. */
    data class Mark(val kind: MarkKind, val left: Int, val top: Int, val right: Int, val bottom: Int, val imageW: Int, val imageH: Int)

    /** Everything the recogniser found: the full text, each line with its position, and the picture size. */
    data class Scan(val text: String, val lines: List<OcrLine>, val width: Int = 0, val height: Int = 0)

    suspend fun scan(context: Context, path: String): Scan = withContext(Dispatchers.Default) {
        runCatching {
            val image = InputImage.fromFilePath(context, Uri.fromFile(File(path)))
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            try {
                suspendCancellableCoroutine { cont ->
                    recognizer.process(image)
                        .addOnSuccessListener { t ->
                            val lines = t.textBlocks.flatMap { b -> b.lines }.mapNotNull { l ->
                                l.boundingBox?.let { r -> OcrLine(l.text, r.left, r.top, r.right, r.bottom) }
                            }
                            cont.resume(Scan(t.text, lines, image.width, image.height))
                        }
                        .addOnFailureListener { cont.resume(Scan("", emptyList())) }
                }
            } finally {
                recognizer.close()
            }
        }.getOrDefault(Scan("", emptyList()))
    }

    private val moneyCue = Regex("""฿|บาท|\bTHB\b|\bbaht\b|\bKs\b|\bMMK\b|\bkyats?\b|ကျပ်""", RegexOption.IGNORE_CASE)
    private val ksWord = Regex("""\bks\b""")
    /** ฿ is often read as a B (or ß) stuck to the number: "B 499.03". */
    private val signAsLetter = Regex("""(?<![a-z0-9])[bß]\s?(?=\d)""")

    private fun hasKey(low: String) =
        amountKeys.any { low.contains(it) } || ksWord.containsMatchIn(low) || signAsLetter.containsMatchIn(low)

    /**
     * Like [parse] for the text, but first looks at where things sit on the picture: a slip
     * lists labels in one column and values in another, so the value of "Total amount" is the
     * number on the same row, not whatever line follows the label in the text.
     */
    fun parse(scan: Scan, currency: Currency = Currency.THB): Result {
        val byText = parse(scan.text, currency)
        val lines = scan.lines.map { it.copy(text = fixDigits(it.text)) }
        val chosen = amountOnRow(lines, currency) ?: prominentAmount(lines, currency)
        val result = if (chosen == null) byText else byText.copy(amountSatang = chosen, looksLikePayment = true)
        return result.copy(
            marks = marksFor(scan, lines, result), shopKeys = shopKeys(lines),
            payee = payee(lines), time = timeOf(lines, result.date), app = appOf(scan.text),
        )
    }

    // ---- more fields: who was paid, the time and the bank or wallet ----

    private val appNames = listOf(
        "truemoney" to "TrueMoney", "true money" to "TrueMoney", "krungsri" to "Krungsri", "กรุงศรี" to "Krungsri", "kma" to "Krungsri",
        "k plus" to "K PLUS", "kplus" to "K PLUS", "kasikorn" to "K PLUS", "scb easy" to "SCB Easy", "scb" to "SCB Easy",
        "bualuang" to "Bualuang", "krungthai" to "Krungthai NEXT", "ttb touch" to "ttb", "ttb" to "ttb",
        "mymo" to "GSB MyMo", "kbzpay" to "KBZPay", "kbz pay" to "KBZPay", "wave pay" to "Wave Pay", "wavepay" to "Wave Pay",
        "cb pay" to "CB Pay", "aya pay" to "AYA Pay", "grabpay" to "GrabPay", "line pay" to "LINE Pay", "shopeepay" to "ShopeePay",
        "promptpay" to "PromptPay",
    )

    /** The wallet or bank the slip is from. A named wallet wins over the generic "PromptPay" rail. */
    internal fun appOf(text: String): String? {
        val low = text.lowercase()
        val hit = appNames.filter { (k, _) -> Regex("(?<![a-z])" + Regex.escape(k) + "(?![a-z])").containsMatchIn(low) }.map { it.second }
        return hit.firstOrNull { it != "PromptPay" } ?: hit.firstOrNull()
    }

    private val timeRe = Regex("""(?<![\d:])([01]?\d|2[0-3]):([0-5]\d)(?::[0-5]\d)?(?![\d:])""")

    /** "21:04": the time printed with the date, otherwise any time on the slip. */
    internal fun timeOf(lines: List<OcrLine>, date: LocalDate?): String? {
        val withDate = date?.let { d -> lines.firstOrNull { findDate(it.text) == d && timeRe.containsMatchIn(it.text) } }
        val line = withDate ?: lines.firstOrNull { timeRe.containsMatchIn(it.text) } ?: return null
        val m = timeRe.find(line.text) ?: return null
        return "%02d:%s".format(m.groupValues[1].toInt(), m.groupValues[2])
    }

    /** The value that goes with a label: on the same row to its right, or on the line just below it. */
    private fun valueOf(lines: List<OcrLine>, label: OcrLine): OcrLine? =
        lines.filter { it !== label && kotlin.math.abs(it.centerY - label.centerY) <= label.height * 0.8 && it.left >= label.right - label.height }
            .minByOrNull { it.left }
            ?: lines.filter { it !== label && it.top >= label.bottom - 2 && it.top - label.bottom <= label.height * 2.5 && it.left < label.right }
                .minByOrNull { it.top }

    private val payeeLabel = Regex(
        """(?i)^(to|pay(ing)?\s+to|paid\s+to|merchant|payee|receiver|recipient|shop|store|biller)$|^(ผู้รับเงิน|ผู้รับ|ร้านค้า|ชื่อร้าน|ไปยัง|ถึง)$"""
    )

    /** Who was paid: the value of a "To / Merchant / Receiver" row, else the name above the paid-to account. */
    internal fun payee(lines: List<OcrLine>): String? {
        fun clean(t: String) = t.trim().trimEnd('*', ' ', ':').trim()
        fun ok(t: String) = t.length in 3..48 && t.count { it.isLetter() } >= 3 && t.count { it.isDigit() } <= t.length / 2
        lines.filter { payeeLabel.matches(it.text.trim().trimEnd(':').trim()) }.forEach { label ->
            valueOf(lines, label)?.let { clean(it.text) }?.takeIf(::ok)?.let { return it }
        }
        val masked = lines.sortedBy { it.top }.filter { l ->
            l.text.split(Regex("""\s+""")).any { t -> maskedToken.matches(t) && t.any { it.isDigit() } && t.any { it in "Xx*" } }
        }
        if (masked.size >= 2) {
            lines.filter { it.top < masked.last().top }.maxByOrNull { it.top }?.let { clean(it.text) }
                ?.takeIf { t -> ok(t) && t.count { it.isLetter() && it.code < 128 } >= 3 }?.let { return it }
        }
        return null
    }

    private val maskedToken = Regex("""^[\dXx*\-]{6,}$""")
    private val ref1Label = Regex("""(?i)^ref\.?\s?1$""")
    private fun keyOf(text: String) = text.lowercase().filter { it.isLetterOrDigit() || it == '*' }

    /**
     * Ways to recognise the shop a slip was paid to. The paying-to account is the last masked number
     * on the slip (the one above it is your own), the name is the line just above it, and a "Ref 1"
     * value is printed per shop by some wallets. Your own account is never used.
     */
    internal fun shopKeys(lines: List<OcrLine>): List<String> {
        val keys = mutableListOf<String>()
        val masked = lines.sortedBy { it.top }.flatMap { l ->
            l.text.split(Regex("""\s+""")).filter { t -> maskedToken.matches(t) && t.any { it.isDigit() } && t.any { it in "Xx*" } }.map { l to it }
        }
        if (masked.size >= 2) {
            val (line, token) = masked.last()
            keys += "acct:" + keyOf(token)
            lines.filter { it.top < line.top }.maxByOrNull { it.top }
                ?.takeIf { above -> above.text.count { it.isLetter() && it.code < 128 } >= 3 }
                ?.let { keys += "name:" + keyOf(it.text) }
        }
        lines.filter { ref1Label.matches(it.text.trim()) }.forEach { label ->
            lines.firstOrNull { it !== label && kotlin.math.abs(it.centerY - label.centerY) <= label.height * 0.8 && it.left > label.right }
                ?.let { keyOf(it.text) }?.takeIf { it.length >= 6 }?.let { keys += "ref1:$it" }
        }
        return keys
    }

    /** The lines the amount, category and date were read from, so the screen can point at them. */
    private fun marksFor(scan: Scan, lines: List<OcrLine>, r: Result): List<Mark> {
        if (scan.width <= 0 || scan.height <= 0) return emptyList()
        fun mark(kind: MarkKind, l: OcrLine?) = l?.let { Mark(kind, it.left, it.top, it.right, it.bottom, scan.width, scan.height) }
        return listOfNotNull(
            r.amountSatang?.let { a -> mark(MarkKind.AMOUNT, lines.filter { l -> numbers(l.text).any { it.satang == a } }.maxByOrNull { it.height }) },
            r.category?.let { c -> mark(MarkKind.CATEGORY, lines.firstOrNull { findCategory(it.text) == c }) },
            r.date?.let { d -> mark(MarkKind.DATE, lines.firstOrNull { findDate(it.text) == d }) },
        )
    }

    /**
     * Payment screens print the amount much bigger than anything else. When no "Total" label
     * gives the amount, the biggest amount-shaped text on the picture is taken.
     */
    internal fun prominentAmount(lines: List<OcrLine>, currency: Currency): Long? {
        if (lines.size < 4) return null
        val median = lines.map { it.height }.sorted()[lines.size / 2]
        return lines.filter { it.height >= median * 1.4 }
            .sortedWith(compareByDescending<OcrLine> { it.height }.thenBy { it.top })
            .firstNotNullOfOrNull { l ->
                numbers(l.text).filter { it.formatted && it.satang in 1..currency.plausibleMax }.maxByOrNull { it.satang }
            }?.satang
    }

    private val strongLabel = Regex(
        """(?i)\b(total\s+amount|grand\s+total|amount\s+paid|amount\s+due|total\s+paid|net\s+total|total)\b|ยอดรวม|ยอดชำระ|จำนวนเงินรวม|ยอดสุทธิ|စုစုပေါင်း|ကျသင့်ငွေ"""
    )
    private val weakLabel = Regex("""(?i)\bamount\b|จำนวนเงิน|ยอด""")

    internal fun amountOnRow(lines: List<OcrLine>, currency: Currency): Long? {
        fun valueFor(label: OcrLine): Cand? {
            val sameLine = numbers(label.text).filter { it.formatted }
            val others = lines.filter { it !== label && kotlin.math.abs(it.centerY - label.centerY) <= label.height * 0.8 && it.left >= label.left + (label.right - label.left) / 3 }
                .sortedBy { it.left }
                .flatMap { numbers(it.text) }
            return (others + sameLine).filter { it.satang in 1..currency.plausibleMax }
                .let { c -> c.firstOrNull { it.formatted } ?: c.firstOrNull { !it.looksLikeYear() } }
        }
        fun best(label: Regex) = lines.filter { label.containsMatchIn(it.text) }
            .sortedByDescending { it.centerY } // the total is at the bottom of a receipt
            .firstNotNullOfOrNull { valueFor(it) }
        return (best(strongLabel) ?: best(weakLabel))?.satang
    }

    /**
     * Amounts in a rounded font come out of the recogniser with letters for digits: "54.OO" for
     * "54.00", "54.0O", "1,25O.00", or a comma for the point ("54,00"). Inside something that
     * is shaped like an amount, those letters are put back as digits.
     */
    internal fun fixDigits(text: String): String = amountShaped.replace(text) { m ->
        m.value.map { c ->
            when (c) { 'O', 'o', 'Q', 'D' -> '0'; 'I', 'l' -> '1'; else -> c }
        }.joinToString("").let { fixed ->
            // "54,00": a comma followed by exactly two digits at the end is the decimal point.
            Regex("""^(\d+),(\d{2})$""").replace(fixed, "$1.$2")
        }
    }

    // digits (with thousands commas), then a point or comma and two digit-like characters, as a whole word
    private val amountShaped = Regex("""(?<![\w.,])\d[\d,OoQDIl]*[.,][0-9OoQDIl]{2}(?![\w])""")

    fun parse(rawText: String, currency: Currency = Currency.THB): Result {
        val text = fixDigits(rawText)
        val amount = findAmount(text, currency)
        val date = findDate(text)
        val keyed = text.lines().any { l -> hasKey(l.lowercase()) }
        return Result(amount, date, findCategory(text), amount != null && (keyed || date != null || moneyCue.containsMatchIn(text)))
    }

    // ---- amount ----

    private class Cand(val satang: Long, val formatted: Boolean)

    private val amountKeys = listOf(
        "amount", "total", "thb", "baht", "฿", "บาท", "จำนวน", "ยอด", "grand", "net", "paid", "pay",
        "mmk", "kyat", "ကျပ်", "စုစုပေါင်း", "ကျသင့်ငွေ", "ပေးချေ",
    )
    private val numRe = Regex("""(?<![\d.,])(\d{1,3}(?:,\d{3})+|\d{1,7})(\.\d{2})?(?![\d,]|\.\d)""")

    /** Order and transaction IDs such as "APF261208193326P3043J52": long, with letters and digits mixed. */
    private fun idTokenAt(line: String, index: Int): Boolean {
        var a = index
        var b = index
        while (a > 0 && !line[a - 1].isWhitespace()) a--
        while (b < line.length && !line[b].isWhitespace()) b++
        val token = line.substring(a, b)
        if (token.length < 10) return false
        if (currencyPrefixed.matches(token)) return false // "THB1,250.00"
        return token.count { it.isLetter() } >= 3 && token.count { it.isDigit() } >= 3
    }

    /** ฿, THB, Ks or a lone B (the usual misreading of ฿) right in front of a number. */
    private val moneySignBefore = Regex("""(?:฿|THB|MMK|Ks\.?|(?<![A-Za-z0-9])[Bß])\s?$""", RegexOption.IGNORE_CASE)

    private val currencyPrefixed = Regex("""(?i)(?:THB|MMK|Ks|฿|B)[\d.,]+""")

    private fun numbers(line: String): List<Cand> = numRe.findAll(line).mapNotNull { m ->
        if (idTokenAt(line, m.range.first)) return@mapNotNull null
        val before = line.getOrNull(m.range.first - 1)
        val after = line.getOrNull(m.range.last + 1)
        // Skip parts of times (12:40) and dates (04/12/2026).
        if (before == ':' || after == ':' || before == '/' || after == '/') return@mapNotNull null
        if (after == '-' || (before == '-' && line.getOrNull(m.range.first - 2)?.isDigit() == true)) return@mapNotNull null
        val whole = m.groupValues[1].replace(",", "").toLongOrNull() ?: return@mapNotNull null
        val cents = m.groupValues[2].removePrefix(".").toLongOrNull() ?: 0L
        val signed = moneySignBefore.containsMatchIn(line.substring(0, m.range.first))
        Cand(whole * 100 + cents, m.groupValues[2].isNotEmpty() || m.groupValues[1].contains(',') || signed)
    }.toList()

    private fun Cand.looksLikeYear() = !formatted && satang % 100 == 0L && (satang / 100) in 1990..2600

    private fun findAmount(text: String, currency: Currency): Long? {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val keyed = mutableListOf<Cand>()
        lines.forEachIndexed { i, line ->
            val low = line.lowercase()
            if (hasKey(low)) {
                keyed += numbers(line)
                lines.getOrNull(i + 1)?.let { keyed += numbers(it) }
            }
        }
        val all = lines.flatMap { numbers(it) }
        return (keyed.filter { it.formatted && it.satang > 0 }.maxByOrNull { it.satang }
            ?: keyed.filter { it.satang in 1..currency.plausibleMax && !it.looksLikeYear() }.maxByOrNull { it.satang }
            ?: all.filter { it.formatted && it.satang > 0 }.maxByOrNull { it.satang })?.satang
    }

    // ---- date ----

    private val months = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
    private val numDate = Regex("""\b(\d{1,2})[/.\-](\d{1,2})[/.\-](\d{2,4})\b""")
    private val wordDate = Regex("""\b(\d{1,2})\s*([A-Za-z]{3})[a-z]*\.?,?\s*(\d{2,4})\b""")

    /** Accepts 2026, 26, Thai Buddhist-era 2569 and 69. */
    internal fun year(raw: String): Int {
        var y = raw.toInt()
        if (raw.length <= 2) {
            val nowYY = LocalDate.now().year % 100
            y = if (y <= nowYY + 1) 2000 + y else 2500 + y - 543
        }
        if (y > 2400) y -= 543
        return y
    }

    private fun findDate(text: String): LocalDate? {
        val today = LocalDate.now()
        val found = buildList {
            numDate.findAll(text).forEach { m ->
                runCatching { add(LocalDate.of(year(m.groupValues[3]), m.groupValues[2].toInt(), m.groupValues[1].toInt())) }
            }
            wordDate.findAll(text).forEach { m ->
                val mi = months.indexOf(m.groupValues[2].lowercase())
                if (mi >= 0) runCatching { add(LocalDate.of(year(m.groupValues[3]), mi + 1, m.groupValues[1].toInt())) }
            }
        }
        return found.firstOrNull { !it.isAfter(today) && it.isAfter(today.minusYears(2)) }
    }

    // ---- category ----

    private val categoryKeys: List<Pair<Category, List<String>>> = listOf(
        Category.TRANSPORT to listOf("grab", "bolt", "bts", "mrt", "taxi", "airport rail", "ptt", "shell", "bangchak", "esso", "caltex", "parking", "rabbit",
            "แท็กซี่", "ที่จอดรถ", "น้ำมัน", "ทางด่วน", "รถไฟฟ้า", "ปตท", "วินมอเตอร์ไซค์"),
        Category.FOOD to listOf("restaurant", "cafe", "café", "coffee", "starbucks", "kfc", "mcdonald", "food", "foodpanda", "lineman", "line man", "7-eleven", "7-11", "noodle", "bakery", "pizza", "sushi",
            "สุกี้", "หมูกระทะ", "หมูทะ", "ชาบู", "ปิ้งย่าง", "บุฟเฟ่ต์", "ร้านอาหาร", "อาหาร", "ก๋วยเตี๋ยว", "ข้าว", "กาแฟ", "คาเฟ่", "ชานม", "ส้มตำ", "ไก่ทอด", "เบเกอรี่", "ขนม", "เซเว่น"),
        Category.SHOPPING to listOf("lotus", "lotus's", "big c", "bigc", "city mart", "citymart", "tops", "makro", "shopee", "lazada", "central", "uniqlo", "watsons", "boots", "ikea", "mall",
            "เซ็นทรัล", "โลตัส", "แม็คโคร", "บิ๊กซี", "ห้างสรรพสินค้า"),
        Category.BILLS to listOf("ais", "true", "dtac", "electric", "electricity", "mea", "pea", "water", "internet", "insurance", "bill", "mpt", "ooredoo", "mytel",
            "ค่าไฟ", "ค่าน้ำ", "ค่าเน็ต", "เอไอเอส", "ประกัน"),
        Category.HEALTH to listOf("hospital", "clinic", "pharmacy", "dental", "spa", "massage", "onsen",
            "โรงพยาบาล", "คลินิก", "ร้านยา", "ทันตกรรม", "สปา", "นวด"),
        Category.FUN to listOf("cinema", "major", "netflix", "spotify", "steam", "game", "concert", "ticket"),
    )

    /** Thai without tone marks and with one short-i shape: what the scanner misreads most ("บีกซี" for "บิ๊กซี"). */
    private fun toneless(t: String) = t.filter { it !in '\u0E47'..'\u0E4E' }.map { if (it in '\u0E34'..'\u0E37') '\u0E34' else it }.joinToString("")

    fun findCategory(text: String): Category? {
        val low = text.lowercase()
        categoryKeys.firstOrNull { (_, keys) ->
            keys.any { Regex("(?<![a-z])" + Regex.escape(it) + "(?![a-z])").containsMatchIn(low) }
        }?.let { return it.first }
        val bare = toneless(low)
        // Short words would turn into other words without their marks (ข้าว, rice, into ขาว, white).
        return categoryKeys.firstOrNull { (_, keys) ->
            keys.any { k -> k.any { it in '\u0E01'..'\u0E2E' } && toneless(k).let { it.length >= 5 && it in bare } }
        }?.first
    }
}
