package com.appautomation.presentation.ui.components.night

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.appautomation.presentation.ui.theme.AppAutomationTheme
import com.appautomation.presentation.ui.theme.AppTheme

/**
 * The machine start button (spec rombak §3): one amber disc inside a dark bezel. Pressing sinks it a little
 * and buzzes once. While waiting, the bezel's amber light breathes slowly — the only idle motion on the screen.
 */
@Composable
fun StartOrb(
    label: String,
    caption: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 208.dp,
    /** False while the orb is leaving: a second tap during the fade must not start the day twice (review). */
    enabled: Boolean = true
) {
    val t = AppTheme.tokens
    val haptic = LocalHapticFeedback.current
    val reduceMotion = rememberReduceMotion()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.95f else 1f, spring(dampingRatio = 0.55f, stiffness = 600f), label = "orb-press")
    // Kept as State and read only inside the Canvas: reading it here recomposed the orb every frame (review).
    val glow = if (reduceMotion) null else rememberInfiniteTransition(label = "orb-breathe")
        .animateFloat(0.25f, 0.75f, infiniteRepeatable(tween(2200), RepeatMode.Reverse), label = "orb-glow")

    Box(
        modifier
            .size(size)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClickLabel = "Mulai kerja hari ini") {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2
            val ring = 3.dp.toPx()
            // Dark bezel with a thin breathing signal ring at its rim (a wide translucent band read as muddy olive).
            drawCircle(t.surfaceAlt, radius = r)
            drawCircle(t.cta.copy(alpha = glow?.value ?: 0.5f), radius = r - ring / 2, style = Stroke(ring))
            drawCircle(t.cta, radius = r - 14.dp.toPx())
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(horizontal = 36.dp)) {
            Text(label, style = MaterialTheme.typography.displayMedium, color = t.onCta, textAlign = TextAlign.Center, maxLines = 1)
            caption?.let { Text(it, style = MaterialTheme.typography.labelLarge, color = t.onCta, textAlign = TextAlign.Center, maxLines = 2) }
        }
    }
}

@Preview
@Composable
private fun StartOrbPreview() = AppAutomationTheme { Box(Modifier.background(AppTheme.tokens.background).padding(16.dp)) { StartOrb("MULAI", "± 30 mnt", onClick = {}) } }
