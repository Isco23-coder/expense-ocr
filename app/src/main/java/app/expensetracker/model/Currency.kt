package app.expensetracker.model

/**
 * The two wallets. Each one is a separate book: its own expenses, no conversion between them.
 * Amounts are stored in hundredths of the currency (satang, or pyas) so sums stay exact.
 */
enum class Currency(
    val code: String,
    /** Put in front of an amount. */
    val prefix: String,
    /** Shown on its own, e.g. in a badge. */
    val symbol: String,
    val label: String,
    val country: String,
    /** Most a single receipt can plausibly be, in hundredths: stops stray numbers being read as the total. */
    val plausibleMax: Long,
) {
    THB("THB", "฿", "฿", "Baht", "Thailand", 10_000_000L),
    MMK("MMK", "Ks ", "Ks", "Kyat", "Myanmar", 1_000_000_000L);

    companion object {
        fun of(code: String?): Currency = entries.firstOrNull { it.code == code } ?: THB
    }
}
