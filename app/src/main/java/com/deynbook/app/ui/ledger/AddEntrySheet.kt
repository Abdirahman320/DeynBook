package com.deynbook.app.ui.ledger

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.deynbook.app.R
import com.deynbook.app.domain.CreditLimit
import com.deynbook.app.domain.Dates
import com.deynbook.app.domain.EntryInputError
import com.deynbook.app.domain.EntryType
import com.deynbook.app.domain.Money
import com.deynbook.app.ui.theme.LocalMoneyColors

/**
 * The sheet that records one line. It warns when a debt would take the customer past
 * their limit, but it does not block: the shopkeeper decides, not the app.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEntrySheet(
    types: List<EntryType>,
    initialType: EntryType,
    initialAmountText: String,
    balanceCents: Long,
    creditLimitCents: Long,
    onDismiss: () -> Unit,
    onSave: (type: EntryType, amountText: String, note: String, dueAt: Long?) -> EntryInputError?,
) {
    var type by rememberSaveable { mutableStateOf(initialType) }
    var amount by rememberSaveable { mutableStateOf(initialAmountText) }
    var note by rememberSaveable { mutableStateOf("") }
    var dueAt by rememberSaveable { mutableStateOf<Long?>(null) }
    var error by rememberSaveable { mutableStateOf<EntryInputError?>(null) }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }

    val newDebtCents = if (type == EntryType.DEBT) Money.parseToCents(amount) ?: 0L else 0L
    val overLimit = CreditLimit.wouldExceed(balanceCents, newDebtCents, creditLimitCents)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.add_entry),
                style = MaterialTheme.typography.titleLarge,
            )

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                types.forEachIndexed { index, option ->
                    SegmentedButton(
                        selected = option == type,
                        onClick = {
                            type = option
                            error = null
                            if (option != EntryType.DEBT) dueAt = null
                        },
                        shape = SegmentedButtonDefaults.itemShape(index, types.size),
                    ) {
                        Text(stringResource(labelOf(option)))
                    }
                }
            }

            OutlinedTextField(
                value = amount,
                onValueChange = { amount = it; error = null },
                label = { Text(stringResource(R.string.amount_label)) },
                singleLine = true,
                isError = error == EntryInputError.AMOUNT_INVALID,
                supportingText = {
                    if (error == EntryInputError.AMOUNT_INVALID) {
                        Text(stringResource(R.string.error_amount_invalid))
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = note,
                onValueChange = { note = it; error = null },
                label = { Text(stringResource(R.string.note_label)) },
                singleLine = true,
                isError = error == EntryInputError.NOTE_TOO_LONG,
                supportingText = {
                    if (error == EntryInputError.NOTE_TOO_LONG) {
                        Text(stringResource(R.string.error_note_too_long))
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )

            if (type == EntryType.DEBT) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    val chosen = dueAt
                    TextButton(onClick = { showDatePicker = true }) {
                        Text(
                            if (chosen == null) {
                                stringResource(R.string.no_due_date)
                            } else {
                                stringResource(R.string.due_date) + ": " + Dates.day(chosen)
                            },
                        )
                    }
                    if (chosen != null) {
                        TextButton(onClick = { dueAt = null }) {
                            Text(stringResource(R.string.clear_due_date))
                        }
                    }
                }
                if (error == EntryInputError.DUE_DATE_IN_PAST) {
                    Text(
                        text = stringResource(R.string.error_due_date_in_past),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            if (overLimit) {
                Text(
                    text = stringResource(
                        R.string.over_limit_warning,
                        Money.format(creditLimitCents),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalMoneyColors.current.owed,
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
                Button(
                    onClick = {
                        val result = onSave(type, amount, note, dueAt)
                        error = result
                        if (result == null) onDismiss()
                    },
                ) { Text(stringResource(R.string.save)) }
            }
        }
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = dueAt)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        dueAt = pickerState.selectedDateMillis
                        error = null
                        showDatePicker = false
                    },
                ) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        ) { DatePicker(state = pickerState) }
    }
}

/** The word for a kind of entry, in one place so every screen says the same thing. */
internal fun labelOf(type: EntryType): Int = when (type) {
    EntryType.DEBT -> R.string.entry_debt
    EntryType.PAYMENT -> R.string.entry_payment
    EntryType.SALE -> R.string.entry_sale
}
