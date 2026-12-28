package com.deynbook.app.ui.reports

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
import com.deynbook.app.domain.EntryType
import com.deynbook.app.domain.Money
import com.deynbook.app.domain.Period
import com.deynbook.app.domain.PeriodTotals
import com.deynbook.app.domain.Report
import com.deynbook.app.domain.ReportPeriod
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.ZoneId

data class ReportsUiState(
    val totals: PeriodTotals,
    val topDebtors: List<CustomerStanding>,
)

class ReportsViewModel(
    private val repository: LedgerRepository,
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val now: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    private val _period = MutableStateFlow(ReportPeriod.TODAY)
    val period: StateFlow<ReportPeriod> = _period.asStateFlow()

    val state: StateFlow<ReportsUiState?> = combine(
        _period,
        repository.observeAllEntries(),
        repository.observeStandings(""),
    ) { period, entries, standings ->
        ReportsUiState(
            totals = Report.totals(
                entries.map { it.toLedgerEntry() },
                Period.range(period, now(), zone),
            ),
            topDebtors = CustomerSorting.apply(standings, CustomerSort.HIGHEST_DEBT)
                .filter { it.balanceCents > 0 }
                .take(TOP_DEBTORS),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun onPeriodChange(period: ReportPeriod) {
        _period.value = period
    }

    /** A cash sale belongs to no customer, so it is recorded from here. */
    fun addCashSale(amountText: String) {
        val cents = Money.parseToCents(amountText) ?: return
        viewModelScope.launch {
            repository.addEntry(null, EntryType.SALE, cents, "", null)
        }
    }

    companion object {
        private const val TOP_DEBTORS = 5

        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as DeynBookApp
                ReportsViewModel(app.ledgerRepository)
            }
        }
    }
}
