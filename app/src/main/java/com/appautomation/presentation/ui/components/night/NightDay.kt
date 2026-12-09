package com.appautomation.presentation.ui.components.night

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Power
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import com.appautomation.presentation.ui.theme.AppRadius
import com.appautomation.presentation.ui.theme.AppSpace
import com.appautomation.presentation.ui.theme.AppTheme
import com.appautomation.presentation.ui.theme.ButtonShape
import com.appautomation.presentation.viewmodel.DayRingUi
import com.appautomation.presentation.viewmodel.DayRingUi.Mode

/**
 * "Hari ini" in Mode Malam (spec rombak §6). Before the run: one round MULAI button. Once pressed it
 * gives way to the production counter — stage, big "4/12", app, stage segments, shift-board rows.
 * Replaces the old DayRing; same callbacks, so TodayScreen's wiring did not change.
 */
@OptIn(ExperimentalAnimationApi::class)   // transition.targetState: the leaving orb stops taking taps
@Composable
fun NightDay(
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
    val reduceMotion = rememberReduceMotion()
    val pulse = remember { Animatable(1f) }
    LaunchedEffect(ui.mode) {
        if (ui.mode == Mode.DONE) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            if (!reduceMotion) {
                pulse.animateTo(1.06f, spring(dampingRatio = 0.4f))
                pulse.animateTo(1f, spring())
            }
        }
    }

    // One tap starts the day: ignore taps until the mode has left IDLE (the orb fades for ~200 ms first).
    // If the start is refused (toast "Tidak ada yang tersisa", "Masih ada proses"), the orb unlocks again.
    var starting by remember { mutableStateOf(false) }
    LaunchedEffect(ui.mode) { if (ui.mode != Mode.IDLE) starting = false }
    LaunchedEffect(starting) { if (starting) { delay(2000); starting = false } }

    Column(modifier.fillMaxWidth().padding(top = AppSpace.sm)) {
        // Keyed by hero, carrying its own ui: the leaving orb keeps "MULAI" (it read "30%" before).
        AnimatedContent(
            targetState = ui,
            contentKey = { heroOf(it.mode) },
            transitionSpec = {
                if (reduceMotion) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                else (fadeIn(tween(250, delayMillis = 120)) + slideInVertically(spring(dampingRatio = 0.85f, stiffness = 300f)) { it / 4 }) togetherWith
                    (fadeOut(tween(160)) + scaleOut(tween(200), targetScale = 0.85f))
            },
            label = "hero"
        ) { shown ->
            when (heroOf(shown.mode)) {
                Hero.ORB -> Box(Modifier.fillMaxWidth().padding(vertical = AppSpace.lg), contentAlignment = Alignment.Center) {
                    StartOrb(
                        label = shown.title, caption = shown.footnote,
                        enabled = !starting && transition.targetState == EnterExitState.Visible,
                        onClick = { starting = true; onStart() }
                    )
                }
                Hero.COUNT -> CountHero(shown)
                Hero.WORD -> WordHero(shown, Modifier.graphicsLayer { scaleX = pulse.value; scaleY = pulse.value })
                Hero.LOADING -> Column(Modifier.fillMaxWidth().padding(vertical = AppSpace.lg), verticalArrangement = Arrangement.spacedBy(AppSpace.md)) {
                    Box(Modifier.width(96.dp).height(14.dp).background(t.line, RoundedCornerShape(4.dp)))
                    Box(Modifier.width(200.dp).height(72.dp).background(t.line, RoundedCornerShape(8.dp)))
                }
            }
        }

        if (ui.mode == Mode.PAUSED) {
            ui.pauseReason?.let { NoticeLine(Icons.Default.Pause, it, t.warnSoft, t.onWarnSoft, Modifier.padding(top = AppSpace.md)) }
            Button(
                onClick = onResume,
                colors = ButtonDefaults.buttonColors(containerColor = t.cta, contentColor = t.onCta),
                shape = ButtonShape,
                modifier = Modifier.fillMaxWidth().padding(top = AppSpace.md).heightIn(min = 52.dp)
            ) { Text("Lanjutkan", style = MaterialTheme.typography.titleMedium) }
        }

        if (ui.stages.isNotEmpty()) {
            StageSegments(ui.stages, Modifier.padding(top = AppSpace.xl))
            SummaryRows(ui.stages, Modifier.padding(top = AppSpace.sm))
        }

        when (ui.mode) {
            Mode.RUNNING, Mode.PAUSED -> SecondaryButton(onOpen, Modifier.fillMaxWidth().padding(top = AppSpace.md).heightIn(min = AppSpace.touch)) { Text("Lihat progres", style = MaterialTheme.typography.titleSmall) }
            Mode.DONE, Mode.ENDED -> SecondaryButton(onDismiss, Modifier.fillMaxWidth().padding(top = AppSpace.md).heightIn(min = AppSpace.touch)) { Text("Tutup", style = MaterialTheme.typography.titleSmall) }
            else -> Unit
        }

        if (ui.mode == Mode.IDLE || ui.mode == Mode.RUNNING) {
            NoticeLine(
                if (charging) Icons.Default.BatteryChargingFull else Icons.Default.Power,
                if (charging) "Sedang dicas · HP jangan dipakai selama berjalan" else "Colok charger · HP jangan dipakai selama berjalan",
                if (charging) t.okSoft else t.warnSoft, if (charging) t.onOkSoft else t.onWarnSoft,
                Modifier.padding(top = AppSpace.lg)
            )
        }
        // Before MULAI: the one check the app cannot do itself (a logged-out Chrome/Play fails every task).
        if (ui.mode == Mode.IDLE) {
            Row(Modifier.fillMaxWidth().padding(horizontal = AppSpace.md, vertical = AppSpace.sm), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.AccountCircle, contentDescription = null, tint = t.muted, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(AppSpace.sm))
                Text("Chrome & Play Store login akun tester HP ini", style = MaterialTheme.typography.labelLarge, color = t.muted)
            }
        }
        if (ui.problems > 0 && (ui.mode == Mode.IDLE || ui.mode == Mode.DONE || ui.mode == Mode.NOTHING_LEFT)) {
            TextButton(onClick = onRetryProblems, modifier = Modifier.heightIn(min = AppSpace.touch)) {
                Text("Coba lagi yang gagal (${ui.problems})", style = MaterialTheme.typography.titleSmall, color = t.brand)
            }
        }
    }
}

