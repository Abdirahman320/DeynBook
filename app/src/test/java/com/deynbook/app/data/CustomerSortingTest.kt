package com.deynbook.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class CustomerSortingTest {

    private fun standing(name: String, balance: Long, oldest: Long?) = CustomerStanding(
        customer = Customer(id = name, name = name, phone = "", createdAt = 0),
        balanceCents = balance,
        oldestUnpaidAt = oldest,
        overdueCents = 0,
    )

    private val axmed = standing("Axmed", 1_000, 300)
    private val hodan = standing("hodan", 9_000, 100)
    private val cali = standing("Cali", -500, null)

    private fun names(sort: CustomerSort) =
        CustomerSorting.apply(listOf(axmed, hodan, cali), sort).map { it.customer.name }

    @Test
    fun `by name ignores capital letters`() {
        assertEquals(listOf("Axmed", "Cali", "hodan"), names(CustomerSort.NAME))
    }

    @Test
    fun `highest debt comes first`() {
        assertEquals(listOf("hodan", "Axmed", "Cali"), names(CustomerSort.HIGHEST_DEBT))
    }

    @Test
    fun `oldest debt comes first and settled customers go last`() {
        assertEquals(listOf("hodan", "Axmed", "Cali"), names(CustomerSort.OLDEST_DEBT))
    }

    @Test
    fun `an empty list sorts to an empty list`() {
        assertEquals(
            emptyList<CustomerStanding>(),
            CustomerSorting.apply(emptyList(), CustomerSort.NAME),
        )
    }
}
