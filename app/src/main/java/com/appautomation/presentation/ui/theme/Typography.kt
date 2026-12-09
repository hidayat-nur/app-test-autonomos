package com.appautomation.presentation.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp
import com.appautomation.R

/** IBM Plex Sans, bundled (res/font) — one voice for every text, technical and legible small. */
val PlexSans = FontFamily(
    Font(R.font.ibm_plex_sans_regular, FontWeight.Normal),
    Font(R.font.ibm_plex_sans_medium, FontWeight.Medium),
    Font(R.font.ibm_plex_sans_semibold, FontWeight.SemiBold),
    Font(R.font.ibm_plex_sans_semibold, FontWeight.Bold)
)

/**
 * IBM Plex Sans Condensed Bold — same family, used ONLY for the big count and the big status word
 * (spec rombak §5): reads from across the room, fits "12/12" on a 360 dp phone.
 */
val PlexCondensed = FontFamily(Font(R.font.ibm_plex_sans_condensed_bold, FontWeight.Bold))

private val tight = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

private fun style(size: Int, line: Int, weight: FontWeight, tracking: Float = 0f) = TextStyle(
    fontFamily = PlexSans,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking.sp,
    lineHeightStyle = tight,
    platformStyle = PlatformTextStyle(includeFontPadding = false)
)

private fun condensed(size: Int, line: Int, tracking: Float) = TextStyle(
    fontFamily = PlexCondensed,
    fontWeight = FontWeight.Bold,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking.sp,
    fontFeatureSettings = "tnum",
    lineHeightStyle = tight,
    platformStyle = PlatformTextStyle(includeFontPadding = false)
)

/**
 * Scale (spec visual §2 + rombak §5): displayLarge 88 / displayMedium 32 condensed for the count and status word;
 * display 36 · headline 28 · title 20/16 · body 16/14 · label 12.
 * Headings carry negative tracking; nothing below 12sp.
 */
val AppTypography = Typography(
    displayLarge = condensed(88, 88, -1.8f),
    displayMedium = condensed(32, 36, 0.6f),
    displaySmall = style(36, 40, FontWeight.SemiBold, -0.8f),
    headlineMedium = style(28, 32, FontWeight.SemiBold, -0.5f),
    headlineSmall = style(24, 28, FontWeight.SemiBold, -0.4f),
    titleLarge = style(20, 26, FontWeight.SemiBold, -0.2f),
    titleMedium = style(16, 22, FontWeight.SemiBold, 0f),
    titleSmall = style(14, 20, FontWeight.Medium, 0f),
    bodyLarge = style(16, 24, FontWeight.Normal, 0f),
    bodyMedium = style(14, 20, FontWeight.Normal, 0f),
    bodySmall = style(12, 16, FontWeight.Normal, 0f),
    labelLarge = style(14, 20, FontWeight.Medium, 0.1f),
    labelMedium = style(12, 16, FontWeight.Medium, 0.2f),
    labelSmall = style(12, 16, FontWeight.Medium, 0.3f)
)
