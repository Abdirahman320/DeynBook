package com.deynbook.app.ui.ledger

import com.deynbook.app.MainDispatcherRule
import com.deynbook.app.data.Customer
import com.deynbook.app.data.Entry
import com.deynbook.app.data.FakeCustomerDao
import com.deynbook.app.data.FakeEntryDao
import com.deynbook.app.data.LedgerRepository
import com.deynbook.app.domain.EntryInputError
import com.deynbook.app.domain.EntryType
import com.deynbook.app.domain.UndoWindow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CustomerLedgerViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val customer = Customer("c1", "Test Customer", "611111111", 0, creditLimitCents = 5_000)

    private var clock = 1_000_000L

    private val entryDao = FakeEntryDao(
        listOf(Entry("e1", "c1", EntryType.DEBT, 4_000, "Rice", 900_000)),
    )

    private fun viewModel(): CustomerLedgerViewModel {
        val repository = LedgerRepository(
            customerDao = FakeCustomerDao(listOf(customer)),
            entryDao = entryDao,
            now = { clock },
        )
        return CustomerLedgerViewModel(repository, customer.id) { clock }
    }

    @Test
    fun `it shows the balance and the history`() = runTest {
        val model = viewModel()
        backgroundScope.launch { model.standing.collect {} }
        backgroundScope.launch { model.entries.collect {} }
        advanceUntilIdle()
        assertEquals(4_000L, model.standing.value?.balanceCents)
        assertEquals(1, model.entries.value?.size)
    }

    @Test
    fun `a bad amount is refused and nothing is written`() = runTest {
        val model = viewModel()
        backgroundScope.launch { model.entries.collect {} }
        advanceUntilIdle()
        val error = model.addEntry(EntryType.PAYMENT, "nonsense", "", null)
        advanceUntilIdle()
        assertEquals(EntryInputError.AMOUNT_INVALID, error)
        assertEquals(1, model.entries.value?.size)
    }

    @Test
    fun `a payment is written down and lowers the balance`() = runTest {
        val model = viewModel()
        backgroundScope.launch { model.standing.collect {} }
        advanceUntilIdle()
        assertNull(model.addEntry(EntryType.PAYMENT, "15", "", null))
        advanceUntilIdle()
        assertEquals(2_500L, model.standing.value?.balanceCents)
    }

    @Test
    fun `a fresh entry can be undone`() = runTest {
        val model = viewModel()
        backgroundScope.launch { model.standing.collect {} }
        backgroundScope.launch { model.entries.collect {} }
        advanceUntilIdle()
        model.addEntry(EntryType.PAYMENT, "15", "", null)
        advanceUntilIdle()
        assertNotNull(model.pendingUndo.value)
        model.undoLast()
        advanceUntilIdle()
        assertEquals(4_000L, model.standing.value?.balanceCents)
        assertEquals(1, model.entries.value?.size)
        assertNull(model.pendingUndo.value)
    }

    @Test
    fun `an entry older than the window is not deleted by undo`() = runTest {
        val model = viewModel()
        backgroundScope.launch { model.standing.collect {} }
        advanceUntilIdle()
        model.addEntry(EntryType.PAYMENT, "15", "", null)
        advanceUntilIdle()
        clock += UndoWindow.MILLIS
        model.undoLast()
        advanceUntilIdle()
        assertEquals(2_500L, model.standing.value?.balanceCents)
    }

    @Test
    fun `voiding leaves the line in the history but takes it out of the balance`() = runTest {
        val model = viewModel()
        backgroundScope.launch { model.standing.collect {} }
        backgroundScope.launch { model.entries.collect {} }
        advanceUntilIdle()
        model.voidEntry("e1")
        advanceUntilIdle()
        assertEquals(0L, model.standing.value?.balanceCents)
        assertEquals(1, model.entries.value?.size)
        assertTrue(model.entries.value?.first()?.voidedAt != null)
    }

    @Test
    fun `a credit limit can be set and read back`() = runTest {
        val model = viewModel()
        backgroundScope.launch { model.standing.collect {} }
        advanceUntilIdle()
        model.setCreditLimit("80")
        advanceUntilIdle()
        assertEquals(8_000L, model.standing.value?.customer?.creditLimitCents)
    }

    @Test
    fun `clearing a limit is allowed and means no limit`() = runTest {
        val model = viewModel()
        backgroundScope.launch { model.standing.collect {} }
        advanceUntilIdle()
        model.setCreditLimit("")
        advanceUntilIdle()
        assertEquals(0L, model.standing.value?.customer?.creditLimitCents)
    }
}
