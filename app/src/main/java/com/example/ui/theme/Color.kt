package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import com.example.model.LiquidGlassTheme

data class LiquidGlassPalette(
    val isDark: Boolean,
    val backgroundTop: Color,
    val backgroundMid: Color,
    val backgroundBottom: Color,
    val glassSurface: Color,
    val glassSurfaceElevated: Color,
    val glassBorderHighlight: Color,
    val glassBorderSubtle: Color,
    val primaryAccent: Color,
    val secondaryAccent: Color,
    val tertiaryAccent: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val scrim: Color,
    val danger: Color,
    val success: Color
)

fun buildLiquidGlassPalette(
    theme: LiquidGlassTheme,
    isDark: Boolean,
    customAccent: Color
): LiquidGlassPalette {
    val (secondary, tertiary, darkBg, lightBg) = when (theme) {
        LiquidGlassTheme.SAKURA_PRISM -> Quad(
            Color(0xFF7DD3FC),
            Color(0xFFD8B4FE),
            Triple(Color(0xFF0E0B1A), Color(0xFF1A122E), Color(0xFF121829)),
            Triple(Color(0xFFFDF2F8), Color(0xFFF3E8FF), Color(0xFFECFEFF))
        )
        LiquidGlassTheme.CYBER_CYAN -> Quad(
            Color(0xFFA78BFA),
            Color(0xFF38BDF8),
            Triple(Color(0xFF070D19), Color(0xFF0D1B2E), Color(0xFF14112B)),
            Triple(Color(0xFFECFEFF), Color(0xFFE0F2FE), Color(0xFFF3E8FF))
        )
        LiquidGlassTheme.TWILIGHT_LAVENDER -> Quad(
            Color(0xFFF472B6),
            Color(0xFF818CF8),
            Triple(Color(0xFF0D0918), Color(0xFF1E1338), Color(0xFF111827)),
            Triple(Color(0xFFF5F3FF), Color(0xFFFCE7F3), Color(0xFFE0E7FF))
        )
        LiquidGlassTheme.AURORA_MINT -> Quad(
            Color(0xFF38BDF8),
            Color(0xFFF9A8D4),
            Triple(Color(0xFF071315), Color(0xFF0F2429), Color(0xFF15182B)),
            Triple(Color(0xFFECFDF5), Color(0xFFE0F2FE), Color(0xFFFDF2F8))
        )
    }

    return if (isDark) {
        LiquidGlassPalette(
            isDark = true,
            backgroundTop = darkBg.first,
            backgroundMid = darkBg.second,
            backgroundBottom = darkBg.third,
            glassSurface = Color(0x52181B2C),
            glassSurfaceElevated = Color(0x7A1E2238),
            glassBorderHighlight = Color(0x99FFFFFF),
            glassBorderSubtle = Color(0x33FFFFFF),
            primaryAccent = customAccent,
            secondaryAccent = secondary,
            tertiaryAccent = tertiary,
            textPrimary = Color(0xFFF9FAFB),
            textSecondary = Color(0xFFB8C0D9),
            scrim = Color(0x9906070F),
            danger = Color(0xFFFF5E7E),
            success = Color(0xFF5EEAD4)
        )
    } else {
        LiquidGlassPalette(
            isDark = false,
            backgroundTop = lightBg.first,
            backgroundMid = lightBg.second,
            backgroundBottom = lightBg.third,
            glassSurface = Color(0x88FFFFFF),
            glassSurfaceElevated = Color(0xB8FFFFFF),
            glassBorderHighlight = Color(0xE6FFFFFF),
            glassBorderSubtle = Color(0x5594A3B8),
            primaryAccent = customAccent,
            secondaryAccent = secondary,
            tertiaryAccent = tertiary,
            textPrimary = Color(0xFF141326),
            textSecondary = Color(0xFF4B556D),
            scrim = Color(0x550F172A),
            danger = Color(0xFFE11D48),
            success = Color(0xFF0D9488)
        )
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
