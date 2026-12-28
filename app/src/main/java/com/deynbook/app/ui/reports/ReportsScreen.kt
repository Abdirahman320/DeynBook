package com.deynbook.app.ui.reports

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.deynbook.app.R
import com.deynbook.app.domain.ReportPeriod
import com.deynbook.app.ui.common.EmptyMessage
import com.deynbook.app.ui.common.LedgerRule
import com.deynbook.app.ui.common.MoneyText
import com.deynbook.app.ui.common.SectionHeader
import com.deynbook.app.ui.common.StatLine

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(
    bottomBar: @Composable () -> Unit,
    onOpenCustomer: (String) -> Unit,
    viewModel: ReportsViewModel = viewModel(factory = ReportsViewModel.Factory),
) {
    val period by viewModel.period.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showSaleDialog by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.reports_title)) }) },
        bottomBar = bottomBar,
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = { showSaleDialog = true }) {
                Text(stringResource(R.string.record_cash_sale))
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PeriodChip(
                    ReportPeriod.TODAY,
                    R.string.period_today,
                    period,
                    viewModel::onPeriodChange,
                )
                PeriodChip(
                    ReportPeriod.LAST_7_DAYS,
                    R.string.period_7_days,
                    period,
                    viewModel::onPeriodChange,
                )
                PeriodChip(
                    ReportPeriod.LAST_30_DAYS,
                    R.string.period_30_days,
                    period,
                    viewModel::onPeriodChange,
                )
                PeriodChip(
                    ReportPeriod.THIS_MONTH,
                    R.string.period_this_month,
                    period,
                    viewModel::onPeriodChange,
                )
            }

            val current = state
            if (current != null) {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    item { LedgerRule() }
                    item { StatLine(stringResource(R.string.sales), current.totals.salesCents) }
                    item { StatLine(stringResource(R.string.payments), current.totals.paymentsCents) }
                    item { StatLine(stringResource(R.string.new_debt), current.totals.newDebtCents) }
                    item { LedgerRule() }
                    item { StatLine(stringResource(R.string.cash_in), current.totals.netCashInCents) }

                    item { SectionHeader(stringResource(R.string.top_debtors)) }
                    item { LedgerRule() }
                    if (current.topDebtors.isEmpty()) {
                        item { EmptyMessage(stringResource(R.string.no_debtors)) }
                    } else {
                        items(current.topDebtors, key = { it.customer.id }) { standing ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenCustomer(standing.customer.id) }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = standing.customer.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                MoneyText(
                                    cents = standing.balanceCents,
                                    style = MaterialTheme.typography.titleMedium,
                                )
                            }
                            LedgerRule()
                        }
                    }
                }
            }
        }
    }

    if (showSaleDialog) {
        CashSaleDialog(
            onDismiss = { showSaleDialog = false },
            onSave = { amount ->
                viewModel.addCashSale(amount)
                showSaleDialog = false
            },
        )
    }
}

@Composable
private fun CashSaleDialog(onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var amount by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.record_cash_sale)) },
        text = {
            OutlinedTextField(
                value = amount,
                onValueChange = { amount = it },
                label = { Text(stringResource(R.string.amount_label)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(amount) }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Composable
private fun PeriodChip(
    value: ReportPeriod,
    @StringRes label: Int,
    selected: ReportPeriod,
    onPeriodChange: (ReportPeriod) -> Unit,
) {
    FilterChip(
        selected = value == selected,
        onClick = { onPeriodChange(value) },
        label = { Text(stringResource(label)) },
    )
}
