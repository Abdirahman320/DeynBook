package com.deynbook.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class ReportTest {

    private val range = DateRange(startMillis = 100, endMillis = 200)

    private fun entry(type: EntryType, cents: Long, at: Long, voidedAt: Long? = null) =
        LedgerEntry("e" + at + type.name, type, cents, at, null, voidedAt)

    @Test
    fun `each kind of entry is counted on its own line`() {
        val totals = Report.totals(
            listOf(
                entry(EntryType.SALE, 1_000, 100),
                entry(EntryType.SALE, 500, 150),
                entry(EntryType.PAYMENT, 2_000, 150),
                entry(EntryType.DEBT, 3_000, 199),
            ),
            range,
        )
        assertEquals(1_500L, totals.salesCents)
        assertEquals(2_000L, totals.paymentsCents)
        assertEquals(3_000L, totals.newDebtCents)
    }

    @Test
    fun `cash in is what the shop actually took`() {
        val totals = Report.totals(
            listOf(
                entry(EntryType.SALE, 1_000, 100),
                entry(EntryType.PAYMENT, 2_000, 100),
                entry(EntryType.DEBT, 9_000, 100),
            ),
            range,
        )
        assertEquals(3_000L, totals.netCashInCents)
    }

    @Test
    fun `entries outside the period are ignored`() {
        val totals = Report.totals(
            listOf(
                entry(EntryType.SALE, 1_000, 99),
                entry(EntryType.SALE, 1_000, 200),
                entry(EntryType.SALE, 700, 100),
            ),
            range,
        )
        assertEquals(700L, totals.salesCents)
    }

    @Test
    fun `voided entries are ignored`() {
        val totals = Report.totals(
            listOf(entry(EntryType.SALE, 1_000, 100, voidedAt = 150)),
            range,
        )
        assertEquals(0L, totals.salesCents)
    }

    @Test
    fun `an empty book reports zero and not an error`() {
        val totals = Report.totals(emptyList(), range)
        assertEquals(0L, totals.salesCents)
        assertEquals(0L, totals.paymentsCents)
        assertEquals(0L, totals.newDebtCents)
        assertEquals(0L, totals.netCashInCents)
    }
}
