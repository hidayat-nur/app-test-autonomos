package com.appautomation.presentation.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.appautomation.presentation.ui.theme.AppRadius
import com.appautomation.presentation.ui.theme.AppSpace
import com.appautomation.presentation.ui.theme.AppTheme

/** Empty state with a reason and (optionally) one action. Left-aligned, not a centred poster. */
@Composable
fun EmptyState(icon: ImageVector, title: String, body: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    val t = AppTheme.tokens
    Column(
        modifier
            .fillMaxWidth()
            .background(t.surfaceAlt, RoundedCornerShape(AppRadius.card))
            .padding(AppSpace.xl)
    ) {
        Icon(icon, contentDescription = null, tint = t.brand, modifier = Modifier.size(32.dp))
        Spacer(Modifier.height(AppSpace.md))
        Text(title, style = MaterialTheme.typography.titleLarge, color = t.ink)
        Spacer(Modifier.height(AppSpace.xs))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = t.muted)
        if (action != null) {
            Spacer(Modifier.height(AppSpace.lg))
            action()
        }
    }
}

@Composable
fun ErrorState(message: String, modifier: Modifier = Modifier, onRetry: (() -> Unit)? = null) {
    val t = AppTheme.tokens
    Column(
        modifier
            .fillMaxWidth()
            .background(t.dangerSoft, RoundedCornerShape(AppRadius.card))
            .padding(AppSpace.xl)
    ) {
        Text("Gagal memuat", style = MaterialTheme.typography.titleLarge, color = t.onDangerSoft)
        Spacer(Modifier.height(AppSpace.xs))
        Text(message, style = MaterialTheme.typography.bodyMedium, color = t.onDangerSoft)
        if (onRetry != null) {
            Spacer(Modifier.height(AppSpace.lg))
            OutlinedButton(onClick = onRetry) { Text("Coba lagi") }
        }
    }
}

/** Skeleton rows standing in for task cards while Firestore loads. */
@Composable
fun SkeletonList(rows: Int = 4, modifier: Modifier = Modifier) {
    val t = AppTheme.tokens
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(AppSpace.sm)) {
        repeat(rows) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(72.dp)
                    .background(t.surfaceAlt, RoundedCornerShape(AppRadius.card))
            )
        }
    }
}

@Composable
fun OfflineBanner(modifier: Modifier = Modifier) {
    val t = AppTheme.tokens
    Row(
        modifier
            .fillMaxWidth()
            .background(t.warnSoft, RoundedCornerShape(AppRadius.control))
            .padding(horizontal = AppSpace.md, vertical = AppSpace.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Default.CloudOff, contentDescription = null, tint = t.onWarnSoft, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(AppSpace.sm))
        Text("Offline — menampilkan data terakhir", style = MaterialTheme.typography.labelLarge, color = t.onWarnSoft)
    }
}

/**
 * "N app pernah gagal di test" — apps the owner flagged with a Warning in the admin web. Tapping it
 * jumps to the first flagged card. Same warn family as the card frame, but a full-width call to attention.
 */
@Composable
fun WarningStrip(count: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val t = AppTheme.tokens
    val shape = RoundedCornerShape(AppRadius.control)
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(shape)
            .background(t.warnSoft)
            .border(2.dp, t.warn, shape)
            .clickable(onClickLabel = "Lihat app yang pernah gagal", onClick = onClick)
            .padding(horizontal = AppSpace.md, vertical = AppSpace.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Default.Warning, contentDescription = null, tint = t.onWarnSoft, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(AppSpace.sm))
        Column(Modifier.weight(1f)) {
            Text("$count app pernah gagal di test", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = t.onWarnSoft)
            Text("Kerjakan lebih teliti · ketuk untuk lihat", style = MaterialTheme.typography.bodySmall, color = t.onWarnSoft)
        }
        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = t.onWarnSoft)
    }
}

/** Three big tabular numbers: Selesai · Gagal · Tersisa. */
@Composable
fun SummaryStrip(done: Int, failed: Int, remaining: Int, modifier: Modifier = Modifier, manual: Int = 0) {
    val t = AppTheme.tokens
    Row(
        modifier
            .fillMaxWidth()
            .background(t.surface, RoundedCornerShape(AppRadius.card))
            .padding(vertical = AppSpace.lg, horizontal = AppSpace.md),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        Stat("Selesai", done, t.ok)
        Stat("Gagal", failed, if (failed > 0) t.danger else t.muted)
        if (manual > 0) Stat("Manual", manual, t.warn)
        Stat("Tersisa", remaining, t.ink)
    }
}

@Composable
private fun Stat(label: String, value: Int, color: androidx.compose.ui.graphics.Color) {
    val t = AppTheme.tokens
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("$value", style = MaterialTheme.typography.displaySmall, color = color, textAlign = TextAlign.Center)
        Text(label, style = MaterialTheme.typography.labelMedium, color = t.muted)
    }
}
