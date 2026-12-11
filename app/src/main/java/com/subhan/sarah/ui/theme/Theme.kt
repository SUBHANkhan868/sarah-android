package com.subhan.sarah.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import android.app.Activity

object SarahColors {
    val Obsidian = Color(0xFF0A0E17)
    val Navy = Color(0xFF101A2E)
    val Cyan = Color(0xFF00E5FF)
    val ElectricBlue = Color(0xFF448AFF)
    val Mint = Color(0xFF00FFC6)
    val Violet = Color(0xFF8C6CFF)
    val Success = Color(0xFF00E676)
    val Danger = Color(0xFFFF5252)
}

/** Extra tokens not covered by Material's ColorScheme (glass surfaces, background gradient). */
data class SarahExtras(
    val glassTop: Color,
    val glassBottom: Color,
    val glassBorder: Color,
    val bgTop: Color,
    val bgBottom: Color,
    val isDark: Boolean
)

val LocalSarahExtras = staticCompositionLocalOf {
    SarahExtras(Color.White, Color.White, Color.Gray, Color.White, Color.White, true)
}

private val DarkScheme = darkColorScheme(
    primary = SarahColors.Cyan,
    onPrimary = Color(0xFF00363D),
    primaryContainer = Color(0xFF004F58),
    onPrimaryContainer = Color(0xFF9CF0FF),
    secondary = SarahColors.ElectricBlue,
    onSecondary = Color.White,
    tertiary = SarahColors.Violet,
    background = SarahColors.Obsidian,
    onBackground = Color(0xFFE6F1FF),
    surface = Color(0xFF0F1626),
    onSurface = Color(0xFFE6F1FF),
    surfaceVariant = Color(0xFF16213A),
    onSurfaceVariant = Color(0xFF9FB3C8),
    outline = Color(0xFF2A3A57),
    outlineVariant = Color(0xFF1C2942),
    error = SarahColors.Danger
)

private val LightScheme = lightColorScheme(
    primary = Color(0xFF006E7F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFB2EBF5),
    onPrimaryContainer = Color(0xFF001F25),
    secondary = Color(0xFF1F5FD6),
    onSecondary = Color.White,
    tertiary = Color(0xFF5A3FD1),
    background = Color(0xFFF2F7FB),
    onBackground = Color(0xFF0A1420),
    surface = Color.White,
    onSurface = Color(0xFF0A1420),
    surfaceVariant = Color(0xFFE2EBF3),
    onSurfaceVariant = Color(0xFF475A6E),
    outline = Color(0xFFB4C4D4),
    outlineVariant = Color(0xFFD5E0EA),
    error = Color(0xFFD32F2F)
)

@Composable
fun SarahTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val extras = if (dark) {
        SarahExtras(
            glassTop = Color.White.copy(alpha = 0.09f),
            glassBottom = Color.White.copy(alpha = 0.03f),
            glassBorder = Color.White.copy(alpha = 0.14f),
            bgTop = SarahColors.Obsidian,
            bgBottom = Color(0xFF0D1830),
            isDark = true
        )
    } else {
        SarahExtras(
            glassTop = Color.White.copy(alpha = 0.95f),
            glassBottom = Color.White.copy(alpha = 0.70f),
            glassBorder = Color(0xFF006E7F).copy(alpha = 0.18f),
            bgTop = Color(0xFFF2F7FB),
            bgBottom = Color(0xFFDDEBF6),
            isDark = false
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !dark
                controller.isAppearanceLightNavigationBars = !dark
            }
        }
    }

    androidx.compose.runtime.CompositionLocalProvider(LocalSarahExtras provides extras) {
        MaterialTheme(
            colorScheme = if (dark) DarkScheme else LightScheme,
            shapes = Shapes(
                small = RoundedCornerShape(10.dp),
                medium = RoundedCornerShape(16.dp),
                large = RoundedCornerShape(24.dp)
            ),
            content = content
        )
    }
}
