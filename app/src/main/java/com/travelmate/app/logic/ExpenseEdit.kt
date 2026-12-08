package com.travelmate.app.logic

import com.travelmate.app.data.Expense

/** Editing a saved expense: the same form, prefilled. The id, the date and the receipt photo stay; no database change. */
object ExpenseEdit {
    /**
     * The expense after the edit. The home-currency value saved the day it was entered is kept unless the amount or the
     * currency changed (then it is worked out again at today's rates). The date never changes.
     */
    fun updated(
        old: Expense, title: String, amountMinor: Long, currency: String, categoryLabel: String?, paidBy: String,
        participants: String, business: Boolean, payment: String, ledgerStored: String, home: String, rates: Map<String, Double>,
    ): Expense {
        val sameMoney = old.amountMinor == amountMinor && old.currency.equals(currency, true) && old.homeMinor != null && old.homeCurrency.equals(home, true)
        return old.copy(
            title = title.trim().ifEmpty { "Expense" }, amountMinor = amountMinor, currency = currency,
            category = categoryLabel ?: Insights.categorize(title).label, paidBy = paidBy.trim().ifEmpty { "Me" },
            participants = participants, business = business, payment = payment, ledger = ledgerStored,
            homeMinor = if (sameMoney) old.homeMinor else Insights.freeze(amountMinor, currency, home, rates),
            homeCurrency = if (sameMoney) old.homeCurrency else home,
        )
    }

    /** The category to keep when the form has none picked: a settlement keeps its own label, anything else is guessed again from the words. */
    fun keepCategory(old: Expense, picked: Cat?): String? = picked?.label ?: if (Cat.fromLabel(old.category) == null) old.category else null
}
