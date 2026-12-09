package com.appautomation.presentation.ui.components.night

import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.appautomation.presentation.ui.theme.AppTheme
import com.appautomation.presentation.ui.theme.ButtonShape

/**
 * Second action on the night surface (spec rombak §7): a quiet filled field in surfaceAlt, 12 dp corners.
 * Replaces Material's outlined button, whose thin outline almost vanished on the dark background.
 */
@Composable
fun SecondaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    /** Text/icon colour; danger for Hentikan so a stop never looks like the main action. */
    contentColor: Color? = null,
    content: @Composable RowScope.() -> Unit
) {
    val t = AppTheme.tokens
    Button(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = ButtonShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = t.surfaceAlt, contentColor = contentColor ?: t.ink,
            disabledContainerColor = t.surfaceAlt.copy(alpha = 0.5f), disabledContentColor = t.muted
        ),
        content = content
    )
}
