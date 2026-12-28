package com.deynbook.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LedgerTest {

    private var clock = 1_000L

    /** Each call moves the clock on, so entries are created in the order written. */
    private fun entry(
        type: EntryType,
        cents: Long,
        dueAt: Long? = null,
        voidedAt: Long? = null,
    ) = LedgerEntry(
        id = "e" + clock,
        type = type,
        amountCents = cents,
        createdAt = clock++,
        dueAt = dueAt,
        voidedAt = voidedAt,
    )

    @Test
    fun `a balance is debts minus payments`() {
        val entries = listOf(
            entry(EntryType.DEBT, 5_000),
            entry(EntryType.PAYMENT, 2_000),
        )
        assertEquals(3_000L, Ledger.balanceCents(entries))
    }

    @Test
    fun `a cash sale does not change what a customer owes`() {
        assertEquals(0L, Ledger.balanceCents(listOf(entry(EntryType.SALE, 1_250))))
    }

    @Test
    fun `a voided entry is left out of the balance`() {
        val entries = listOf(
            entry(EntryType.DEBT, 5_000),
            entry(EntryType.DEBT, 9_900, voidedAt = 2_000L),
        )
        assertEquals(5_000L, Ledger.balanceCents(entries))
    }

    @Test
    fun `paying more than is owed leaves the customer in credit`() {
        val entries = listOf(
            entry(EntryType.DEBT, 1_000),
            entry(EntryType.PAYMENT, 1_500),
        )
        assertEquals(-500L, Ledger.balanceCents(entries))
    }

    @Test
    fun `payments are counted against the oldest debt first`() {
        val first = entry(EntryType.DEBT, 1_000)
        val second = entry(EntryType.DEBT, 3_000)
        val outstanding = Ledger.outstandingDebts(
            listOf(first, second, entry(EntryType.PAYMENT, 1_000)),
        )
        assertEquals(1, outstanding.size)
        assertEquals(second.id, outstanding.single().entry.id)
        assertEquals(3_000L, outstanding.single().remainingCents)
    }

    @Test
    fun `a payment can cover part of a debt`() {
        val debt = entry(EntryType.DEBT, 3_000)
        val outstanding = Ledger.outstandingDebts(listOf(debt, entry(EntryType.PAYMENT, 1_200)))
        assertEquals(debt.id, outstanding.single().entry.id)
        assertEquals(1_800L, outstanding.single().remainingCents)
    }

    @Test
    fun `nothing is outstanding once every debt is paid`() {
        val entries = listOf(
            entry(EntryType.DEBT, 1_000),
            entry(EntryType.DEBT, 2_000),
            entry(EntryType.PAYMENT, 3_000),
        )
        assertEquals(emptyList<OutstandingDebt>(), Ledger.outstandingDebts(entries))
        assertNull(Ledger.oldestUnpaidAt(entries))
    }

    @Test
    fun `the oldest unpaid debt gives the age of the balance`() {
        val old = entry(EntryType.DEBT, 1_000)
        val entries = listOf(old, entry(EntryType.DEBT, 2_000))
        assertEquals(old.createdAt, Ledger.oldestUnpaidAt(entries))
    }

    @Test
    fun `a debt is overdue only after its due date has passed`() {
        val entries = listOf(entry(EntryType.DEBT, 4_000, dueAt = 10_000L))
        assertEquals(0L, Ledger.overdueCents(entries, now = 9_999L))
        assertEquals(4_000L, Ledger.overdueCents(entries, now = 10_001L))
    }

    @Test
    fun `a debt with no due date is never overdue`() {
        val entries = listOf(entry(EntryType.DEBT, 4_000))
        assertEquals(0L, Ledger.overdueCents(entries, now = Long.MAX_VALUE))
    }

    @Test
    fun `a paid debt stops being overdue`() {
        val entries = listOf(
            entry(EntryType.DEBT, 4_000, dueAt = 10_000L),
            entry(EntryType.PAYMENT, 4_000),
        )
        assertEquals(0L, Ledger.overdueCents(entries, now = 99_999L))
    }

    @Test
    fun `a voided payment stops covering a debt`() {
        val entries = listOf(
            entry(EntryType.DEBT, 4_000),
            entry(EntryType.PAYMENT, 4_000, voidedAt = 50_000L),
        )
        assertEquals(4_000L, Ledger.balanceCents(entries))
        assertEquals(4_000L, Ledger.outstandingDebts(entries).single().remainingCents)
    }
}
