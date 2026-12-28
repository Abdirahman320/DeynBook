package com.deynbook.app.ui.customers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.deynbook.app.DeynBookApp
import com.deynbook.app.data.CustomerSort
import com.deynbook.app.data.CustomerSorting
import com.deynbook.app.data.CustomerStanding
import com.deynbook.app.data.LedgerRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Holds the state of the customers screen. It survives screen rotation. */
class CustomersViewModel(private val repository: LedgerRepository) : ViewModel() {

    private val _search = MutableStateFlow("")
    val search: StateFlow<String> = _search.asStateFlow()

    private val _sort = MutableStateFlow(CustomerSort.NAME)
    val sort: StateFlow<CustomerSort> = _sort.asStateFlow()

    /**
     * null means "still loading", which is different from an empty list.
     *
     * Searching asks the database again; sorting only reorders what is already here.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val standings: StateFlow<List<CustomerStanding>?> = _search
        .flatMapLatest { text -> repository.observeStandings(text) }
        .combine(_sort) { list, sort -> CustomerSorting.apply(list, sort) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun onSearchChange(text: String) {
        _search.value = text
    }

    fun onSortChange(sort: CustomerSort) {
        _sort.value = sort
    }

    fun addCustomer(name: String, phone: String) {
        // Coroutine: the database write happens off the main thread, so the screen never freezes.
        viewModelScope.launch { repository.addCustomer(name, phone) }
    }

    companion object {
        /** Tells Android how to create this ViewModel with its repository. */
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as DeynBookApp
                CustomersViewModel(app.ledgerRepository)
            }
        }
    }
}
