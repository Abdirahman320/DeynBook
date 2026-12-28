package com.deynbook.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ShopTest {

    private fun standing(id: String, balance: Long, overdue: Long = 0) = CustomerStanding(
        customer = Customer(id = id, name = id, phone = "", createdAt = 0),
        balanceCents = balance,
        oldestUnpaidAt = if (balance > 0) 1L else null,
        overdueCents = overdue,
    )

    @Test
    fun `it separates what is owed from what is held in credit`() {
        val summary = Shop.summarise(
            listOf(
                standing("a", 4_000),
                standing("b", 2_000),
                standing("c", -1_500),
                standing("d", 0),
            ),
        )
        assertEquals(6_000L, summary.owedCents)
        assertEquals(2, summary.owedCount)
        assertEquals(1_500L, summary.creditCents)
        assertEquals(1, summary.creditCount)
    }

    @Test
    fun `a settled customer is counted on neither side`() {
        val summary = Shop.summarise(listOf(standing("a", 0)))
        assertEquals(0L, summary.owedCents)
        assertEquals(0, summary.owedCount)
        assertEquals(0, summary.creditCount)
    }

    @Test
    fun `overdue money is counted on its own`() {
        val summary = Shop.summarise(
            listOf(standing("a", 4_000, overdue = 4_000), standing("b", 2_000)),
        )
        assertEquals(4_000L, summary.overdueCents)
        assertEquals(1, summary.overdueCount)
    }

    @Test
    fun `an empty book summarises to zero`() {
        val summary = Shop.summarise(emptyList())
        assertEquals(0L, summary.owedCents)
        assertEquals(0L, summary.creditCents)
        assertEquals(0L, summary.overdueCents)
    }
}
