package com.appautomation.presentation.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Identity "Papan Operator", night edition (tasks/spec-rombak-malam.md §4). The ONLY file with hex values.
 * One token set: the app is always dark (owner D1, 9 Des 2026) — the team runs phones at night.
 * Colour meaning (one colour = one meaning): cta amber = "now / press this" (MULAI, the running stage);
 * warn orange = needs manual / paused; danger = failed; ok = done without problems; ink = finished stage.
 *
 * Contrast (WCAG, node house-ui/scripts/contrast.mjs, 2026-12-09):
 *  ink/bg 17.09 · ink/surface 15.69 · ink/surfaceAlt 14.21 · muted/bg 6.41 · muted/surface 5.88 · muted/surfaceAlt 5.33
 *  brand/bg 9.58 · onBrand/brand 8.66 · onBrandSoft/brandSoft 10.48 · onCta/cta 11.10 · cta/bg 11.68
 *  danger/bg 8.41 · onDangerSoft/dangerSoft 10.81 · warn/bg 9.41 · onWarnSoft/warnSoft 10.06
 *  ok/bg 10.89 · onOkSoft/okSoft 9.66
 *  inkDim/bg 3.30 — LARGE text only (≥ 24sp: the "/12" of the big count); border & line are non-text.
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
    /** Large text only (≥ 24sp), e.g. the denominator of the big count. */
    val inkDim: Color,
    val border: Color,
    /** Hairlines between summary rows and empty stage segments. */
    val line: Color,
    // brand
    val brand: Color,
    val onBrand: Color,
    val brandSoft: Color,
    val onBrandSoft: Color,
    // call to action / "now" signal (MULAI, running stage)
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

val NightTokens = AppTokens(
    isDark = true,
    background = Color(0xFF0A0F17),
    surface = Color(0xFF121925),
    surfaceAlt = Color(0xFF1A2230),
    ink = Color(0xFFEEF2F8),
    muted = Color(0xFF8A96A8),
    inkDim = Color(0xFF5A6679),
    border = Color(0xFF2E3C50),
    line = Color(0xFF1F2938),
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
    warn = Color(0xFFFF9F43),
    warnSoft = Color(0xFF4A2C10),
    onWarnSoft = Color(0xFFFFE0C2),
    ok = Color(0xFF8BD48F),
    okSoft = Color(0xFF1E3B22),
    onOkSoft = Color(0xFFBFF0C2),
    shadowTint = Color(0x66000000)
)

/** Material roles that only exist as constants (scrim, text on the error colour). */
internal val ScrimColor = Color(0x99000000)
internal val OnDangerColor = Color(0xFF2B0000)

val LocalAppTokens = staticCompositionLocalOf { NightTokens }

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
