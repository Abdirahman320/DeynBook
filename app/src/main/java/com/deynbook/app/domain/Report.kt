package com.deynbook.app.domain

/** What happened over one period. */
data class PeriodTotals(
    val salesCents: Long,
    val paymentsCents: Long,
    val newDebtCents: Long,
) {
    /** The money that actually came into the till: sales plus payments collected. */
    val netCashInCents: Long get() = salesCents + paymentsCents
}

object Report {

    fun totals(entries: List<LedgerEntry>, range: DateRange): PeriodTotals {
        val counted = entries.filterNot { it.isVoided }.filter { it.createdAt in range }
        fun sumOf(type: EntryType) = counted.filter { it.type == type }.sumOf { it.amountCents }

        return PeriodTotals(
            salesCents = sumOf(EntryType.SALE),
            paymentsCents = sumOf(EntryType.PAYMENT),
            newDebtCents = sumOf(EntryType.DEBT),
        )
    }
}
