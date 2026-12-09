package com.appautomation.presentation.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Divider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.appautomation.domain.daily.RunStatus
import com.appautomation.presentation.ui.theme.AppRadius
import com.appautomation.presentation.ui.theme.AppSpace
import com.appautomation.presentation.ui.theme.AppTheme

/**
 * One task row on the night shift board (spec rombak §7): no card — a 3 dp status strip on the left,
 * title + package, status chip, optional reason (failed / manual), manual actions, a hairline below.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TaskCard(
    title: String,
    subtitle: String,
    status: RunStatus,
    modifier: Modifier = Modifier,
    reason: String? = null,
    badge: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    actions: (@Composable () -> Unit)? = null
) {
    val t = AppTheme.tokens
    val look = statusLook(status)
    val flagged = status == RunStatus.FAILED || status == RunStatus.NEEDS_MANUAL
    Column(modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .height(IntrinsicSize.Min)
        ) {
            Box(
                Modifier
                    .padding(vertical = AppSpace.md)
                    .width(3.dp)
                    .fillMaxHeight()
                    .background(look.strip, RoundedCornerShape(2.dp))
            )
            Column(Modifier.weight(1f).padding(start = AppSpace.md, top = AppSpace.md, bottom = AppSpace.md)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleMedium,
                        color = t.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(AppSpace.sm))
                    StatusChip(status)
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = t.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (badge != null) {
                        Spacer(Modifier.width(AppSpace.sm))
                        badge()
                    }
                }
                if (!reason.isNullOrBlank()) {
                    Text(
                        reason,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (flagged) look.strip else t.muted,
                        modifier = Modifier.padding(top = AppSpace.sm)
                    )
                }
                if (actions != null) {
                    // Wraps instead of spilling past the card on 360 dp phones / large font (three buttons on Install).
                    FlowRow(
                        modifier = Modifier.padding(top = AppSpace.sm),
                        horizontalArrangement = Arrangement.spacedBy(AppSpace.sm),
                        verticalArrangement = Arrangement.spacedBy(AppSpace.xs)
                    ) { actions() }
                }
            }
        }
        Divider(color = t.line, thickness = 1.dp)
    }
}
