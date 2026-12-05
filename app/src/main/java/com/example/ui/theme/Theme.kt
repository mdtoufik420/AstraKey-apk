package com.example.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

@Immutable
data class StudioPalette(
    val isEInk: Boolean,
    val background: Color,
    val cardSurface: Color,
    val surfaceElevated: Color,
    val recessedSlot: Color,
    val chassisSurface: Color,
    val oledSurface: Color,
    val borderPrimary: Color,
    val accentPrimary: Color,
    val accentSecondary: Color,
    val accentContrast: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val statusReady: Color,
    val statusWarn: Color,
)

private val CosmicStudioPalette = StudioPalette(
    isEInk = false,
    background = ObsidianBg,
    cardSurface = CarbonGlass,
    surfaceElevated = CarbonSurfaceHigh,
    recessedSlot = RecessedSlot,
    chassisSurface = AluminumChassis,
    oledSurface = OledScreenBg,
    borderPrimary = CarbonBorder,
    accentPrimary = SolarOrange,
    accentSecondary = SolarAmber,
    accentContrast = TitaniumWhite,
    textPrimary = TitaniumWhite,
    textSecondary = Color(0xFF9CA3B8),
    textMuted = Color(0xFF636B82),
    statusReady = NeonMint,
    statusWarn = SolarAmber,
)

private val EInkStudioPalette = StudioPalette(
    isEInk = true,
    background = EInkPaperBg,
    cardSurface = EInkStoneSurface,
    surfaceElevated = EInkStoneSurface,
    recessedSlot = EInkRecessed,
    chassisSurface = EInkChassis,
    oledSurface = EInkStoneSurface,
    borderPrimary = EInkInkBlack,
    accentPrimary = EInkSolarAmber,
    accentSecondary = EInkInkBlack,
    accentContrast = EInkStoneSurface,
    textPrimary = EInkInkBlack,
    textSecondary = EInkSecondaryInk,
    textMuted = EInkMutedInk,
    statusReady = EInkReadyGreen,
    statusWarn = EInkSolarAmber,
)

val LocalStudioPalette = staticCompositionLocalOf { CosmicStudioPalette }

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

private val EInkPaperColorScheme = lightColorScheme(
    primary = EInkInkBlack,
    onPrimary = EInkStoneSurface,
    primaryContainer = EInkRecessed,
    onPrimaryContainer = EInkInkBlack,
    secondary = EInkSolarAmber,
    onSecondary = EInkStoneSurface,
    secondaryContainer = EInkChassis,
    onSecondaryContainer = EInkInkBlack,
    tertiary = EInkSolarAmber,
    onTertiary = EInkStoneSurface,
    background = EInkPaperBg,
    onBackground = EInkInkBlack,
    surface = EInkStoneSurface,
    onSurface = EInkInkBlack,
    surfaceVariant = EInkRecessed,
    onSurfaceVariant = EInkSecondaryInk,
    outline = EInkInkBlack,
    outlineVariant = EInkInkBlack,
)

@Composable
fun NeonKeysTheme(
    isEInkMode: Boolean = false,
    content: @Composable () -> Unit,
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = isEInkMode
                controller.isAppearanceLightNavigationBars = isEInkMode
            }
        }
    }

    val studioPalette = if (isEInkMode) EInkStudioPalette else CosmicStudioPalette
    val colorScheme = if (isEInkMode) EInkPaperColorScheme else NeonCyberColorScheme

    CompositionLocalProvider(LocalStudioPalette provides studioPalette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content,
        )
    }
}
