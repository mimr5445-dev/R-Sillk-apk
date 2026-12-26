package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

private val RSillkLightColorScheme = lightColorScheme(
    primary = BurntBrown,
    onPrimary = BeigeSurface,
    primaryContainer = BurntBrownContainer,
    onPrimaryContainer = OnBurntBrownContainer,
    secondary = CopperAccent,
    onSecondary = BeigeSurface,
    secondaryContainer = CopperContainer,
    onSecondaryContainer = OnCopperContainer,
    tertiary = SemanticSuccess,
    onTertiary = BeigeSurface,
    tertiaryContainer = SemanticSuccessContainer,
    onTertiaryContainer = DarkBrownText,
    background = BeigeBackground,
    onBackground = DarkBrownText,
    surface = BeigeSurface,
    onSurface = DarkBrownText,
    surfaceVariant = BeigeSurfaceHigh,
    onSurfaceVariant = SecondaryBrownText,
    surfaceContainerLowest = BeigeSurface,
    surfaceContainerLow = BeigeSurface,
    surfaceContainer = BeigeSurfaceHigh,
    surfaceContainerHigh = BeigeSurfaceHighest,
    surfaceContainerHighest = BeigeBorder,
    outline = BeigeBorder,
    outlineVariant = BeigeBorderSubtle,
    error = SemanticError,
    onError = BeigeSurface,
    errorContainer = SemanticErrorContainer,
    onErrorContainer = SemanticError
)

private val RSillkDarkColorScheme = darkColorScheme(
    primary = WarmAmberPrimary,
    onPrimary = EspressoBackground,
    primaryContainer = BurntBrownDark,
    onPrimaryContainer = WarmSandText,
    secondary = CopperAccent,
    onSecondary = WarmSandText,
    background = EspressoBackground,
    onBackground = WarmSandText,
    surface = EspressoSurface,
    onSurface = WarmSandText,
    surfaceVariant = EspressoSurfaceHigh,
    onSurfaceVariant = WarmSandText,
    error = SemanticError
)

val RSillkShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun RSillkTheme(
    isRtl: Boolean = true,
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val direction = if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    CompositionLocalProvider(LocalLayoutDirection provides direction) {
        MaterialTheme(
            colorScheme = if (darkTheme) RSillkDarkColorScheme else RSillkLightColorScheme,
            typography = AppTypography,
            shapes = RSillkShapes,
            content = content
        )
    }
}
