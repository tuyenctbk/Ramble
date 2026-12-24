package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.data.local.AppThemeMode
import com.example.data.local.TextSizeScale

private val LightColorScheme = lightColorScheme(
    primary = VermilionPrimary,
    onPrimary = Color.White,
    primaryContainer = VermilionContainerLight,
    onPrimaryContainer = Color(0xFF410E05),
    secondary = ForestSecondary,
    onSecondary = Color.White,
    secondaryContainer = ForestContainerLight,
    onSecondaryContainer = Color(0xFF0A2E20),
    tertiary = OchreTertiary,
    onTertiary = Color.White,
    tertiaryContainer = OchreContainerLight,
    onTertiaryContainer = Color(0xFF3E2100),
    background = PaperLightBg,
    onBackground = InkLightPrimary,
    surface = PaperLightSurface,
    onSurface = InkLightPrimary,
    surfaceVariant = PaperLightSurfaceVariant,
    onSurfaceVariant = InkLightSecondary,
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF6F1E9),
    surfaceContainer = Color(0xFFF2ECE2),
    surfaceContainerHigh = Color(0xFFECE4D8),
    surfaceContainerHighest = Color(0xFFE5DCD0),
    outline = PaperLightOutline,
    outlineVariant = Color(0xFFE7DFD3),
    error = ErrorRedLight,
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002)
)

private val DarkColorScheme = darkColorScheme(
    primary = VermilionDark,
    onPrimary = Color(0xFF420D04),
    primaryContainer = VermilionContainerDark,
    onPrimaryContainer = VermilionContainerLight,
    secondary = ForestSecondaryDark,
    onSecondary = Color(0xFF06291C),
    secondaryContainer = ForestContainerDark,
    onSecondaryContainer = ForestContainerLight,
    tertiary = OchreTertiaryDark,
    onTertiary = Color(0xFF3C2000),
    tertiaryContainer = OchreContainerDark,
    onTertiaryContainer = OchreContainerLight,
    background = ObsidianDarkBg,
    onBackground = InkDarkPrimary,
    surface = ObsidianDarkSurface,
    onSurface = InkDarkPrimary,
    surfaceVariant = ObsidianDarkSurfaceVariant,
    onSurfaceVariant = InkDarkSecondary,
    surfaceContainerLowest = Color(0xFF0F0E0C),
    surfaceContainerLow = Color(0xFF1A1815),
    surfaceContainer = Color(0xFF211F1B),
    surfaceContainerHigh = Color(0xFF2B2823),
    surfaceContainerHighest = Color(0xFF36322C),
    outline = ObsidianDarkOutline,
    outlineVariant = Color(0xFF332F2A),
    error = ErrorRedDark,
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6)
)

val RambleShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun RambleTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    textSizeScale: TextSizeScale = TextSizeScale.STANDARD,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val activity = view.context as? Activity
            if (activity != null) {
                val controller = WindowCompat.getInsetsController(activity.window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    val baseDensity = LocalDensity.current
    val scaledDensity = Density(
        density = baseDensity.density,
        fontScale = (baseDensity.fontScale * textSizeScale.scale).coerceIn(0.85f, 1.85f)
    )

    CompositionLocalProvider(LocalDensity provides scaledDensity) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = RambleTypography,
            shapes = RambleShapes,
            content = content
        )
    }
}
