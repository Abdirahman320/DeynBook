package com.deynbook.app.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/**
 * Stand-ins for Room, so a view model can be tested against the real repository and the
 * real money rules without a device.
 */
class FakeCustomerDao(initial: List<Customer> = emptyList()) : CustomerDao {

    val rows = MutableStateFlow(initial)

    override suspend fun insert(customer: Customer) {
        rows.value = rows.value + customer
    }

    override fun observeMatching(search: String): Flow<List<Customer>> = rows.map { list ->
        list.filter {
            search.isEmpty() ||
                it.name.contains(search, ignoreCase = true) ||
                it.phone.contains(search)
        }.sortedBy { it.name.lowercase() }
    }

    override fun observeById(id: String): Flow<Customer?> =
        rows.map { list -> list.firstOrNull { it.id == id } }

    override suspend fun setCreditLimit(id: String, limitCents: Long) {
        rows.value = rows.value.map {
            if (it.id == id) it.copy(creditLimitCents = limitCents) else it
        }
    }
}

class FakeEntryDao(initial: List<Entry> = emptyList()) : EntryDao {

    val rows = MutableStateFlow(initial)

    override suspend fun insert(entry: Entry) {
        rows.value = rows.value + entry
    }

    override suspend fun deleteById(id: String) {
        rows.value = rows.value.filterNot { it.id == id }
    }

    override suspend fun markVoided(id: String, voidedAt: Long) {
        rows.value = rows.value.map {
            if (it.id == id && it.voidedAt == null) it.copy(voidedAt = voidedAt) else it
        }
    }

    override fun observeForCustomer(customerId: String): Flow<List<Entry>> = rows.map { list ->
        list.filter { it.customerId == customerId }
            .sortedWith(compareByDescending<Entry> { it.createdAt }.thenByDescending { it.id })
    }

    override fun observeRecent(limit: Int): Flow<List<Entry>> = rows.map { list ->
        list.sortedWith(compareByDescending<Entry> { it.createdAt }.thenByDescending { it.id })
            .take(limit)
    }

    override fun observeAll(): Flow<List<Entry>> = rows
}
