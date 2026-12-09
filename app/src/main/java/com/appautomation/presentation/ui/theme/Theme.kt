package com.appautomation.presentation.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

/**
 * App theme = Material 3 fully themed from [AppTokens]. Dynamic color (Material You) is
 * deliberately OFF: the brand face must be identical on every tester phone (house-ui §2c).
 * Always dark ("Mode Malam", owner D1 9 Des 2026), whatever the system setting.
 */
@Composable
fun AppAutomationTheme(content: @Composable () -> Unit) {
    val tokens = NightTokens
    val colorScheme = tokens.toColorScheme()

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            // Edge-to-edge: system bars are transparent; icons contrast with the surface.
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = false
            controller.isAppearanceLightNavigationBars = false
        }
    }

    CompositionLocalProvider(LocalAppTokens provides tokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}

/** One button shape everywhere (spec rombak §7): 12 dp corners, never a pill. */
val ButtonShape = RoundedCornerShape(12.dp)

/** The main "press this" button (amber, spec rombak §4): Lanjut, Buka pengaturan, Simpan, Coba lagi. */
@Composable
fun ctaButtonColors() = ButtonDefaults.buttonColors(
    containerColor = AppTheme.tokens.cta, contentColor = AppTheme.tokens.onCta,
    disabledContainerColor = AppTheme.tokens.surfaceAlt, disabledContentColor = AppTheme.tokens.muted
)

/** Shorthand: `AppTheme.tokens.cta` inside composables. */
object AppTheme {
    val tokens: AppTokens
        @Composable @ReadOnlyComposable get() = LocalAppTokens.current
}

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(AppRadius.control / 2),
    small = RoundedCornerShape(AppRadius.control),
    medium = RoundedCornerShape(AppRadius.card),
    large = RoundedCornerShape(AppRadius.card),
    extraLarge = RoundedCornerShape(AppRadius.sheet)
)

private fun AppTokens.toColorScheme(): ColorScheme {
    return darkColorScheme().copy(
        primary = brand,
        onPrimary = onBrand,
        primaryContainer = brandSoft,
        onPrimaryContainer = onBrandSoft,
        inversePrimary = onBrand,
        secondary = muted,
        onSecondary = surface,
        secondaryContainer = surfaceAlt,
        onSecondaryContainer = ink,
        tertiary = cta,
        onTertiary = onCta,
        tertiaryContainer = warnSoft,
        onTertiaryContainer = onWarnSoft,
        error = danger,
        onError = OnDangerColor,
        errorContainer = dangerSoft,
        onErrorContainer = onDangerSoft,
        background = background,
        onBackground = ink,
        surface = surface,
        onSurface = ink,
        surfaceVariant = surfaceAlt,
        onSurfaceVariant = muted,
        surfaceTint = brand,
        inverseSurface = ink,
        inverseOnSurface = background,
        outline = border,
        outlineVariant = border.copy(alpha = 0.6f),
        scrim = ScrimColor
    )
}
