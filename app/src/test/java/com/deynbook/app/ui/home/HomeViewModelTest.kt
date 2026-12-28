package com.deynbook.app.ui.home

import com.deynbook.app.MainDispatcherRule
import com.deynbook.app.data.Customer
import com.deynbook.app.data.Entry
import com.deynbook.app.data.FakeCustomerDao
import com.deynbook.app.data.FakeEntryDao
import com.deynbook.app.data.LedgerRepository
import com.deynbook.app.domain.EntryType
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val zone = ZoneId.of("Africa/Mogadishu")
    private val now = ZonedDateTime.of(2026, 12, 28, 15, 0, 0, 0, zone).toInstant().toEpochMilli()
    private val yesterday = now - 24 * 60 * 60 * 1000

    private val customer = Customer(id = "c1", name = "Test Customer", phone = "", createdAt = 0)

    private fun entry(id: String, type: EntryType, cents: Long, at: Long, voidedAt: Long? = null) =
        Entry("e" + id, customer.id, type, cents, "", at, null, voidedAt)

    private fun viewModel(entries: List<Entry>): HomeViewModel {
        val repository = LedgerRepository(
            customerDao = FakeCustomerDao(listOf(customer)),
            entryDao = FakeEntryDao(entries),
            now = { now },
        )
        return HomeViewModel(repository, zone) { now }
    }

    @Test
    fun `it shows what the shop is owed`() = runTest {
        val model = viewModel(listOf(entry("1", EntryType.DEBT, 4_000, yesterday)))
        backgroundScope.launch { model.state.collect {} }
        advanceUntilIdle()
        assertEquals(4_000L, model.state.value?.summary?.owedCents)
    }

    @Test
    fun `today's totals leave yesterday out`() = runTest {
        val model = viewModel(
            listOf(
                entry("1", EntryType.SALE, 1_000, yesterday),
                entry("2", EntryType.SALE, 700, now),
                entry("3", EntryType.PAYMENT, 300, now),
            ),
        )
        backgroundScope.launch { model.state.collect {} }
        advanceUntilIdle()
        val today = model.state.value?.today
        assertEquals(700L, today?.salesCents)
        assertEquals(300L, today?.paymentsCents)
        assertEquals(1_000L, today?.netCashInCents)
    }

    @Test
    fun `recent lines are newest first and name the customer`() = runTest {
        val model = viewModel(
            listOf(
                entry("1", EntryType.DEBT, 1_000, yesterday),
                entry("2", EntryType.PAYMENT, 500, now),
            ),
        )
        backgroundScope.launch { model.state.collect {} }
        advanceUntilIdle()
        val recent = model.state.value?.recent.orEmpty()
        assertEquals(EntryType.PAYMENT, recent.first().type)
        assertEquals("Test Customer", recent.first().customerName)
    }

    @Test
    fun `a voided entry still shows in recent but not in the totals`() = runTest {
        val model = viewModel(listOf(entry("1", EntryType.SALE, 1_000, now, voidedAt = now)))
        backgroundScope.launch { model.state.collect {} }
        advanceUntilIdle()
        assertEquals(0L, model.state.value?.today?.salesCents)
        assertEquals(1, model.state.value?.recent?.size)
        assertEquals(true, model.state.value?.recent?.first()?.isVoided)
    }
}
