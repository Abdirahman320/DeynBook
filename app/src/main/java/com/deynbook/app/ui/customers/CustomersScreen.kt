package com.deynbook.app.ui.customers

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.deynbook.app.R
import com.deynbook.app.data.Customer
import com.deynbook.app.data.CustomerSort
import com.deynbook.app.data.CustomerStanding
import com.deynbook.app.ui.common.EmptyMessage
import com.deynbook.app.ui.common.LedgerRule
import com.deynbook.app.ui.common.MoneyText
import com.deynbook.app.ui.theme.DeynBookTheme
import com.deynbook.app.ui.theme.LocalMoneyColors

/** Connects the ViewModel to the screen. */
@Composable
fun CustomersScreen(
    bottomBar: @Composable () -> Unit,
    onOpenCustomer: (String) -> Unit,
    viewModel: CustomersViewModel = viewModel(factory = CustomersViewModel.Factory),
) {
    val search by viewModel.search.collectAsStateWithLifecycle()
    val sort by viewModel.sort.collectAsStateWithLifecycle()
    val standings by viewModel.standings.collectAsStateWithLifecycle()

    CustomersContent(
        search = search,
        sort = sort,
        standings = standings,
        bottomBar = bottomBar,
        onSearchChange = viewModel::onSearchChange,
        onSortChange = viewModel::onSortChange,
        onAddCustomer = viewModel::addCustomer,
        onOpenCustomer = onOpenCustomer,
    )
}

/**
 * Only draws what it is given. It has no ViewModel, so it can be shown in a preview
 * and tested without a database.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomersContent(
    search: String,
    sort: CustomerSort,
    standings: List<CustomerStanding>?,
    bottomBar: @Composable () -> Unit,
    onSearchChange: (String) -> Unit,
    onSortChange: (CustomerSort) -> Unit,
    onAddCustomer: (name: String, phone: String) -> Unit,
    onOpenCustomer: (String) -> Unit,
) {
    var showAddDialog by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.customers_title)) }) },
        bottomBar = bottomBar,
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = { showAddDialog = true }) {
                Text(stringResource(R.string.add_customer))
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            OutlinedTextField(
                value = search,
                onValueChange = onSearchChange,
                label = { Text(stringResource(R.string.search_customers)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )

            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SortChip(CustomerSort.NAME, R.string.sort_by_name, sort, onSortChange)
                SortChip(
                    CustomerSort.HIGHEST_DEBT,
                    R.string.sort_by_highest_debt,
                    sort,
                    onSortChange,
                )
                SortChip(CustomerSort.OLDEST_DEBT, R.string.sort_by_oldest_debt, sort, onSortChange)
            }

            LedgerRule(modifier = Modifier.padding(top = 8.dp))

            when {
                standings == null -> Unit // loading takes a moment only, so nothing is shown
                standings.isEmpty() -> EmptyMessage(
                    stringResource(
                        if (search.isBlank()) R.string.no_customers else R.string.no_results,
                    ),
                )
                // LazyColumn is Compose's RecyclerView: it only draws the rows on screen.
                else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(standings, key = { it.customer.id }) { standing ->
                        CustomerRow(standing) { onOpenCustomer(standing.customer.id) }
                        LedgerRule()
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddCustomerDialog(
            onDismiss = { showAddDialog = false },
            onSave = { name, phone ->
                onAddCustomer(name, phone)
                showAddDialog = false
            },
        )
    }
}

@Composable
private fun SortChip(
    value: CustomerSort,
    @StringRes label: Int,
    selected: CustomerSort,
    onSortChange: (CustomerSort) -> Unit,
) {
    FilterChip(
        selected = value == selected,
        onClick = { onSortChange(value) },
        label = { Text(stringResource(label)) },
    )
}

@Composable
private fun CustomerRow(standing: CustomerStanding, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = standing.customer.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (standing.customer.phone.isNotEmpty()) {
                    Text(
                        text = standing.customer.phone,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (standing.isOverdue) {
                    Text(
                        text = stringResource(R.string.overdue_mark),
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalMoneyColors.current.owed,
                    )
                }
            }
        }
        MoneyText(
            cents = standing.balanceCents,
            style = MaterialTheme.typography.titleMedium,
            signed = standing.balanceCents != 0L,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun CustomersPreview() {
    DeynBookTheme {
        CustomersContent(
            search = "",
            sort = CustomerSort.NAME,
            standings = listOf(
                CustomerStanding(
                    customer = Customer("1", "Customer One", "610000001", 0),
                    balanceCents = 4_000,
                    oldestUnpaidAt = 1,
                    overdueCents = 4_000,
                ),
                CustomerStanding(
                    customer = Customer("2", "Customer Two", "", 0),
                    balanceCents = -1_250,
                    oldestUnpaidAt = null,
                    overdueCents = 0,
                ),
            ),
            bottomBar = {},
            onSearchChange = {},
            onSortChange = {},
            onAddCustomer = { _, _ -> },
            onOpenCustomer = {},
        )
    }
}
