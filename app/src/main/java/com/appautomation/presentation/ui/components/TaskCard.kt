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
 * One task row: 4dp status strip on the left, title + package, status chip, optional reason
 * (failed / manual) and a row of manual actions. Exactly one frame, one surface, one chip.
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
    val shape = RoundedCornerShape(AppRadius.card)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(look.cardBg)
            .border(1.dp, if (status == RunStatus.FAILED) t.danger.copy(alpha = 0.5f) else t.border, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .height(IntrinsicSize.Min)
    ) {
        Box(
            Modifier
                .width(4.dp)
                .fillMaxHeight()
                .background(look.strip)
        )
        Column(Modifier.weight(1f).padding(start = AppSpace.md, end = AppSpace.md, top = AppSpace.md, bottom = AppSpace.md)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    color = look.cardFg,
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
                    color = if (status == RunStatus.FAILED || status == RunStatus.NEEDS_MANUAL) look.cardFg else t.muted,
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
                    color = look.cardFg,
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
}
