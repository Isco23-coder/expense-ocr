package app.expensetracker.notify

import app.expensetracker.model.Category
import app.expensetracker.model.Currency
import app.expensetracker.ocr.ReceiptReader

/**
 * Turns a bank or wallet notification into a payment, or null when it is not money going
 * out (money received, OTP codes, promotions…). Works on Thai and English wording.
 */
object PaymentParser {

    /** Apps whose notifications are read. Matched by package name. */
    private val apps = mapOf(
        "com.kasikorn.retail.mbanking.wap" to "K PLUS",
        "th.co.truemoney.wallet" to "TrueMoney",
        "com.krungsri.kma" to "Krungsri",
    )
    private val appHints = listOf(
        "kasikorn" to "K PLUS", "truemoney" to "TrueMoney", "krungsri" to "Krungsri",
        // Myanmar wallets and banks, matched loosely on the package name.
        "kbz" to "KBZPay", "wavemoney" to "Wave Pay", "wavepay" to "Wave Pay",
        "ayapay" to "AYA Pay", "cbpay" to "CB Pay", "uabpay" to "UAB Pay",
    )
    private val kyatApps = setOf("KBZPay", "Wave Pay", "AYA Pay", "CB Pay", "UAB Pay")

    fun appName(pkg: String): String? =
        apps[pkg] ?: appHints.firstOrNull { pkg.contains(it.first) }?.second

    /** Which wallet a payment app's notifications belong to. */
    fun currencyOf(appName: String): Currency = if (appName in kyatApps) Currency.MMK else Currency.THB

    /** Burmese digits ၀-၉ written as 0-9, so amounts read the same. */
    internal fun asciiDigits(text: String): String =
        text.map { if (it in '၀'..'၉') '0' + (it - '၀') else it }.joinToString("")

    data class Payment(val amountSatang: Long, val merchant: String, val category: Category?)

    private val ignore = listOf("otp", "รหัส", "password", "เข้าสู่ระบบ", "log in", "login", "โปรโมชั่น", "promotion")
    private val incoming = listOf(
        "เงินเข้า", "รับเงิน", "รับโอน", "ได้รับ", "เงินโอนเข้า", "คืนเงิน", "received", "deposit", "incoming",
        "refund", "cashback", "money in", "ငွေဝင်", "လက်ခံရရှိ", "ပြန်အမ်း",
    )
    private val outgoing = listOf(
        "ชำระ", "จ่าย", "โอน", "ถอน", "หัก", "ซื้อ", "เงินออก", "สแกน", "เติมเงิน",
        "paid", "payment", "pay ", "transfer", "withdraw", "debit", "spent", "purchase", "money out", "top up", "top-up",
        "ငွေလွှဲ", "ပေးချေ", "ငွေထုတ်", "ဝယ်ယူ", "ငွေထွက်",
    )
    private val balance = listOf("คงเหลือ", "ยอดเงิน", "balance", "avail", "available", "လက်ကျန်")

    private val baht = Regex(
        """(?:฿|THB)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)|([0-9][0-9,]*(?:\.[0-9]{1,2})?)\s*(?:บาท|บ\.|THB|฿)""",
        RegexOption.IGNORE_CASE,
    )
    private val kyat = Regex(
        """(?:\bKs\.?|MMK)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)|([0-9][0-9,]*(?:\.[0-9]{1,2})?)\s*(?:\bKs\b|MMK|kyats?|ကျပ်)""",
        RegexOption.IGNORE_CASE,
    )
    private val merchantRe = Regex(
        """(?:ให้กับ|ให้|ไปยัง|ไปที่|ที่ร้าน|ร้าน|to|at)\s*[:：]?\s*([^\n,|]{2,40})""",
        RegexOption.IGNORE_CASE,
    )

    fun parse(raw: String, currency: Currency = Currency.THB): Payment? {
        val amountRe = if (currency == Currency.MMK) kyat else baht
        val text = asciiDigits(raw)
        val low = text.lowercase()
        if (ignore.any { low.contains(it) }) return null
        if (incoming.any { low.contains(it) }) return null
        if (outgoing.none { low.contains(it) }) return null

        val amount = amountRe.findAll(text).firstNotNullOfOrNull { m ->
            val before = low.substring((m.range.first - 18).coerceAtLeast(0), m.range.first)
            if (balance.any { before.contains(it) }) return@firstNotNullOfOrNull null
            val raw = (m.groups[1] ?: m.groups[2])!!.value.replace(",", "")
            raw.toBigDecimalOrNull()?.movePointRight(2)?.toLong()?.takeIf { it > 0 }
        } ?: return null

        val merchant = merchantRe.find(text)?.groupValues?.get(1)
            ?.replace(amountRe, "")?.trim()?.trimEnd('.', ' ')
            .orEmpty()
        return Payment(amount, merchant, ReceiptReader.findCategory(text))
    }
}
