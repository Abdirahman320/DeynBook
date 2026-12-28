package com.deynbook.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.deynbook.app.DeynBookApp
import com.deynbook.app.data.Entry
import com.deynbook.app.data.LedgerRepository
import com.deynbook.app.data.Shop
import com.deynbook.app.data.ShopSummary
import com.deynbook.app.domain.EntryType
import com.deynbook.app.domain.Period
import com.deynbook.app.domain.PeriodTotals
import com.deynbook.app.domain.Report
import com.deynbook.app.domain.ReportPeriod
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.ZoneId

/** One line in the recent list. */
data class RecentLine(
    val id: String,
    val customerId: String?,
    val customerName: String?,
    val type: EntryType,
    val amountCents: Long,
    val createdAt: Long,
    val isVoided: Boolean,
)

data class HomeUiState(
    val summary: ShopSummary,
    val today: PeriodTotals,
    val recent: List<RecentLine>,
)

class HomeViewModel(
    repository: LedgerRepository,
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val now: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    /** null means the first read has not come back yet, which is not the same as empty. */
    val state: StateFlow<HomeUiState?> = combine(
        repository.observeStandings(""),
        repository.observeAllEntries(),
    ) { standings, entries ->
        val at = now()
        val names = standings.associate { it.customer.id to it.customer.name }
        HomeUiState(
            summary = Shop.summarise(standings),
            today = Report.totals(
                entries.map { it.toLedgerEntry() },
                Period.range(ReportPeriod.TODAY, at, zone),
            ),
            recent = entries
                .sortedWith(compareByDescending<Entry> { it.createdAt }.thenByDescending { it.id })
                .take(RECENT_LINES)
                .map { entry ->
                    RecentLine(
                        id = entry.id,
                        customerId = entry.customerId,
                        customerName = entry.customerId?.let { names[it] },
                        type = entry.type,
                        amountCents = entry.amountCents,
                        createdAt = entry.createdAt,
                        isVoided = entry.voidedAt != null,
                    )
                },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    companion object {
        private const val RECENT_LINES = 8

        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as DeynBookApp
                HomeViewModel(app.ledgerRepository)
            }
        }
    }
}
