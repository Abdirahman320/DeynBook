package com.deynbook.app.data

enum class CustomerSort { NAME, HIGHEST_DEBT, OLDEST_DEBT }

/**
 * Sorting happens here rather than in SQL: the age of a debt comes from the money rules,
 * and a shop's list is short enough that ordering it in memory costs nothing.
 */
object CustomerSorting {

    fun apply(standings: List<CustomerStanding>, sort: CustomerSort): List<CustomerStanding> =
        when (sort) {
            CustomerSort.NAME -> standings.sortedBy { it.customer.name.lowercase() }
            CustomerSort.HIGHEST_DEBT -> standings.sortedWith(
                compareByDescending<CustomerStanding> { it.balanceCents }
                    .thenBy { it.customer.name.lowercase() },
            )
            // A customer who owes nothing has no age, so they sit at the end.
            CustomerSort.OLDEST_DEBT -> standings.sortedWith(
                compareBy<CustomerStanding> { it.oldestUnpaidAt ?: Long.MAX_VALUE }
                    .thenBy { it.customer.name.lowercase() },
            )
        }
}
