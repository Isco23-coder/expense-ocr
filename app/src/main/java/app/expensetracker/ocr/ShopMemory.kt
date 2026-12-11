package app.expensetracker.ocr

import android.content.Context
import app.expensetracker.model.Category

/**
 * Remembers which category you gave a shop, so the next slip from the same shop comes with it
 * already chosen. A shop is recognised by what stays the same on its slips: the paying-to account,
 * the reference a shop prints on every slip, or a name the scanner can read. Everything stays on
 * the phone.
 */
object ShopMemory {
    private fun prefs(context: Context) = context.getSharedPreferences("shops", Context.MODE_PRIVATE)

    /** Remembers [category] for each of [keys]. "Other" means no choice was made, so it is not kept. */
    fun learn(context: Context, keys: List<String>, category: Category) {
        if (keys.isEmpty() || category == Category.OTHER) return
        prefs(context).edit().apply { keys.forEach { putString(it, category.name) } }.apply()
    }

    /** The category remembered for the first of [keys] that is known, if any. */
    fun recall(context: Context, keys: List<String>): Category? {
        val p = prefs(context)
        return keys.firstNotNullOfOrNull { k -> p.getString(k, null)?.let { n -> Category.entries.firstOrNull { it.name == n } } }
    }

    /** A reading with the remembered category put in, when this shop is known. */
    fun apply(context: Context, r: ReceiptReader.Result): ReceiptReader.Result =
        recall(context, r.shopKeys)?.let { r.copy(category = it) } ?: r

    fun count(context: Context): Int = prefs(context).all.size

    fun clear(context: Context) { prefs(context).edit().clear().apply() }
}
