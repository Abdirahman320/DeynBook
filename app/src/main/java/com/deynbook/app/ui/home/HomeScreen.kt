package com.deynbook.app.ui.home

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.deynbook.app.R
import com.deynbook.app.data.ShopSummary
import com.deynbook.app.domain.Dates
import com.deynbook.app.domain.EntryType
import com.deynbook.app.domain.PeriodTotals
import com.deynbook.app.ui.common.EmptyMessage
import com.deynbook.app.ui.common.LedgerRule
import com.deynbook.app.ui.common.MoneyText
import com.deynbook.app.ui.common.SectionHeader
import com.deynbook.app.ui.common.StatLine
import com.deynbook.app.ui.theme.DeynBookTheme

@Composable
fun HomeScreen(
    bottomBar: @Composable () -> Unit,
    onOpenCustomer: (String) -> Unit,
    viewModel: HomeViewModel = viewModel(factory = HomeViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    HomeContent(state = state, bottomBar = bottomBar, onOpenCustomer = onOpenCustomer)
}

/** Only draws what it is given, so it can be shown in a preview without a database. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeContent(
    state: HomeUiState?,
    bottomBar: @Composable () -> Unit,
    onOpenCustomer: (String) -> Unit,
) {
    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.home_title)) }) },
        bottomBar = bottomBar,
    ) { padding ->
        if (state == null) {
            // The first read takes a moment only, so nothing is shown.
            Column(modifier = Modifier.padding(padding)) {}
            return@Scaffold
        }

        LazyColumn(modifier = Modifier.padding(padding)) {
            item { SectionHeader(stringResource(R.string.the_book)) }
            item { LedgerRule() }
            item {
                CountedStat(
                    label = R.string.owed_to_you,
                    cents = state.summary.owedCents,
                    count = state.summary.owedCount,
                )
            }
            item {
                CountedStat(
                    label = R.string.held_in_credit,
                    cents = -state.summary.creditCents,
                    count = state.summary.creditCount,
                )
            }
            if (state.summary.overdueCents > 0) {
                item {
                    CountedStat(
                        label = R.string.overdue,
                        cents = state.summary.overdueCents,
                        count = state.summary.overdueCount,
                    )
                }
            }

            item { SectionHeader(stringResource(R.string.today)) }
            item { LedgerRule() }
            item { StatLine(stringResource(R.string.sales), state.today.salesCents) }
            item { StatLine(stringResource(R.string.payments), state.today.paymentsCents) }
            item { StatLine(stringResource(R.string.new_debt), state.today.newDebtCents) }
            item { LedgerRule() }
            item { StatLine(stringResource(R.string.cash_in), state.today.netCashInCents) }

            item { SectionHeader(stringResource(R.string.recent)) }
            item { LedgerRule() }
            if (state.recent.isEmpty()) {
                item { EmptyMessage(stringResource(R.string.nothing_recorded_yet)) }
            } else {
                items(state.recent.size, key = { state.recent[it].id }) { index ->
                    val line = state.recent[index]
                    RecentRow(line = line, onClick = { line.customerId?.let(onOpenCustomer) })
                    LedgerRule()
                }
            }
        }
    }
}

/** A total with the number of people behind it, so a figure is never alone. */
@Composable
private fun CountedStat(@StringRes label: Int, cents: Long, count: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column {
            Text(text = stringResource(label), style = MaterialTheme.typography.bodyMedium)
            Text(
                text = stringResource(R.string.people_count, count),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        MoneyText(cents = cents, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun RecentRow(line: RecentLine, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = line.customerId != null, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = Dates.day(line.createdAt),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = line.customerName ?: stringResource(R.string.cash_sale),
            style = MaterialTheme.typography.bodyMedium,
            textDecoration = if (line.isVoided) TextDecoration.LineThrough else null,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (line.isVoided) {
            Text(
                text = stringResource(R.string.voided),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        MoneyText(
            cents = when (line.type) {
                EntryType.PAYMENT -> -line.amountCents
                else -> line.amountCents
            },
            style = MaterialTheme.typography.bodyLarge,
            signed = true,
            colourByDirection = !line.isVoided,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun HomePreview() {
    DeynBookTheme {
        HomeContent(
            state = HomeUiState(
                summary = ShopSummary(421_050, 12, 12_000, 2, 64_000, 3),
                today = PeriodTotals(31_000, 18_500, 24_000),
                recent = listOf(
                    RecentLine("1", "c1", "Customer One", EntryType.DEBT, 4_000, 0, false),
                    RecentLine("2", "c2", "Customer Two", EntryType.PAYMENT, 2_500, 0, false),
                    RecentLine("3", null, null, EntryType.SALE, 1_250, 0, false),
                ),
            ),
            bottomBar = {},
            onOpenCustomer = {},
        )
    }
}
