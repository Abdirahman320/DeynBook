package com.deynbook.app.data

import com.deynbook.app.domain.CustomerInput
import kotlinx.coroutines.flow.Flow
import java.util.UUID

/** The screens talk to this class, so they do not need to know that Room is behind it. */
class CustomerRepository(private val dao: CustomerDao) {

    fun observeCustomers(search: String): Flow<List<CustomerWithBalance>> =
        dao.observeWithBalance(search.trim())

    suspend fun addCustomer(name: String, phone: String) {
        dao.insert(
            Customer(
                id = UUID.randomUUID().toString(),
                name = CustomerInput.cleanName(name),
                phone = CustomerInput.cleanPhone(phone),
                createdAt = System.currentTimeMillis(),
            )
        )
    }
}
