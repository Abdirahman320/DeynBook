package com.deynbook.app.ui.reports

import com.deynbook.app.MainDispatcherRule
import com.deynbook.app.data.Customer
import com.deynbook.app.data.Entry
import com.deynbook.app.data.FakeCustomerDao
import com.deynbook.app.data.FakeEntryDao
import com.deynbook.app.data.LedgerRepository
import com.deynbook.app.domain.EntryType
import com.deynbook.app.domain.ReportPeriod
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
class ReportsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val zone = ZoneId.of("Africa/Mogadishu")
    private val now = ZonedDateTime.of(2026, 12, 28, 15, 0, 0, 0, zone).toInstant().toEpochMilli()
    private val fiveDaysAgo = now - 5L * 24 * 60 * 60 * 1000

    private val customers = listOf(
        Customer("c1", "Small Debt", "", 0),
        Customer("c2", "Big Debt", "", 0),
    )

    private val entries = listOf(
        Entry("e1", "c1", EntryType.DEBT, 1_000, "", fiveDaysAgo),
        Entry("e2", "c2", EntryType.DEBT, 9_000, "", fiveDaysAgo),
        Entry("e3", null, EntryType.SALE, 2_000, "", now),
    )

    private fun viewModel() = ReportsViewModel(
        repository = LedgerRepository(
            customerDao = FakeCustomerDao(customers),
            entryDao = FakeEntryDao(entries),
            now = { now },
        ),
        zone = zone,
        now = { now },
    )

    @Test
    fun `today counts only today`() = runTest {
        val model = viewModel()
        backgroundScope.launch { model.state.collect {} }
        advanceUntilIdle()
        assertEquals(2_000L, model.state.value?.totals?.salesCents)
        assertEquals(0L, model.state.value?.totals?.newDebtCents)
    }

    @Test
    fun `a wider period picks up the older debt`() = runTest {
        val model = viewModel()
        backgroundScope.launch { model.state.collect {} }
        advanceUntilIdle()
        model.onPeriodChange(ReportPeriod.LAST_7_DAYS)
        advanceUntilIdle()
        assertEquals(10_000L, model.state.value?.totals?.newDebtCents)
        assertEquals(2_000L, model.state.value?.totals?.salesCents)
    }

    @Test
    fun `the largest debtors come first`() = runTest {
        val model = viewModel()
        backgroundScope.launch { model.state.collect {} }
        advanceUntilIdle()
        assertEquals(
            listOf("Big Debt", "Small Debt"),
            model.state.value?.topDebtors?.map { it.customer.name },
        )
    }

    @Test
    fun `a cash sale is recorded against no customer`() = runTest {
        val model = viewModel()
        backgroundScope.launch { model.state.collect {} }
        advanceUntilIdle()
        model.addCashSale("7.50")
        advanceUntilIdle()
        assertEquals(2_750L, model.state.value?.totals?.salesCents)
    }
}
