package com.deynbook.app.data

import com.deynbook.app.domain.EntryType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StandingTest {

    private val customer = Customer(
        id = "c1",
        name = "Test Customer",
        phone = "612345678",
        createdAt = 0,
        creditLimitCents = 5_000,
    )

    private fun entry(
        type: EntryType,
        cents: Long,
        at: Long,
        dueAt: Long? = null,
        voidedAt: Long? = null,
    ) = Entry(
        id = "e" + at,
        customerId = customer.id,
        type = type,
        amountCents = cents,
        note = "",
        createdAt = at,
        dueAt = dueAt,
        voidedAt = voidedAt,
    )

    @Test
    fun `a row keeps the customer and the worked out balance together`() {
        val standing = Standing.of(
            customer,
            listOf(entry(EntryType.DEBT, 4_000, 1), entry(EntryType.PAYMENT, 1_000, 2)),
            now = 10,
        )
        assertEquals(customer, standing.customer)
        assertEquals(3_000L, standing.balanceCents)
    }

    @Test
    fun `it reports when the oldest unpaid debt was taken on`() {
        val standing = Standing.of(customer, listOf(entry(EntryType.DEBT, 4_000, 7)), now = 10)
        assertEquals(7L, standing.oldestUnpaidAt)
    }

    @Test
    fun `a settled customer has nothing outstanding`() {
        val standing = Standing.of(
            customer,
            listOf(entry(EntryType.DEBT, 4_000, 1), entry(EntryType.PAYMENT, 4_000, 2)),
            now = 10,
        )
        assertEquals(0L, standing.balanceCents)
        assertNull(standing.oldestUnpaidAt)
        assertEquals(0L, standing.overdueCents)
    }

    @Test
    fun `it reports debt that is past its due date`() {
        val standing = Standing.of(
            customer,
            listOf(entry(EntryType.DEBT, 4_000, 1, dueAt = 5)),
            now = 10,
        )
        assertEquals(4_000L, standing.overdueCents)
    }

    @Test
    fun `a voided entry changes nothing`() {
        val standing = Standing.of(
            customer,
            listOf(entry(EntryType.DEBT, 4_000, 1, voidedAt = 2)),
            now = 10,
        )
        assertEquals(0L, standing.balanceCents)
        assertNull(standing.oldestUnpaidAt)
    }

    @Test
    fun `a customer with no entries stands at zero`() {
        val standing = Standing.of(customer, emptyList(), now = 10)
        assertEquals(0L, standing.balanceCents)
        assertNull(standing.oldestUnpaidAt)
        assertEquals(0L, standing.overdueCents)
    }
}
