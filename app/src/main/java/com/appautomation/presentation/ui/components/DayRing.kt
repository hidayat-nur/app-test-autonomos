package com.appautomation.presentation.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Power
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.appautomation.domain.daily.DayProgress
import com.appautomation.presentation.ui.theme.AppSpace
import com.appautomation.presentation.ui.theme.AppTheme
import com.appautomation.presentation.viewmodel.DayRingUi

/**
 * "MULAI kerja hari ini" (owner, 29 Nov): one big circle that starts the whole day and then becomes
 * its progress ring. Light juice only — the ring fills smoothly, stage icons pop, a pulse + buzz when
 * done — because the phone usually runs unattended for hours.
 */
@Composable
fun DayRing(
    ui: DayRingUi,
    charging: Boolean,
    onStart: () -> Unit,
    onOpen: () -> Unit,
    onResume: () -> Unit,
    onDismiss: () -> Unit,
    onRetryProblems: () -> Unit,
    modifier: Modifier = Modifier
) {
    val t = AppTheme.tokens
    val haptic = LocalHapticFeedback.current
    val sweep by animateFloatAsState(ui.fraction, tween(700, easing = FastOutSlowInEasing), label = "ring")
    val pulse = remember { Animatable(1f) }
    LaunchedEffect(ui.mode) {
        if (ui.mode == DayRingUi.Mode.DONE) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            pulse.animateTo(1.06f, spring(dampingRatio = 0.4f))
            pulse.animateTo(1f, spring())
        }
    }
    val idle = ui.mode == DayRingUi.Mode.IDLE
    val arcColor = when (ui.mode) {
        DayRingUi.Mode.PAUSED -> t.warn
        DayRingUi.Mode.DONE, DayRingUi.Mode.NOTHING_LEFT -> t.ok
        else -> t.brand
    }
    val onClick: (() -> Unit)? = when (ui.mode) {
        DayRingUi.Mode.IDLE -> onStart
        DayRingUi.Mode.RUNNING, DayRingUi.Mode.PAUSED -> onOpen
        DayRingUi.Mode.DONE, DayRingUi.Mode.ENDED -> onDismiss
        else -> null
    }

    Column(modifier.fillMaxWidth().padding(top = AppSpace.sm), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(236.dp)
                .scale(pulse.value)
                .clip(CircleShape)
                .then(if (onClick != null) Modifier.clickable(onClickLabel = if (idle) "Mulai kerja hari ini" else "Buka", onClick = onClick) else Modifier)
                .semantics { contentDescription = listOfNotNull(ui.title, ui.now, ui.subtitle, ui.footnote).filter { it.isNotBlank() }.joinToString(". ") },
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 16.dp.toPx()
                val inset = stroke / 2
                val arcSize = Size(size.width - stroke, size.height - stroke)
                if (idle) {
                    drawCircle(color = t.cta, radius = size.minDimension / 2)
                } else {
                    drawCircle(color = t.surface, radius = size.minDimension / 2)
                    drawArc(t.border, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                    drawArc(arcColor, -90f, 360f * sweep, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 32.dp)) {
                if (idle) Icon(Icons.Default.PlayArrow, contentDescription = null, tint = t.onCta, modifier = Modifier.size(36.dp))
                Text(
                    ui.title,
                    style = if (idle) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    color = if (idle) t.onCta else t.ink,
                    textAlign = TextAlign.Center
                )
                ui.now?.let {
                    Text(it, style = MaterialTheme.typography.titleSmall, color = t.ink, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                if (ui.subtitle.isNotBlank()) {
                    Text(ui.subtitle, style = MaterialTheme.typography.bodyMedium, color = if (idle) t.onCta else t.muted, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                ui.footnote?.let {
                    Spacer(Modifier.height(4.dp))
                    Text(it, style = MaterialTheme.typography.labelLarge, color = if (idle) t.onCta else t.muted, textAlign = TextAlign.Center)
                }
            }
        }

        ui.next?.let {
            Spacer(Modifier.height(AppSpace.sm))
            Text(it, style = MaterialTheme.typography.labelLarge, color = t.muted, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }

        if (ui.mode == DayRingUi.Mode.PAUSED) {
            ui.pauseReason?.let { reason ->
                Spacer(Modifier.height(AppSpace.md))
                Row(
                    Modifier.fillMaxWidth().background(t.warnSoft, RoundedCornerShape(10.dp)).padding(horizontal = AppSpace.md, vertical = AppSpace.sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Pause, contentDescription = null, tint = t.onWarnSoft, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(AppSpace.sm))
                    Text(reason, style = MaterialTheme.typography.bodyMedium, color = t.onWarnSoft)
                }
            }
            Spacer(Modifier.height(AppSpace.md))
            Button(
                onClick = onResume,
                colors = ButtonDefaults.buttonColors(containerColor = t.cta, contentColor = t.onCta),
                modifier = Modifier.fillMaxWidth().heightIn(min = AppSpace.touch)
            ) { Text("Lanjutkan", style = MaterialTheme.typography.titleMedium) }
        }

        Spacer(Modifier.height(AppSpace.lg))
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(AppSpace.xs)) {
            ui.stages.forEach { row -> StageLine(row) }
        }

        if (ui.mode == DayRingUi.Mode.IDLE || ui.mode == DayRingUi.Mode.RUNNING) {
            Spacer(Modifier.height(AppSpace.md))
            Row(
                Modifier.fillMaxWidth().background(if (charging) t.okSoft else t.warnSoft, RoundedCornerShape(10.dp)).padding(horizontal = AppSpace.md, vertical = AppSpace.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(if (charging) Icons.Default.BatteryChargingFull else Icons.Default.Power, contentDescription = null, tint = if (charging) t.onOkSoft else t.onWarnSoft, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(AppSpace.sm))
                Text(
                    if (charging) "Sedang dicas · HP jangan dipakai selama berjalan" else "Colok charger · HP jangan dipakai selama berjalan",
                    style = MaterialTheme.typography.labelLarge, color = if (charging) t.onOkSoft else t.onWarnSoft
                )
            }
        }
        // Before MULAI: the one check the app cannot do itself (a logged-out Chrome/Play fails every task).
        if (ui.mode == DayRingUi.Mode.IDLE) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = AppSpace.md, vertical = AppSpace.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.AccountCircle, contentDescription = null, tint = t.muted, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(AppSpace.sm))
                Text("Chrome & Play Store login akun tester HP ini", style = MaterialTheme.typography.labelLarge, color = t.muted)
            }
        }
        if (ui.problems > 0 && (ui.mode == DayRingUi.Mode.IDLE || ui.mode == DayRingUi.Mode.DONE || ui.mode == DayRingUi.Mode.NOTHING_LEFT)) {
            TextButton(onClick = onRetryProblems) { Text("Coba lagi yang gagal (${ui.problems})") }
        }
    }
}

@Composable
private fun StageLine(row: DayRingUi.StageRow) {
    val t = AppTheme.tokens
    Row(Modifier.fillMaxWidth().heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
        AnimatedContent(
            targetState = row.state,
            transitionSpec = { (scaleIn(initialScale = 0.5f) + fadeIn()) togetherWith fadeOut() },
            label = "stage-${row.label}"
        ) { state ->
            Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
                when (state) {
                    DayProgress.StageState.RUNNING -> CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.5.dp, color = t.brand)
                    DayProgress.StageState.DONE -> Icon(Icons.Default.CheckCircle, contentDescription = "Selesai", tint = t.ok)
                    DayProgress.StageState.DONE_WITH_PROBLEMS -> Icon(Icons.Default.Warning, contentDescription = "Ada yang gagal", tint = t.warn)
                    DayProgress.StageState.PENDING -> Icon(Icons.Default.RadioButtonUnchecked, contentDescription = "Belum", tint = t.muted)
                    null -> Icon(Icons.Default.Remove, contentDescription = null, tint = t.muted)
                }
            }
        }
        Spacer(Modifier.width(AppSpace.md))
        Text(
            row.label, style = MaterialTheme.typography.titleMedium,
            color = if (row.state == DayProgress.StageState.RUNNING) t.ink else t.ink.copy(alpha = if (row.state == DayProgress.StageState.DONE) 0.7f else 1f),
            modifier = Modifier.weight(1f)
        )
        // At most half the row: "10/10 · 1 jam 5 mnt" wraps instead of squeezing the stage name (360 dp, font 1.3).
        Text(row.detail, style = MaterialTheme.typography.labelLarge, color = t.muted, textAlign = TextAlign.End, modifier = Modifier.weight(1f, fill = false))
    }
}
