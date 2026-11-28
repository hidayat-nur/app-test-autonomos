package com.appautomation.presentation.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Identity "Papan Operator" (tasks/spec-visual.md §2, arah A). The ONLY file with hex values.
 * Roles, not colours: brand (marine) for chrome/identity, cta (amber) for the one big button,
 * neutrals tinted toward the brand hue, status colours only for status.
 *
 * Contrast (WCAG, node house-ui/scripts/contrast.mjs, 2026-11-28):
 *  light  ink/bg 15.98 · ink/surface 17.28 · ink/surfaceAlt 14.72 · muted/surface 5.74 · muted/surfaceAlt 4.89
 *         brand/surface 11.57 · onBrand/brand 11.57 · brand/brandSoft 9.21 · onCta/cta 11.10
 *         danger/surface 5.62 · onDangerSoft/dangerSoft 10.86 · warn/surface 5.92 · onWarnSoft/warnSoft 11.18
 *         ok/surface 5.13 · onOkSoft/okSoft 10.84
 *  dark   ink/bg 15.81 · ink/surface 14.54 · ink/surfaceAlt 13.14 · muted/surface 6.99 · brand/surface 8.53
 *         onBrand/brand 8.66 · ink/brandSoft 10.48 · onCta/cta 11.10 · danger/surface 7.49 · onDangerSoft/dangerSoft 10.81
 *         warn/surface 10.18 · onWarnSoft/warnSoft 9.14 · ok/surface 9.69 · onOkSoft/okSoft 9.66
 */
@Immutable
data class AppTokens(
    val isDark: Boolean,
    // neutrals (tinted toward marine)
    val background: Color,
    val surface: Color,
    val surfaceAlt: Color,
    val ink: Color,
    val muted: Color,
    val border: Color,
    // brand
    val brand: Color,
    val onBrand: Color,
    val brandSoft: Color,
    val onBrandSoft: Color,
    // call to action (one big button + active states)
    val cta: Color,
    val onCta: Color,
    val ctaPressed: Color,
    // status
    val danger: Color,
    val dangerSoft: Color,
    val onDangerSoft: Color,
    val warn: Color,
    val warnSoft: Color,
    val onWarnSoft: Color,
    val ok: Color,
    val okSoft: Color,
    val onOkSoft: Color,
    // elevation tint (brand-hued shadow replacement on Android)
    val shadowTint: Color
) {
    val pendingStrip: Color get() = border
}

val LightTokens = AppTokens(
    isDark = false,
    background = Color(0xFFF4F6FA),
    surface = Color(0xFFFFFFFF),
    surfaceAlt = Color(0xFFE9EDF4),
    ink = Color(0xFF0F1B2D),
    muted = Color(0xFF5B6778),
    border = Color(0xFFB8C3D3),
    brand = Color(0xFF17386B),
    onBrand = Color(0xFFFFFFFF),
    brandSoft = Color(0xFFDCE6F7),
    onBrandSoft = Color(0xFF17386B),
    cta = Color(0xFFF5C400),
    onCta = Color(0xFF1A1500),
    ctaPressed = Color(0xFFE0B300),
    danger = Color(0xFFC62828),
    dangerSoft = Color(0xFFFBE3E1),
    onDangerSoft = Color(0xFF5F1212),
    warn = Color(0xFF8A5A0E),
    warnSoft = Color(0xFFFFF1D6),
    onWarnSoft = Color(0xFF4A2E00),
    ok = Color(0xFF2E7D32),
    okSoft = Color(0xFFDFF2E1),
    onOkSoft = Color(0xFF0E3B12),
    shadowTint = Color(0x3317386B)
)

val DarkTokens = AppTokens(
    isDark = true,
    background = Color(0xFF0C1320),
    surface = Color(0xFF131C2B),
    surfaceAlt = Color(0xFF1A2535),
    ink = Color(0xFFE8EDF5),
    muted = Color(0xFF9AA7B8),
    border = Color(0xFF2E3C50),
    brand = Color(0xFF9DB8EA),
    onBrand = Color(0xFF0B1A33),
    brandSoft = Color(0xFF1F3557),
    onBrandSoft = Color(0xFFE8EDF5),
    cta = Color(0xFFF5C400),
    onCta = Color(0xFF1A1500),
    ctaPressed = Color(0xFFE0B300),
    danger = Color(0xFFFF8A80),
    dangerSoft = Color(0xFF4A1F1C),
    onDangerSoft = Color(0xFFFFDAD6),
    warn = Color(0xFFF2C14E),
    warnSoft = Color(0xFF4A3610),
    onWarnSoft = Color(0xFFFFE2A8),
    ok = Color(0xFF8BD48F),
    okSoft = Color(0xFF1E3B22),
    onOkSoft = Color(0xFFBFF0C2),
    shadowTint = Color(0x66000000)
)

val LocalAppTokens = staticCompositionLocalOf { LightTokens }

/** Radius scale: controls < cards < sheets (spec visual §2). */
object AppRadius {
    val control: Dp = 10.dp
    val card: Dp = 16.dp
    val sheet: Dp = 24.dp
}

/** Spacing scale. */
object AppSpace {
    val xs: Dp = 4.dp
    val sm: Dp = 8.dp
    val md: Dp = 12.dp
    val lg: Dp = 16.dp
    val xl: Dp = 24.dp
    val xxl: Dp = 32.dp
    val gutter: Dp = 16.dp
    val touch: Dp = 48.dp
    val runButton: Dp = 64.dp
}
