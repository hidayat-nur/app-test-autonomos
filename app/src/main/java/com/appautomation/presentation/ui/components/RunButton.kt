package com.appautomation.presentation.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.appautomation.presentation.ui.theme.AppRadius
import com.appautomation.presentation.ui.theme.AppSpace
import com.appautomation.presentation.ui.theme.AppTheme
import com.appautomation.presentation.ui.theme.ButtonShape

/** The one big amber push button (64dp). Title + a small line underneath ("12 task · 3 tahap"). */
@Composable
fun RunButton(
    title: String,
    subtitle: String? = null,
    enabled: Boolean = true,
    icon: ImageVector = Icons.Default.PlayArrow,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val t = AppTheme.tokens
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = ButtonShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = t.cta,
            contentColor = t.onCta,
            disabledContainerColor = t.surfaceAlt,
            disabledContentColor = t.muted
        ),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp, pressedElevation = 0.dp),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = AppSpace.runButton)   // grows with large font sizes instead of clipping the subtitle
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(AppSpace.md))
            Column {
                Text(title, style = MaterialTheme.typography.titleLarge)
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
