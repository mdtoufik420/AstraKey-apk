package com.example.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val NeonCyberColorScheme = darkColorScheme(
    primary = SolarOrange,
    onPrimary = Color(0xFF1A0800),
    primaryContainer = Color(0xFF2E1400),
    onPrimaryContainer = SolarAmber,
    secondary = TitaniumWhite,
    onSecondary = Color(0xFF0C0F14),
    secondaryContainer = Color(0xFF1D222E),
    onSecondaryContainer = TitaniumWhite,
    tertiary = SolarAmber,
    onTertiary = Color(0xFF1A0D00),
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = CarbonSurface,
    onSurface = TextPrimary,
    surfaceVariant = CarbonSurfaceHigh,
    onSurfaceVariant = TextSecondary,
    outline = Color(0x24FFFFFF),
    outlineVariant = CarbonBorder,
)

@Composable
fun NeonKeysTheme(
    content: @Composable () -> Unit,
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = false
                controller.isAppearanceLightNavigationBars = false
            }
        }
    }

    MaterialTheme(
        colorScheme = NeonCyberColorScheme,
        typography = Typography,
        content = content,
    )
}
