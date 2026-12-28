package com.deynbook.app.domain

/** A cash sale, a debt taken on, or a payment made. */
enum class EntryType { SALE, DEBT, PAYMENT }

/**
 * One line of the book as the money rules see it, with no Room or Android types,
 * so every rule can be tested on its own.
 */
data class LedgerEntry(
    val id: String,
    val type: EntryType,
    val amountCents: Long,
    val createdAt: Long,
    val dueAt: Long? = null,
    val voidedAt: Long? = null,
) {
    /** A voided line stays in the history but counts for nothing. */
    val isVoided: Boolean get() = voidedAt != null
}

/** A debt, and the part of it that payments have not covered yet. */
data class OutstandingDebt(
    val entry: LedgerEntry,
    val remainingCents: Long,
)
