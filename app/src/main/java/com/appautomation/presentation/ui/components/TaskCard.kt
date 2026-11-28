package com.appautomation.presentation.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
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
@Composable
fun TaskCard(
    title: String,
    subtitle: String,
    status: RunStatus,
    modifier: Modifier = Modifier,
    reason: String? = null,
    badge: (@Composable () -> Unit)? = null,
    /** Owner's "pernah gagal" note from the admin web: thick warn frame + a labelled line. */
    warning: String? = null,
    onClick: (() -> Unit)? = null,
    actions: (@Composable RowScope.() -> Unit)? = null
) {
    val t = AppTheme.tokens
    val look = statusLook(status)
    val shape = RoundedCornerShape(AppRadius.card)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(look.cardBg)
            .border(
                if (warning != null) 2.dp else 1.dp,
                when {
                    warning != null -> t.warn
                    status == RunStatus.FAILED -> t.danger.copy(alpha = 0.5f)
                    else -> t.border
                },
                shape
            )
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
            if (warning != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .padding(top = AppSpace.sm)
                        .clip(RoundedCornerShape(AppRadius.control))
                        .background(t.warnSoft)
                        .padding(horizontal = AppSpace.sm, vertical = 4.dp)
                ) {
                    Icon(
                        Icons.Default.Warning,
                        contentDescription = null,
                        tint = t.onWarnSoft,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(AppSpace.xs))
                    Text("Pernah gagal: \"$warning\"", style = MaterialTheme.typography.labelLarge, color = t.onWarnSoft)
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
                Row(
                    modifier = Modifier.padding(top = AppSpace.sm),
                    horizontalArrangement = Arrangement.spacedBy(AppSpace.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    content = actions
                )
            }
        }
    }
}
