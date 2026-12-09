package com.appautomation.presentation.ui.components.night

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.appautomation.domain.daily.DayProgress.StageState
import com.appautomation.presentation.ui.theme.AppAutomationTheme
import com.appautomation.presentation.ui.theme.AppTheme
import com.appautomation.presentation.viewmodel.DayRingUi

/**
 * The LED level bar (spec rombak §3): one segment per stage. Done = ink, done with problems = warn,
 * the running stage fills amber as its tasks are handled, the rest stay dark. Decorative for screen
 * readers — the summary rows below say the same in words.
 */
@Composable
fun StageSegments(stages: List<DayRingUi.StageRow>, modifier: Modifier = Modifier) {
    val t = AppTheme.tokens
    val reduceMotion = rememberReduceMotion()
    Row(modifier.fillMaxWidth().height(6.dp).clearAndSetSemantics { }, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        stages.forEach { row -> key(row.label) {
            val target = when (row.state) {
                StageState.DONE, StageState.DONE_WITH_PROBLEMS -> 1f
                StageState.RUNNING -> row.fraction.coerceIn(0.04f, 1f)   // a sliver of amber the moment it starts
                else -> 0f
            }
            val fill by animateFloatAsState(target, if (reduceMotion) tween(0) else tween(600, easing = FastOutSlowInEasing), label = "seg-${row.label}")
            val color = when (row.state) {
                StageState.DONE_WITH_PROBLEMS -> t.warn
                StageState.RUNNING -> t.cta
                else -> t.ink
            }
            Canvas(Modifier.weight(1f).height(6.dp)) {
                val r = CornerRadius(size.height / 2)
                drawRoundRect(t.line, cornerRadius = r)
                if (fill > 0f) drawRoundRect(color, size = Size(size.width * fill, size.height), cornerRadius = r)
            }
        } }
    }
}

@Preview
@Composable
private fun StageSegmentsPreview() = AppAutomationTheme {
    Box(Modifier.background(AppTheme.tokens.background).padding(16.dp)) {
        StageSegments(
            listOf(
                DayRingUi.StageRow("Hapus", "3/3", StageState.DONE, 1f),
                DayRingUi.StageRow("Install baru", "4/12", StageState.RUNNING, 0.33f),
                DayRingUi.StageRow("Rating", "0/7", StageState.PENDING),
                DayRingUi.StageRow("Test semua", "10 app", StageState.PENDING)
            )
        )
    }
}
