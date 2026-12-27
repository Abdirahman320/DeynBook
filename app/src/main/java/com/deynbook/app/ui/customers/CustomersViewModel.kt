package com.deynbook.app.ui.customers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.deynbook.app.DeynBookApp
import com.deynbook.app.data.CustomerRepository
import com.deynbook.app.data.CustomerWithBalance
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Holds the state of the customers screen. It survives screen rotation. */
class CustomersViewModel(private val repository: CustomerRepository) : ViewModel() {

    private val _search = MutableStateFlow("")
    val search: StateFlow<String> = _search.asStateFlow()

    /** null means "still loading", which is different from an empty list. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val customers: StateFlow<List<CustomerWithBalance>?> = _search
        .flatMapLatest { text -> repository.observeCustomers(text) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun onSearchChange(text: String) {
        _search.value = text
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
                CustomersViewModel(app.customerRepository)
            }
        }
    }
}
