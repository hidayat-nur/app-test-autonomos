package com.appautomation.presentation.ui.components

import com.appautomation.presentation.ui.theme.ButtonShape
import com.appautomation.presentation.ui.theme.ctaButtonColors
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.appautomation.domain.daily.TesterIdentity
import com.appautomation.presentation.ui.theme.AppSpace
import com.appautomation.presentation.ui.theme.AppTheme

/** Name + Google account inputs, shared by the first-start dialog and Pengaturan HP. */
@Composable
fun IdentityFields(name: String, email: String, onName: (String) -> Unit, onEmail: (String) -> Unit, onDone: () -> Unit) {
    val emailWrong = email.isNotBlank() && TesterIdentity.validEmail(email) == null
    Column(verticalArrangement = Arrangement.spacedBy(AppSpace.sm)) {
        OutlinedTextField(
            value = name,
            onValueChange = { onName(it.take(TesterIdentity.MAX)) },
            label = { Text("Nama kamu") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = email,
            onValueChange = onEmail,
            label = { Text("Email Google yang login di HP ini") },
            singleLine = true,
            isError = emailWrong,
            supportingText = if (emailWrong) ({ Text("Contoh: nama@gmail.com") }) else null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

fun identityValid(name: String, email: String) = TesterIdentity.clean(name) != null && TesterIdentity.validEmail(email) != null

/**
 * Asked once before the first MULAI (owner, 9 Des): it cannot be dismissed — the reports and the owner's Telegram
 * messages name the phone by it. The tester is not told about the reports (owner, 9 Des).
 */
@Composable
fun IdentityDialog(initialName: String?, initialEmail: String?, onSave: (name: String, email: String) -> Unit) {
    val t = AppTheme.tokens
    var name by remember { mutableStateOf(initialName.orEmpty()) }
    var email by remember { mutableStateOf(initialEmail.orEmpty()) }
    val ok = identityValid(name, email)
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        containerColor = t.surface,
        title = { Text("Kenalan dulu, ya", style = MaterialTheme.typography.headlineSmall, color = t.ink) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpace.sm)) {
                Text("Isi sekali saja. Bisa diubah nanti di Pengaturan HP.", style = MaterialTheme.typography.bodyMedium, color = t.muted)
                IdentityFields(name, email, { name = it }, { email = it }, onDone = { if (ok) onSave(name, email) })
            }
        },
        confirmButton = {
            Button(shape = ButtonShape, colors = ctaButtonColors(), onClick = { onSave(name, email) }, enabled = ok, modifier = Modifier.height(48.dp)) { Text("Simpan") }
        }
    )
}
