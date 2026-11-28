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

/**
 * Scale (spec visual §2): display 36 · headline 28 · title 20/16 · body 16/14 · label 12.
 * Headings carry negative tracking; nothing below 12sp.
 */
val AppTypography = Typography(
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
