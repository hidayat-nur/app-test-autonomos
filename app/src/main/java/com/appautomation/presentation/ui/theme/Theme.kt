package com.appautomation.presentation.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/**
 * App theme = Material 3 fully themed from [AppTokens]. Dynamic color (Material You) is
 * deliberately OFF: the brand face must be identical on every tester phone (house-ui §2c).
 * Light/dark follow the system.
 */
@Composable
fun AppAutomationTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val tokens = if (darkTheme) DarkTokens else LightTokens
    val colorScheme = tokens.toColorScheme()

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            // Edge-to-edge: system bars are transparent; icons contrast with the surface.
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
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
    val base = if (isDark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = brand,
        onPrimary = onBrand,
        primaryContainer = brandSoft,
        onPrimaryContainer = onBrandSoft,
        inversePrimary = if (isDark) LightTokens.brand else DarkTokens.brand,
        secondary = muted,
        onSecondary = surface,
        secondaryContainer = surfaceAlt,
        onSecondaryContainer = ink,
        tertiary = cta,
        onTertiary = onCta,
        tertiaryContainer = warnSoft,
        onTertiaryContainer = onWarnSoft,
        error = danger,
        onError = if (isDark) Color(0xFF2B0000) else Color(0xFFFFFFFF),
        errorContainer = dangerSoft,
        onErrorContainer = onDangerSoft,
        background = background,
        onBackground = ink,
        surface = surface,
        onSurface = ink,
        surfaceVariant = surfaceAlt,
        onSurfaceVariant = muted,
        surfaceTint = brand,
        inverseSurface = if (isDark) LightTokens.surface else DarkTokens.surface,
        inverseOnSurface = if (isDark) LightTokens.ink else DarkTokens.ink,
        outline = border,
        outlineVariant = border.copy(alpha = 0.6f),
        scrim = Color(0x99000000)
    )
}
