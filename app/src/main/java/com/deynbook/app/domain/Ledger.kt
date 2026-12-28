package com.deynbook.app.domain

/**
 * What a customer owes, and how old that debt is.
 *
 * Payments are not tied to the debts they pay. The age of a debt is worked out
 * instead by spending the payments against the debts oldest first, which needs no
 * extra table and keeps the whole rule in one testable place.
 */
object Ledger {

    fun balanceCents(entries: List<LedgerEntry>): Long =
        entries.filterNot { it.isVoided }.sumOf { entry ->
            when (entry.type) {
                EntryType.DEBT -> entry.amountCents
                EntryType.PAYMENT -> -entry.amountCents
                EntryType.SALE -> 0L
            }
        }

    /** The debts still not covered, oldest first. */
    fun outstandingDebts(entries: List<LedgerEntry>): List<OutstandingDebt> {
        val live = entries.filterNot { it.isVoided }
        var paidSoFar = live.filter { it.type == EntryType.PAYMENT }.sumOf { it.amountCents }

        return live.filter { it.type == EntryType.DEBT }
            // The id breaks ties, so two debts in the same millisecond keep a fixed order.
            .sortedWith(compareBy({ it.createdAt }, { it.id }))
            .mapNotNull { debt ->
                val covered = minOf(paidSoFar, debt.amountCents)
                paidSoFar -= covered
                val remaining = debt.amountCents - covered
                if (remaining > 0) OutstandingDebt(debt, remaining) else null
            }
    }

    /** When the oldest debt still owed was taken on, or null when nothing is owed. */
    fun oldestUnpaidAt(entries: List<LedgerEntry>): Long? =
        outstandingDebts(entries).firstOrNull()?.entry?.createdAt

    /** How much is owed past its due date. */
    fun overdueCents(entries: List<LedgerEntry>, now: Long): Long =
        outstandingDebts(entries)
            .filter { outstanding -> outstanding.entry.dueAt?.let { it < now } == true }
            .sumOf { it.remainingCents }
}
