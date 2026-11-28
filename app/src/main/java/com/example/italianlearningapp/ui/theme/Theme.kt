package com.example.italianlearningapp.ui.theme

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
data class AppColors(
    val isDark: Boolean,
    val background: Color,
    val cardSurface: Color,
    val elevatedSurface: Color,
    val cardBorder: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val primaryGreen: Color,
    val primaryGreenDepth: Color,
    val sunnyYellow: Color,
    val sunnyYellowDepth: Color,
    val skyBlue: Color,
    val skyBlueDepth: Color,
    val coralRed: Color,
    val coralRedDepth: Color,
    val warmOrange: Color,
    val warmOrangeDepth: Color,
    val goldenBannerBg: Color,
    val goldenBannerBorder: Color,
    val mintBannerBg: Color,
    val mintBannerBorder: Color,
    val nuanceTintBg: Color
)

private val WarmLightAppColors = AppColors(
    isDark = false,
    background = LightBackground,
    cardSurface = LightCardSurface,
    elevatedSurface = LightElevatedSurface,
    cardBorder = LightCardBorder,
    textPrimary = LightTextPrimary,
    textSecondary = LightTextSecondary,
    textMuted = LightTextMuted,
    primaryGreen = ActionGreen,
    primaryGreenDepth = ActionGreenDepth,
    sunnyYellow = SunnyYellow,
    sunnyYellowDepth = SunnyYellowDepth,
    skyBlue = SkyBlue,
    skyBlueDepth = SkyBlueDepth,
    coralRed = CoralAgain,
    coralRedDepth = CoralAgainDepth,
    warmOrange = WarmOrangeHard,
    warmOrangeDepth = WarmOrangeHardDepth,
    goldenBannerBg = Color(0xFFFFF8DC),
    goldenBannerBorder = Color(0xFFFFD84D),
    mintBannerBg = Color(0xFFEEFBE7),
    mintBannerBorder = Color(0xFFA7E87A),
    nuanceTintBg = Color(0xFFFFF9E6)
)

private val SoftDarkAppColors = AppColors(
    isDark = true,
    background = DarkBackground,
    cardSurface = DarkCardSurface,
    elevatedSurface = DarkElevatedSurface,
    cardBorder = DarkCardBorder,
    textPrimary = DarkTextPrimary,
    textSecondary = DarkTextSecondary,
    textMuted = DarkTextMuted,
    primaryGreen = ActionGreen,
    primaryGreenDepth = ActionGreenDepth,
    sunnyYellow = SunnyYellow,
    sunnyYellowDepth = SunnyYellowDepth,
    skyBlue = SkyBlue,
    skyBlueDepth = SkyBlueDepth,
    coralRed = CoralAgain,
    coralRedDepth = CoralAgainDepth,
    warmOrange = WarmOrangeHard,
    warmOrangeDepth = WarmOrangeHardDepth,
    goldenBannerBg = Color(0xFF2B2618),
    goldenBannerBorder = Color(0xFF6B591A),
    mintBannerBg = Color(0xFF1A2A1E),
    mintBannerBorder = Color(0xFF2F5E34),
    nuanceTintBg = Color(0xFF272620)
)

val LocalAppColors = staticCompositionLocalOf { WarmLightAppColors }

object AppTheme {
    val colors: AppColors
        @Composable
        get() = LocalAppColors.current
}

private val WarmLightColorScheme = lightColorScheme(
    primary = ActionGreen,
    onPrimary = OnActionGreen,
    primaryContainer = Color(0xFFE7F9D7),
    onPrimaryContainer = Color(0xFF1B4300),
    secondary = SkyBlue,
    onSecondary = OnSkyBlue,
    secondaryContainer = Color(0xFFE1F5FE),
    onSecondaryContainer = Color(0xFF064266),
    tertiary = SunnyYellow,
    onTertiary = OnSunnyYellow,
    tertiaryContainer = Color(0xFFFFF4C2),
    onTertiaryContainer = Color(0xFF473600),
    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightCardSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightElevatedSurface,
    onSurfaceVariant = LightTextSecondary,
    surfaceContainerLowest = LightCardSurface,
    surfaceContainerLow = LightBackground,
    surfaceContainer = LightCardSurface,
    surfaceContainerHigh = LightElevatedSurface,
    surfaceContainerHighest = Color(0xFFEEE8DA),
    error = CoralAgain,
    onError = OnCoralAgain,
    errorContainer = Color(0xFFFFE5E5),
    onErrorContainer = Color(0xFF691212),
    outline = LightCardBorder,
    outlineVariant = Color(0xFFF0ECE1)
)

private val SoftDarkColorScheme = darkColorScheme(
    primary = ActionGreen,
    onPrimary = OnActionGreen,
    primaryContainer = Color(0xFF1F4209),
    onPrimaryContainer = Color(0xFFC8F5A6),
    secondary = SkyBlue,
    onSecondary = OnSkyBlue,
    secondaryContainer = Color(0xFF0C3C57),
    onSecondaryContainer = Color(0xFFBDE9FE),
    tertiary = SunnyYellow,
    onTertiary = OnSunnyYellow,
    tertiaryContainer = Color(0xFF4D3E08),
    onTertiaryContainer = Color(0xFFFFEAA0),
    background = DarkBackground,
    onBackground = DarkTextPrimary,
    surface = DarkCardSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkElevatedSurface,
    onSurfaceVariant = DarkTextSecondary,
    surfaceContainerLowest = Color(0xFF0E1117),
    surfaceContainerLow = DarkBackground,
    surfaceContainer = DarkCardSurface,
    surfaceContainerHigh = DarkElevatedSurface,
    surfaceContainerHighest = Color(0xFF303647),
    error = CoralAgain,
    onError = OnCoralAgain,
    errorContainer = Color(0xFF5A1D1D),
    onErrorContainer = Color(0xFFFFD0D0),
    outline = DarkCardBorder,
    outlineVariant = Color(0xFF252A38)
)

@Composable
fun ItalianLearningAppTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val appColors = if (darkTheme) SoftDarkAppColors else WarmLightAppColors
    val colorScheme = if (darkTheme) SoftDarkColorScheme else WarmLightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val insetsController = WindowCompat.getInsetsController(window, view)
                insetsController.isAppearanceLightStatusBars = !darkTheme
                insetsController.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(LocalAppColors provides appColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
