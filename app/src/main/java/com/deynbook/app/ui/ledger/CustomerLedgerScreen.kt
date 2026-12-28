package com.deynbook.app.ui.ledger

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.deynbook.app.R
import com.deynbook.app.data.CustomerStanding
import com.deynbook.app.data.Entry
import com.deynbook.app.domain.CreditLimit
import com.deynbook.app.domain.Dates
import com.deynbook.app.domain.EntryType
import com.deynbook.app.domain.Money
import com.deynbook.app.domain.Receipt
import com.deynbook.app.domain.ReceiptLabels
import com.deynbook.app.ui.common.EmptyMessage
import com.deynbook.app.ui.common.LedgerRule
import com.deynbook.app.ui.common.MoneyText
import com.deynbook.app.ui.common.SectionHeader
import com.deynbook.app.ui.theme.LocalMoneyColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerLedgerScreen(
    customerId: String,
    onBack: () -> Unit,
    viewModel: CustomerLedgerViewModel = viewModel(
        key = customerId,
        factory = CustomerLedgerViewModel.factory(customerId),
    ),
) {
    val standing by viewModel.standing.collectAsStateWithLifecycle()
    val entries by viewModel.entries.collectAsStateWithLifecycle()
    val pendingUndo by viewModel.pendingUndo.collectAsStateWithLifecycle()

    var showSheet by rememberSaveable { mutableStateOf(false) }
    var sheetAmount by rememberSaveable { mutableStateOf("") }
    var sheetType by rememberSaveable { mutableStateOf(EntryType.DEBT) }
    var voidTarget by rememberSaveable { mutableStateOf<String?>(null) }
    var showLimitDialog by rememberSaveable { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    val savedText = stringResource(R.string.entry_saved)
    val undoText = stringResource(R.string.undo)
    LaunchedEffect(pendingUndo?.entryId) {
        if (pendingUndo == null) return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(message = savedText, actionLabel = undoText)
        if (result == SnackbarResult.ActionPerformed) viewModel.undoLast() else viewModel.clearUndo()
    }

    val labels = ReceiptLabels(
        sale = stringResource(R.string.entry_sale),
        debt = stringResource(R.string.entry_debt),
        payment = stringResource(R.string.entry_payment),
        owes = stringResource(R.string.owes),
        inCredit = stringResource(R.string.in_credit),
        settled = stringResource(R.string.settled),
        voided = stringResource(R.string.voided),
    )
    val shopName = stringResource(R.string.app_name)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(standing?.customer?.name.orEmpty()) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painter = painterResource(R.drawable.ic_back),
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        val current = standing
        if (current == null) {
            Column(modifier = Modifier.padding(padding)) {}
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            item { BalanceHeader(current) }
            item { LedgerRule() }
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = {
                            sheetType = EntryType.DEBT
                            sheetAmount = ""
                            showSheet = true
                        },
                    ) { Text(stringResource(R.string.add_entry)) }

                    if (current.balanceCents > 0) {
                        OutlinedButton(
                            onClick = {
                                sheetType = EntryType.PAYMENT
                                sheetAmount = Money.toInputText(current.balanceCents)
                                showSheet = true
                            },
                        ) { Text(stringResource(R.string.pay_full)) }
                    }
                }
            }
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TextButton(onClick = { showLimitDialog = true }) {
                        Text(stringResource(R.string.set_credit_limit))
                    }
                    TextButton(
                        onClick = {
                            val text = Receipt.text(
                                shopName = shopName,
                                customerName = current.customer.name,
                                entries = entries.orEmpty().map { it.toLedgerEntry() },
                                labels = labels,
                                formatDate = { Dates.day(it) },
                            )
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, text)
                            }
                            context.startActivity(Intent.createChooser(send, shopName))
                        },
                    ) { Text(stringResource(R.string.share_receipt)) }
                }
            }

            item { SectionHeader(stringResource(R.string.history)) }
            item { LedgerRule() }

            val lines = entries.orEmpty()
            if (lines.isEmpty()) {
                item { EmptyMessage(stringResource(R.string.no_entries_yet)) }
            } else {
                items(lines, key = { it.id }) { entry ->
                    EntryRow(entry = entry, onVoid = { voidTarget = entry.id })
                    LedgerRule()
                }
            }
        }
    }

    if (showSheet) {
        AddEntrySheet(
            types = listOf(EntryType.DEBT, EntryType.PAYMENT),
            initialType = sheetType,
            initialAmountText = sheetAmount,
            balanceCents = standing?.balanceCents ?: 0,
            creditLimitCents = standing?.customer?.creditLimitCents ?: 0,
            onDismiss = { showSheet = false },
            onSave = viewModel::addEntry,
        )
    }

    voidTarget?.let { id ->
        AlertDialog(
            onDismissRequest = { voidTarget = null },
            title = { Text(stringResource(R.string.void_entry)) },
            text = { Text(stringResource(R.string.void_entry_question)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.voidEntry(id)
                        voidTarget = null
                    },
                ) { Text(stringResource(R.string.void_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { voidTarget = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (showLimitDialog) {
        CreditLimitDialog(
            currentLimitCents = standing?.customer?.creditLimitCents ?: 0,
            onDismiss = { showLimitDialog = false },
            onSave = { text ->
                viewModel.setCreditLimit(text)
                showLimitDialog = false
            },
        )
    }
}

@Composable
private fun CreditLimitDialog(
    currentLimitCents: Long,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var limitText by rememberSaveable {
        mutableStateOf(
            if (currentLimitCents > 0) Money.toInputText(currentLimitCents) else "",
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.set_credit_limit)) },
        text = {
            OutlinedTextField(
                value = limitText,
                onValueChange = { limitText = it },
                label = { Text(stringResource(R.string.credit_limit)) },
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(limitText) }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Composable
private fun BalanceHeader(standing: CustomerStanding) {
    val room = CreditLimit.remainingCents(standing.balanceCents, standing.customer.creditLimitCents)
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
        MoneyText(
            cents = standing.balanceCents,
            style = MaterialTheme.typography.displaySmall,
            signed = standing.balanceCents != 0L,
        )
        Text(
            text = stringResource(
                when {
                    standing.balanceCents > 0 -> R.string.owes
                    standing.balanceCents < 0 -> R.string.in_credit
                    else -> R.string.settled
                },
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (standing.overdueCents > 0) {
            Text(
                text = Money.format(standing.overdueCents) + " " +
                    stringResource(R.string.overdue_by),
                style = MaterialTheme.typography.bodySmall,
                color = LocalMoneyColors.current.owed,
            )
        }
        Text(
            text = if (room == null) {
                stringResource(R.string.no_credit_limit)
            } else {
                stringResource(R.string.credit_limit_room, Money.format(room))
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun EntryRow(entry: Entry, onVoid: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = Dates.day(entry.createdAt),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(labelOf(entry.type)),
                style = MaterialTheme.typography.bodyMedium,
                textDecoration = if (entry.voidedAt != null) TextDecoration.LineThrough else null,
            )
            if (entry.note.isNotEmpty()) {
                Text(
                    text = entry.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            entry.dueAt?.let {
                Text(
                    text = stringResource(R.string.due_date) + ": " + Dates.day(it),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        MoneyText(
            cents = when (entry.type) {
                EntryType.PAYMENT -> -entry.amountCents
                else -> entry.amountCents
            },
            style = MaterialTheme.typography.bodyLarge,
            signed = true,
            colourByDirection = entry.voidedAt == null,
        )
        if (entry.voidedAt == null) {
            TextButton(onClick = onVoid) { Text(stringResource(R.string.void_confirm)) }
        } else {
            Text(
                text = stringResource(R.string.voided),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 12.dp),
            )
        }
    }
}
