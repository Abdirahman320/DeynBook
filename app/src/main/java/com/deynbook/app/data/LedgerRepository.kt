package com.deynbook.app.data

import com.deynbook.app.domain.CustomerInput
import com.deynbook.app.domain.DateRange
import com.deynbook.app.domain.EntryType
import com.deynbook.app.domain.Ledger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.util.UUID

/** A customer together with where their account stands right now. */
data class CustomerStanding(
    val customer: Customer,
    val balanceCents: Long,
    val oldestUnpaidAt: Long?,
    val overdueCents: Long,
) {
    val isOverdue: Boolean get() = overdueCents > 0
}

/** Works a standing out from rows. Kept apart from Room so it can be tested. */
object Standing {

    fun of(customer: Customer, entries: List<Entry>, now: Long): CustomerStanding {
        val ledger = entries.map { it.toLedgerEntry() }
        return CustomerStanding(
            customer = customer,
            balanceCents = Ledger.balanceCents(ledger),
            oldestUnpaidAt = Ledger.oldestUnpaidAt(ledger),
            overdueCents = Ledger.overdueCents(ledger, now),
        )
    }
}

/**
 * The one place the screens talk to. It reads rows and hands them to the domain,
 * and it is the only class that knows the clock.
 */
class LedgerRepository(
    private val customerDao: CustomerDao,
    private val entryDao: EntryDao,
    private val now: () -> Long = System::currentTimeMillis,
) {

    fun observeStandings(search: String): Flow<List<CustomerStanding>> =
        combine(
            customerDao.observeMatching(search.trim()),
            entryDao.observeAll(),
        ) { customers, entries ->
            val byCustomer = entries.groupBy { it.customerId }
            val at = now()
            customers.map { Standing.of(it, byCustomer[it.id].orEmpty(), at) }
        }

    fun observeStanding(customerId: String): Flow<CustomerStanding?> =
        combine(
            customerDao.observeById(customerId),
            entryDao.observeForCustomer(customerId),
        ) { customer, entries ->
            customer?.let { Standing.of(it, entries, now()) }
        }

    fun observeEntries(customerId: String): Flow<List<Entry>> =
        entryDao.observeForCustomer(customerId)

    fun observeRecentEntries(limit: Int): Flow<List<Entry>> = entryDao.observeRecent(limit)

    fun observeAllEntries(): Flow<List<Entry>> = entryDao.observeAll()

    /** Only the entries inside a report period, so a screen never filters by hand. */
    fun observeEntriesIn(range: DateRange): Flow<List<Entry>> =
        entryDao.observeAll().map { entries -> entries.filter { it.createdAt in range } }

    suspend fun addCustomer(name: String, phone: String) {
        customerDao.insert(
            Customer(
                id = UUID.randomUUID().toString(),
                name = CustomerInput.cleanName(name),
                phone = CustomerInput.cleanPhone(phone),
                createdAt = now(),
            )
        )
    }

    suspend fun setCreditLimit(customerId: String, limitCents: Long) {
        customerDao.setCreditLimit(customerId, limitCents)
    }

    /** Returns the id, so the screen can offer to undo this exact entry. */
    suspend fun addEntry(
        customerId: String?,
        type: EntryType,
        amountCents: Long,
        note: String,
        dueAt: Long?,
    ): String {
        val id = UUID.randomUUID().toString()
        entryDao.insert(
            Entry(
                id = id,
                customerId = customerId,
                type = type,
                amountCents = amountCents,
                note = note.trim(),
                createdAt = now(),
                dueAt = dueAt,
            )
        )
        return id
    }

    suspend fun deleteEntry(id: String) = entryDao.deleteById(id)

    suspend fun voidEntry(id: String) = entryDao.markVoided(id, now())
}
