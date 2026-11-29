package com.appautomation.presentation.ui.components

import androidx.compose.foundation.background
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.appautomation.domain.daily.Stage
import com.appautomation.presentation.ui.theme.AppSpace
import com.appautomation.presentation.ui.theme.AppTheme

/** Operator-facing names for the pipeline stations. */
fun Stage.label(): String = when (this) {
    Stage.UNINSTALL -> "Hapus"
    Stage.INSTALL -> "Install baru"
    Stage.UPDATE -> "Update"
    Stage.RATE -> "Rating"
}

/**
 * Section header shaped like a station on the rail: a dot (filled when done, amber when
 * active), the stage name and "3/5 selesai · 1 gagal". Signature shape of the identity.
 */
@Composable
fun StageHeader(
    title: String,
    done: Int,
    total: Int,
    failed: Int = 0,
    active: Boolean = false,
    modifier: Modifier = Modifier,
    /** Non-null = foldable section (Today folds finished stages); shows a chevron and is tappable. */
    expanded: Boolean? = null,
    onClick: (() -> Unit)? = null
) {
    val t = AppTheme.tokens
    val complete = total > 0 && done >= total
    val dot = when {
        active -> t.cta
        complete -> t.ok
        else -> t.border
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = AppSpace.lg, bottom = AppSpace.sm)
            .then(
                if (onClick != null) Modifier.heightIn(min = 48.dp)
                    .clickable(onClickLabel = if (expanded == true) "Lipat" else "Tampilkan", onClick = onClick)
                else Modifier
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(12.dp)
                .background(dot, CircleShape)
        )
        Spacer(Modifier.width(AppSpace.md))
        Text(title, style = MaterialTheme.typography.titleLarge, color = t.ink, modifier = Modifier.weight(1f))
        if (total > 0) {
            val summary = buildString {
                append("$done/$total selesai")
                if (failed > 0) append(" · $failed gagal")
            }
            Text(summary, style = MaterialTheme.typography.labelLarge, color = if (failed > 0) t.danger else t.muted)
        }
        if (expanded != null) {
            Spacer(Modifier.width(AppSpace.xs))
            androidx.compose.material3.Icon(
                if (expanded) androidx.compose.material.icons.Icons.Default.ExpandLess else androidx.compose.material.icons.Icons.Default.ExpandMore,
                contentDescription = null, tint = t.muted
            )
        }
    }
}

/** Vertical rail with one dot per stage; used on the Run screen. */
@Composable
fun StageRail(stages: List<Stage>, current: Stage?, completed: Set<Stage>, modifier: Modifier = Modifier, failed: Set<Stage> = emptySet()) {
    val t = AppTheme.tokens
    Column(modifier) {
        stages.forEachIndexed { i, stage ->
            val color = when {
                stage == current -> t.cta
                stage in failed -> t.danger
                stage in completed -> t.ok
                else -> t.border
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(14.dp).background(color, CircleShape))
                Spacer(Modifier.width(AppSpace.md))
                Text(
                    stage.label(),
                    style = if (stage == current) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                    color = if (stage == current) t.ink else t.muted
                )
            }
            if (i < stages.lastIndex) {
                Box(
                    Modifier
                        .padding(start = 6.dp)
                        .width(3.dp)
                        .size(width = 3.dp, height = 20.dp)
                        .background(if (stage in completed) t.ok else t.border)
                )
            }
        }
    }
}
