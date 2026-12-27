package com.deynbook.app.ui.customers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.deynbook.app.R
import com.deynbook.app.domain.CustomerInput
import com.deynbook.app.domain.CustomerInputError

@Composable
fun AddCustomerDialog(
    onDismiss: () -> Unit,
    onSave: (name: String, phone: String) -> Unit,
) {
    // State: when one of these changes, Compose redraws the parts that read it.
    // rememberSaveable keeps the typed text when the phone is rotated.
    var name by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<CustomerInputError?>(null) }

    val nameError = error == CustomerInputError.NAME_REQUIRED
    val phoneError = error == CustomerInputError.PHONE_INVALID

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_customer)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; error = null },
                    label = { Text(stringResource(R.string.name_label)) },
                    singleLine = true,
                    isError = nameError,
                    supportingText = {
                        if (nameError) Text(stringResource(R.string.error_name_required))
                    },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                    ),
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it; error = null },
                    label = { Text(stringResource(R.string.phone_label)) },
                    singleLine = true,
                    isError = phoneError,
                    supportingText = {
                        if (phoneError) Text(stringResource(R.string.error_phone_invalid))
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    error = CustomerInput.validate(name, phone)
                    if (error == null) onSave(name, phone)
                },
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}
