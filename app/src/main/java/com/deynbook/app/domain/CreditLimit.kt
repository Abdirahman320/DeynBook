package com.deynbook.app.domain

/** How much more a customer may owe. A limit of zero means no limit at all. */
object CreditLimit {

    fun wouldExceed(balanceCents: Long, newDebtCents: Long, limitCents: Long): Boolean =
        limitCents > 0 && balanceCents + newDebtCents > limitCents

    /** The room left before the limit, or null when the customer has no limit. */
    fun remainingCents(balanceCents: Long, limitCents: Long): Long? =
        if (limitCents <= 0) null else (limitCents - balanceCents).coerceAtLeast(0)
}
