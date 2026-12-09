package com.appautomation.presentation.ui.components.night

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.appautomation.domain.daily.DayProgress.StageState
import com.appautomation.presentation.ui.theme.AppAutomationTheme
import com.appautomation.presentation.ui.theme.AppTheme
import com.appautomation.presentation.viewmodel.DayRingUi

/**
 * The shift board (spec rombak §3): label left, number right, hairline between rows, no cards.
 * The running stage is amber; a finished stage gets a small tick that pops in.
 */
@Composable
fun SummaryRows(stages: List<DayRingUi.StageRow>, modifier: Modifier = Modifier) {
    val t = AppTheme.tokens
    Column(modifier.fillMaxWidth()) {
        stages.forEachIndexed { i, row -> key(row.label) {
            if (i > 0) Divider(color = t.line, thickness = 1.dp)
            val color = when (row.state) {
                StageState.RUNNING -> t.cta
                StageState.DONE_WITH_PROBLEMS -> t.warn
                StageState.DONE -> t.ink
                else -> t.muted
            }
            val spoken = when (row.state) {
                StageState.RUNNING -> "sedang berjalan"
                StageState.DONE -> "selesai"
                StageState.DONE_WITH_PROBLEMS -> "selesai, ada yang perlu dicek"
                else -> "belum"
            }
            Row(
                Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(vertical = 8.dp).semantics(mergeDescendants = true) {
                    contentDescription = "${row.label}, ${row.detail}, $spoken"
                },
                verticalAlignment = Alignment.CenterVertically
            ) {
                StateMark(row.state, color)
                Spacer(Modifier.width(10.dp))
                Text(
                    row.label, style = MaterialTheme.typography.titleMedium, color = color,
                    fontWeight = if (row.state == StageState.RUNNING) FontWeight.SemiBold else FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
                // At most half the row: "10/10 · 1 jam 5 mnt" wraps instead of squeezing the stage name (360 dp, font 1.3).
                Text(
                    row.detail, style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                    color = color, fontWeight = FontWeight.Normal, textAlign = TextAlign.End, modifier = Modifier.weight(1f)
                )
            }
        } }
    }
}

@Composable
private fun StateMark(state: StageState?, color: Color) {
    val t = AppTheme.tokens
    val reduceMotion = rememberReduceMotion()
    AnimatedContent(
        targetState = state,
        transitionSpec = {
            if (reduceMotion) fadeIn() togetherWith fadeOut()
            else (scaleIn(spring(dampingRatio = 0.45f, stiffness = 500f), initialScale = 0.3f) + fadeIn()) togetherWith fadeOut()
        },
        label = "mark"
    ) { s ->
        Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) {
            when (s) {
                StageState.DONE -> Icon(Icons.Default.Check, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
                StageState.DONE_WITH_PROBLEMS -> Icon(Icons.Default.PriorityHigh, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
                StageState.RUNNING -> Box(Modifier.size(8.dp).background(t.cta, CircleShape))
                else -> Box(Modifier.size(6.dp).background(t.line, CircleShape))
            }
        }
    }
}

@Preview
@Composable
private fun SummaryRowsPreview() = AppAutomationTheme {
    Column(Modifier.background(AppTheme.tokens.background).padding(16.dp)) {
        SummaryRows(
            listOf(
                DayRingUi.StageRow("Hapus", "3/3 · 2 mnt", StageState.DONE, 1f),
                DayRingUi.StageRow("Install baru", "4/12", StageState.RUNNING, 0.33f),
                DayRingUi.StageRow("Rating", "0/7", StageState.PENDING),
                DayRingUi.StageRow("Test semua", "10 app", StageState.PENDING)
            )
        )
        Spacer(Modifier.height(8.dp))
    }
}
