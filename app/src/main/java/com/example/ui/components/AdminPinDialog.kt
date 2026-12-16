package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp

@Composable
fun AdminPinDialog(
    isFirstTimeSetup: Boolean = false,
    errorText: String?,
    onDismiss: () -> Unit,
    onSubmitPin: (String) -> Unit
) {
    var pinInput by remember { mutableStateOf("") }
    var showPin by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.AdminPanelSettings,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary
            )
        },
        title = {
            Text(
                text = if (isFirstTimeSetup) "Buat PIN Admin" else "Akses Pengaturan Admin",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = if (isFirstTimeSetup) {
                        "Buat PIN Admin minimal 4 angka untuk mengamankan Menu Admin, server CasaOS, dan daftar guru."
                    } else {
                        "Masukkan PIN Admin atau Token Dinamis 6 digit (dari Web/Telegram) untuk membuka Menu Admin & opsi matikan sementara aplikasi."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { next ->
                        pinInput = next.filter { it.isDigit() }.take(8)
                    },
                    label = { Text(if (isFirstTimeSetup) "PIN Admin Baru" else "PIN Admin / Token 6 Digit") },
                    placeholder = { Text(if (isFirstTimeSetup) "Minimal 4 angka" else "PIN Admin atau Token 6 digit") },
                    singleLine = true,
                    visualTransformation = if (showPin) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    trailingIcon = {
                        IconButton(
                            onClick = { showPin = !showPin },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("admin_pin_visibility_toggle")
                        ) {
                            Icon(
                                imageVector = if (showPin) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (showPin) "Sembunyikan PIN" else "Tampilkan PIN"
                            )
                        }
                    },
                    isError = errorText != null,
                    supportingText = errorText?.let { err ->
                        { Text(text = err, color = MaterialTheme.colorScheme.error) }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_pin_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmitPin(pinInput) },
                enabled = pinInput.length >= 4,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("admin_pin_confirm_button")
            ) {
                Text("Masuk")
            }
        },
        dismissButton = {
            Row {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("admin_pin_cancel_button")
                ) {
                    Text("Batal")
                }
            }
        }
    )
}
