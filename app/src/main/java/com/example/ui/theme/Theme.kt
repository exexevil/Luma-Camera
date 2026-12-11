package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.example.model.LiquidGlassTheme

val LocalLiquidGlassPalette = staticCompositionLocalOf {
    buildLiquidGlassPalette(
        theme = LiquidGlassTheme.SAKURA_PRISM,
        isDark = true,
        customAccent = Color(0xFFFF7EB6)
    )
}

@Composable
fun LumiCamTheme(
    darkTheme: Boolean = true,
    glassTheme: LiquidGlassTheme = LiquidGlassTheme.SAKURA_PRISM,
    customAccent: Color = Color(0xFFFF7EB6),
    content: @Composable () -> Unit
) {
    val palette = buildLiquidGlassPalette(glassTheme, darkTheme, customAccent)
    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = palette.primaryAccent,
            onPrimary = Color(0xFF140D1B),
            secondary = palette.secondaryAccent,
            onSecondary = Color(0xFF0A141D),
            tertiary = palette.tertiaryAccent,
            background = palette.backgroundTop,
            onBackground = palette.textPrimary,
            surface = palette.backgroundMid,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.glassSurfaceElevated,
            onSurfaceVariant = palette.textSecondary,
            error = palette.danger
        )
    } else {
        lightColorScheme(
            primary = palette.primaryAccent,
            onPrimary = Color.White,
            secondary = palette.secondaryAccent,
            onSecondary = Color(0xFF0F172A),
            tertiary = palette.tertiaryAccent,
            background = palette.backgroundTop,
            onBackground = palette.textPrimary,
            surface = palette.backgroundMid,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.glassSurfaceElevated,
            onSurfaceVariant = palette.textSecondary,
            error = palette.danger
        )
    }

    CompositionLocalProvider(LocalLiquidGlassPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = LumiTypography,
            content = content
        )
    }
}
