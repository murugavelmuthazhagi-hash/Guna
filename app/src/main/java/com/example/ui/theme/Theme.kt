package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val CocoLightColorScheme = lightColorScheme(
    primary = CocoBrownPrimary,
    onPrimary = CocoOnPrimary,
    primaryContainer = CocoMochaContainer,
    onPrimaryContainer = CocoOnPrimaryContainer,
    secondary = CocoCaramelSecondary,
    onSecondary = CocoOnSecondary,
    secondaryContainer = CocoBiscuitContainer,
    onSecondaryContainer = CocoOnSecondaryContainer,
    tertiary = CocoHoneyTertiary,
    onTertiary = CocoOnTertiary,
    tertiaryContainer = CocoHoneyContainer,
    onTertiaryContainer = CocoOnTertiaryContainer,
    background = CocoCreamBackground,
    onBackground = CocoEspressoInk,
    surface = CocoPureWhite,
    onSurface = CocoEspressoInk,
    surfaceVariant = CocoLatteContainer,
    onSurfaceVariant = CocoMutedBrown,
    surfaceContainerLowest = CocoLatteLowest,
    surfaceContainerLow = CocoLatteLow,
    surfaceContainer = CocoLatteContainer,
    surfaceContainerHigh = CocoLatteHigh,
    surfaceContainerHighest = CocoLatteHighest,
    outline = CocoOutline,
    outlineVariant = CocoOutlineVariant,
    error = CocoError,
    onError = CocoOnError,
    errorContainer = CocoErrorContainer,
    onErrorContainer = CocoOnErrorContainer
)

private val CocoDarkColorScheme = darkColorScheme(
    primary = CocoDarkPrimary,
    onPrimary = CocoDarkOnPrimary,
    primaryContainer = CocoDarkPrimaryContainer,
    onPrimaryContainer = CocoDarkOnPrimaryContainer,
    secondary = CocoDarkSecondary,
    onSecondary = CocoDarkOnSecondary,
    secondaryContainer = CocoDarkSecondaryContainer,
    onSecondaryContainer = CocoDarkOnSecondaryContainer,
    tertiary = CocoDarkTertiary,
    onTertiary = CocoDarkOnTertiary,
    tertiaryContainer = CocoDarkTertiaryContainer,
    onTertiaryContainer = CocoDarkOnTertiaryContainer,
    background = CocoDarkBackground,
    onBackground = CocoDarkOnBackground,
    surface = CocoDarkSurface,
    onSurface = CocoDarkOnBackground,
    surfaceVariant = CocoDarkContainer,
    onSurfaceVariant = CocoDarkOnSurfaceVariant,
    surfaceContainerLowest = CocoDarkBackground,
    surfaceContainerLow = CocoDarkLow,
    surfaceContainer = CocoDarkContainer,
    surfaceContainerHigh = CocoDarkHigh,
    surfaceContainerHighest = CocoDarkHighest,
    outline = CocoDarkOutline,
    outlineVariant = CocoDarkOutlineVariant,
    error = CocoError,
    onError = CocoOnError,
    errorContainer = CocoErrorContainer,
    onErrorContainer = CocoOnErrorContainer
)

val CocoShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Cream Light"),
    DARK("Espresso Dark")
}

@Composable
fun CocoAiTheme(
    themeMode: ThemeMode = ThemeMode.LIGHT,
    content: @Composable () -> Unit
) {
    val useDarkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = if (useDarkTheme) CocoDarkColorScheme else CocoLightColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !useDarkTheme
                isAppearanceLightNavigationBars = !useDarkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = CocoTypography,
        shapes = CocoShapes,
        content = content
    )
}
