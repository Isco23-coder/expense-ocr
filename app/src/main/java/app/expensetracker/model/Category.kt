package app.expensetracker.model

/** Expense categories. Stored in the database by [name], so never rename an entry. */
enum class Category(val label: String) {
    FOOD("Food"),
    TRANSPORT("Transport"),
    SHOPPING("Shopping"),
    BILLS("Bills"),
    HEALTH("Health"),
    FUN("Fun"),
    OTHER("Other");

    companion object {
        fun of(key: String): Category = entries.firstOrNull { it.name == key } ?: OTHER
    }
}