private enum class Hero { LOADING, ORB, COUNT, WORD }

private fun heroOf(mode: Mode) = when (mode) {
    Mode.LOADING -> Hero.LOADING
    Mode.IDLE -> Hero.ORB
    Mode.RUNNING, Mode.PAUSED -> Hero.COUNT
    Mode.DONE, Mode.ENDED, Mode.NOTHING_LEFT -> Hero.WORD
}

/** Running / paused: STAGE · big count · app · next. */
@Composable
private fun CountHero(ui: DayRingUi) {
    val t = AppTheme.tokens
    val paused = ui.mode == Mode.PAUSED
    Column(Modifier.fillMaxWidth().padding(top = AppSpace.lg)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                listOfNotNull(if (paused) "DIJEDA" else null, (ui.stage ?: "Menyiapkan").uppercase()).joinToString(" · "),
                style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 1.2.sp),
                color = if (paused) t.warn else t.cta,
                modifier = Modifier.weight(1f).semantics { heading() }
            )
            if (!paused) ui.footnote?.let { Text(it, style = MaterialTheme.typography.labelLarge, color = t.muted) }
        }
        val count = ui.count
        if (count != null) BigCount(count.first, count.second, Modifier.padding(top = AppSpace.xs))
        else BigWord(ui.title, t.ink, Modifier.padding(top = AppSpace.xs))
        ui.app?.let {
            Text(it, style = MaterialTheme.typography.titleLarge, color = t.ink, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = AppSpace.xs))
        } ?: ui.subtitle.takeIf { it.isNotBlank() && count == null }?.let {
            Text(it, style = MaterialTheme.typography.titleMedium, color = t.muted, modifier = Modifier.padding(top = AppSpace.xs))
        }
        ui.next?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = t.muted, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}

/** Done / stopped / nothing left: one big word and one sentence. */
@Composable
private fun WordHero(ui: DayRingUi, modifier: Modifier) {
    val t = AppTheme.tokens
    val color = when {
        ui.mode == Mode.ENDED -> t.warn
        ui.problems > 0 -> t.warn
        else -> t.ok
    }
    Column(modifier.fillMaxWidth().padding(top = AppSpace.lg)) {
        BigWord(ui.title.uppercase(), color, Modifier.semantics { heading() })
        if (ui.subtitle.isNotBlank()) Text(ui.subtitle, style = MaterialTheme.typography.titleMedium, color = t.ink, modifier = Modifier.padding(top = AppSpace.xs))
    }
}

@Composable
private fun NoticeLine(icon: ImageVector, text: String, bg: Color, fg: Color, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().background(bg, RoundedCornerShape(AppRadius.control)).padding(horizontal = AppSpace.md, vertical = AppSpace.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(AppSpace.sm))
        Text(text, style = MaterialTheme.typography.labelLarge, color = fg)
    }
}
