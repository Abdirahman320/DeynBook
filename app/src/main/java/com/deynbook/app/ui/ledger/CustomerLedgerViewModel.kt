package com.deynbook.app.ui.ledger

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.deynbook.app.DeynBookApp
import com.deynbook.app.data.CustomerStanding
import com.deynbook.app.data.Entry
import com.deynbook.app.data.LedgerRepository
import com.deynbook.app.domain.EntryInput
import com.deynbook.app.domain.EntryInputError
import com.deynbook.app.domain.EntryType
import com.deynbook.app.domain.Money
import com.deynbook.app.domain.UndoWindow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The entry that can still be taken back, and when it was written. */
data class PendingUndo(val entryId: String, val createdAt: Long)

class CustomerLedgerViewModel(
    private val repository: LedgerRepository,
    private val customerId: String,
    private val now: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    val standing: StateFlow<CustomerStanding?> = repository.observeStanding(customerId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val entries: StateFlow<List<Entry>?> = repository.observeEntries(customerId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _pendingUndo = MutableStateFlow<PendingUndo?>(null)
    val pendingUndo: StateFlow<PendingUndo?> = _pendingUndo.asStateFlow()

    /**
     * Checks the form and, if it is good, writes the entry. The error comes back straight
     * away so the sheet can show it without waiting for the database.
     */
    fun addEntry(
        type: EntryType,
        amountText: String,
        note: String,
        dueAt: Long?,
    ): EntryInputError? {
        val at = now()
        val error = EntryInput.validate(type, amountText, note, dueAt, at)
        if (error != null) return error

        val cents = Money.parseToCents(amountText) ?: return EntryInputError.AMOUNT_INVALID
        viewModelScope.launch {
            val id = repository.addEntry(customerId, type, cents, note, dueAt)
            _pendingUndo.value = PendingUndo(id, at)
        }
        return null
    }

    /** Only works inside the undo window. After that the line can only be voided. */
    fun undoLast() {
        val pending = _pendingUndo.value ?: return
        if (!UndoWindow.canDelete(pending.createdAt, now())) {
            _pendingUndo.value = null
            return
        }
        viewModelScope.launch {
            repository.deleteEntry(pending.entryId)
            _pendingUndo.value = null
        }
    }

    fun clearUndo() {
        _pendingUndo.value = null
    }

    fun voidEntry(id: String) {
        viewModelScope.launch { repository.voidEntry(id) }
    }

    /** An empty box clears the limit, which means the customer has none. */
    fun setCreditLimit(amountText: String) {
        val cents = if (amountText.isBlank()) 0L else Money.parseToCents(amountText) ?: return
        viewModelScope.launch { repository.setCreditLimit(customerId, cents) }
    }

    companion object {
        fun factory(customerId: String) = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as DeynBookApp
                CustomerLedgerViewModel(app.ledgerRepository, customerId)
            }
        }
    }
}
