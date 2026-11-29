package com.appautomation.presentation.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.appautomation.domain.daily.RunStatus
import com.appautomation.presentation.ui.theme.AppRadius
import com.appautomation.presentation.ui.theme.AppTheme
import com.appautomation.presentation.ui.theme.AppTokens

/** Colours + copy for one status. Single source so chip, strip and card agree. */
class StatusLook(
    val label: String,
    val icon: ImageVector,
    val strip: Color,      // 4dp bar at the card's left edge
    val chipBg: Color,
    val chipFg: Color,
    val cardBg: Color,     // card surface (soft tint for failed / manual)
    val cardFg: Color
)

@Composable
fun statusLook(status: RunStatus, t: AppTokens = AppTheme.tokens): StatusLook = when (status) {
    RunStatus.PENDING -> StatusLook("Belum", Icons.Default.RadioButtonUnchecked, t.border, t.surfaceAlt, t.ink, t.surface, t.ink)
    RunStatus.RUNNING -> StatusLook("Berjalan", Icons.Default.MoreHoriz, t.cta, t.cta, t.onCta, t.surface, t.ink)
    // Dark mode: ok/danger are light tints there, so the chip text goes dark (white was ~1.8:1 on the A71).
    RunStatus.DONE -> StatusLook("Selesai", Icons.Default.Check, t.ok, t.ok, if (t.isDark) t.background else Color.White, t.surface, t.muted)
    RunStatus.FAILED -> StatusLook("Gagal", Icons.Default.Close, t.danger, t.danger, if (t.isDark) t.background else Color.White, t.dangerSoft, t.onDangerSoft)
    RunStatus.NEEDS_MANUAL -> StatusLook("Perlu manual", Icons.Default.Build, t.warn, t.warn, if (t.isDark) t.onCta else Color.White, t.warnSoft, t.onWarnSoft)
    RunStatus.SKIPPED -> StatusLook("Dilewati", Icons.Default.Remove, t.border, t.surfaceAlt, t.muted, t.surface, t.muted)
}

/** Solid status chip — never pastel (house-ui "tidak pucat"). */
@Composable
fun StatusChip(status: RunStatus, modifier: Modifier = Modifier, label: String? = null) {
    val look = statusLook(status)
    Row(
        modifier = modifier
            .height(24.dp)
            .background(look.chipBg, RoundedCornerShape(AppRadius.control / 2))
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(look.icon, contentDescription = null, tint = look.chipFg, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text(label ?: look.label, style = MaterialTheme.typography.labelMedium, color = look.chipFg)
    }
}
