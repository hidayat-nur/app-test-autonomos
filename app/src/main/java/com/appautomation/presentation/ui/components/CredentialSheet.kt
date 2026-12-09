package com.appautomation.presentation.ui.components

import com.appautomation.presentation.ui.components.night.SecondaryButton
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import com.appautomation.data.model.DailyTask
import com.appautomation.presentation.ui.theme.AppSpace
import com.appautomation.presentation.ui.theme.AppTheme

/** Username / password with copy buttons, for the manual login fallback. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CredentialSheet(task: DailyTask, onDismiss: () -> Unit) {
    val t = AppTheme.tokens
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    fun copy(label: String, value: String) {
        clipboard.setText(AnnotatedString(value))
        Toast.makeText(context, "$label disalin", Toast.LENGTH_SHORT).show()
    }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = t.surface) {
        Column(Modifier.padding(horizontal = AppSpace.xl).padding(bottom = AppSpace.xxl)) {
            Text("Login ${task.appName}", style = MaterialTheme.typography.titleLarge, color = t.ink)
            Spacer(Modifier.height(AppSpace.lg))
            CredentialRow("Username", task.credentialUsername) { copy("Username", it) }
            if (task.credentialPassword.isNotEmpty()) {
                Spacer(Modifier.height(AppSpace.md))
                CredentialRow("Password", task.credentialPassword) { copy("Password", it) }
            }
        }
    }
}

@Composable
private fun CredentialRow(label: String, value: String, onCopy: (String) -> Unit) {
    val t = AppTheme.tokens
    Column(Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = t.muted)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(value, style = MaterialTheme.typography.bodyLarge, color = t.ink, modifier = Modifier.weight(1f))
            SecondaryButton(onClick = { onCopy(value) }) { Text("Salin") }
        }
    }
}
