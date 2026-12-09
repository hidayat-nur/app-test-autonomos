package com.appautomation.presentation.ui.components.night

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.appautomation.presentation.ui.theme.AppAutomationTheme
import com.appautomation.presentation.ui.theme.AppTheme

/**
 * The production counter (spec rombak §3): "4/12" in condensed bold, readable across the room.
 * Each digit rolls up when it changes. The size ignores the phone's font scale (it is already huge)
 * and shrinks only when "128/128" would not fit the width.
 */
@Composable
fun BigCount(done: Int, total: Int, modifier: Modifier = Modifier) {
    val t = AppTheme.tokens
    val reduceMotion = rememberReduceMotion()
    val numerator = done.toString()
    val denominator = "/$total"

    BoxWithConstraints(modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "$done dari $total" }) {
        val style = fitDisplayStyle(numerator + denominator, maxWidth)
        Row {
            numerator.forEachIndexed { i, ch ->
                // Keyed by position from the right so "9 → 10" rolls the ones digit and adds the tens.
                key(numerator.length - i) { RollingDigit(ch, numerator.length - i, style, t.ink, reduceMotion) }
            }
            Text(denominator, style = style, color = t.inkDim, maxLines = 1)
        }
    }
}

/** One big word ("SELESAI", "BERES") in the counter's type, sized like [BigCount]. */
@Composable
fun BigWord(text: String, color: Color, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        Text(text, style = fitDisplayStyle(text, maxWidth), color = color, maxLines = 1, softWrap = false)
    }
}

/**
 * displayLarge with the user's font scale undone (88sp would become 114sp at 1.3 and push a word off a
 * 360 dp phone — it is already huge), shrunk further only when [text] is wider than [maxWidth].
 */
@Composable
private fun fitDisplayStyle(text: String, maxWidth: Dp): TextStyle {
    val base = MaterialTheme.typography.displayLarge
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    // dp → sp undoes the font scale (also the non-linear one of Android 14+).
    val unscaled: TextUnit = with(density) { base.fontSize.value.dp.toSp() }
    val width = measurer.measure(text, base.copy(fontSize = unscaled)).size.width
    // Measured as one string, drawn digit by digit: keep 2% spare so the last digit never clips.
    val maxPx = with(density) { maxWidth.toPx() } * 0.98f
    val fit = if (width > maxPx) maxPx / width else 1f
    return base.copy(fontSize = unscaled * fit, lineHeight = unscaled * fit)
}

@Composable
private fun RollingDigit(ch: Char, slot: Int, style: TextStyle, color: Color, reduceMotion: Boolean) {
    if (reduceMotion) {
        Text(ch.toString(), style = style, color = color)
        return
    }
    AnimatedContent(
        targetState = ch,
        transitionSpec = {
            (slideInVertically(spring(dampingRatio = 0.8f, stiffness = 380f)) { it / 2 } + fadeIn()) togetherWith
                (slideOutVertically(spring(dampingRatio = 0.8f, stiffness = 380f)) { -it / 2 } + fadeOut())
        },
        label = "digit-$slot"
    ) { Text(it.toString(), style = style, color = color) }
}

@Preview
@Composable
private fun BigCountPreview() = AppAutomationTheme {
    Column(Modifier.background(AppTheme.tokens.background).padding(16.dp)) {
        BigCount(4, 12)
        BigCount(128, 128)
    }
}
