package com.deynbook.app.ui.customers

import com.deynbook.app.MainDispatcherRule
import com.deynbook.app.data.Customer
import com.deynbook.app.data.CustomerSort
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

@OptIn(ExperimentalCoroutinesApi::class)
class CustomersViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val now = 1_000_000L

    private val customers = listOf(
        Customer("c1", "Axmed Cali", "611111111", 0),
        Customer("c2", "Hodan Yusuf", "622222222", 0),
    )

    private val entries = listOf(
        Entry("e1", "c1", EntryType.DEBT, 1_000, "", 10),
        Entry("e2", "c2", EntryType.DEBT, 9_000, "", 20),
    )

    private fun viewModel(): CustomersViewModel {
        val repository = LedgerRepository(
            customerDao = FakeCustomerDao(customers),
            entryDao = FakeEntryDao(entries),
            now = { now },
        )
        return CustomersViewModel(repository)
    }

    @Test
    fun `it lists customers with their balances`() = runTest {
        val model = viewModel()
        backgroundScope.launch { model.standings.collect {} }
        advanceUntilIdle()
        assertEquals(2, model.standings.value?.size)
        assertEquals(1_000L, model.standings.value?.first()?.balanceCents)
    }

    @Test
    fun `searching narrows the list`() = runTest {
        val model = viewModel()
        backgroundScope.launch { model.standings.collect {} }
        advanceUntilIdle()
        model.onSearchChange("hodan")
        advanceUntilIdle()
        assertEquals(listOf("Hodan Yusuf"), model.standings.value?.map { it.customer.name })
    }

    @Test
    fun `sorting by highest debt puts the biggest first`() = runTest {
        val model = viewModel()
        backgroundScope.launch { model.standings.collect {} }
        advanceUntilIdle()
        model.onSortChange(CustomerSort.HIGHEST_DEBT)
        advanceUntilIdle()
        assertEquals(
            listOf("Hodan Yusuf", "Axmed Cali"),
            model.standings.value?.map { it.customer.name },
        )
    }
}
