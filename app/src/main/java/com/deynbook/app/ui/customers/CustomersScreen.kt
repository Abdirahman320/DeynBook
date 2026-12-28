package com.deynbook.app.ui.customers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.deynbook.app.R
import com.deynbook.app.data.Customer
import com.deynbook.app.data.CustomerStanding
import com.deynbook.app.domain.Money
import com.deynbook.app.ui.theme.DeynBookTheme

/** Connects the ViewModel to the screen. */
@Composable
fun CustomersScreen(
    viewModel: CustomersViewModel = viewModel(factory = CustomersViewModel.Factory),
) {
    val search by viewModel.search.collectAsStateWithLifecycle()
    val customers by viewModel.customers.collectAsStateWithLifecycle()

    CustomersContent(
        search = search,
        customers = customers,
        onSearchChange = viewModel::onSearchChange,
        onAddCustomer = viewModel::addCustomer,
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
    customers: List<CustomerStanding>?,
    onSearchChange: (String) -> Unit,
    onAddCustomer: (name: String, phone: String) -> Unit,
) {
    var showAddDialog by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.customers_title)) }) },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = { showAddDialog = true }) {
                Text(stringResource(R.string.add_customer))
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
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

            when {
                customers == null -> Unit // loading takes a moment only, so nothing is shown
                customers.isEmpty() -> Message(
                    stringResource(
                        if (search.isBlank()) R.string.no_customers else R.string.no_results
                    )
                )
                else -> CustomerList(customers)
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
private fun CustomerList(customers: List<CustomerStanding>) {
    // LazyColumn is Compose's RecyclerView: it only draws the rows that are on screen.
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 88.dp), // room for the button
    ) {
        items(customers, key = { it.customer.id }) { customer ->
            CustomerRow(customer)
            HorizontalDivider()
        }
    }
}

@Composable
private fun CustomerRow(customer: CustomerStanding) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = customer.customer.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (customer.customer.phone.isNotEmpty()) {
                Text(
                    text = customer.customer.phone,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Balance(customer.balanceCents)
    }
}

@Composable
private fun Balance(cents: Long) {
    val label = when {
        cents > 0 -> R.string.owes
        cents < 0 -> R.string.in_credit
        else -> R.string.settled
    }
    Column(horizontalAlignment = Alignment.End) {
        Text(
            text = Money.format(kotlin.math.abs(cents)),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (cents > 0) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurface
            },
        )
        Text(
            text = stringResource(label),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Message(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp),
    )
}

@Preview(showBackground = true)
@Composable
private fun CustomersPreview() {
    DeynBookTheme {
        CustomersContent(
            search = "",
            customers = listOf(
                CustomerStanding(Customer("1", "Customer One", "610000001", 0), 1_250, 1, 0),
                CustomerStanding(Customer("2", "Customer Two", "", 0), 0, null, 0),
            ),
            onSearchChange = {},
            onAddCustomer = { _, _ -> },
        )
    }
}
