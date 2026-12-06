package cum.nkds.naar.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import cum.nkds.naar.ui.glass.LiquidGlassRoot

private val LightColorScheme = lightColorScheme(
    primary = Color.Black,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE5E5E5),
    onPrimaryContainer = Color.Black,
    inversePrimary = Color.White,
    secondary = Color.Black,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE5E5E5),
    onSecondaryContainer = Color.Black,
    tertiary = Color.Black,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE5E5E5),
    onTertiaryContainer = Color.Black,
    background = Color.White,
    onBackground = Color.Black,
    surface = Color.White,
    onSurface = Color.Black,
    surfaceVariant = Color(0xFFE7E7E7),
    onSurfaceVariant = Color(0xFF525252),
    surfaceTint = Color.Black,
    inverseSurface = Color(0xFF202020),
    inverseOnSurface = Color.White,
    error = Color.Black,
    onError = Color.White,
    errorContainer = Color(0xFFE5E5E5),
    onErrorContainer = Color.Black,
    outline = Color(0xFF777777),
    outlineVariant = Color(0xFFCCCCCC),
    scrim = Color.Black,
    surfaceBright = Color.White,
    surfaceDim = Color(0xFFDADADA),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF7F7F7),
    surfaceContainer = Color(0xFFF1F1F1),
    surfaceContainerHigh = Color(0xFFEBEBEB),
    surfaceContainerHighest = Color(0xFFE0E0E0),
    primaryFixed = Color(0xFFE0E0E0),
    primaryFixedDim = Color(0xFFC6C6C6),
    onPrimaryFixed = Color.Black,
    onPrimaryFixedVariant = Color(0xFF444444),
    secondaryFixed = Color(0xFFE0E0E0),
    secondaryFixedDim = Color(0xFFC6C6C6),
    onSecondaryFixed = Color.Black,
    onSecondaryFixedVariant = Color(0xFF444444),
    tertiaryFixed = Color(0xFFE0E0E0),
    tertiaryFixedDim = Color(0xFFC6C6C6),
    onTertiaryFixed = Color.Black,
    onTertiaryFixedVariant = Color(0xFF444444),
)

private val DarkColorScheme = darkColorScheme(
    primary = Color.White,
    onPrimary = Color.Black,
    primaryContainer = Color(0xFF2E2E2E),
    onPrimaryContainer = Color.White,
    inversePrimary = Color.Black,
    secondary = Color.White,
    onSecondary = Color.Black,
    secondaryContainer = Color(0xFF2E2E2E),
    onSecondaryContainer = Color.White,
    tertiary = Color.White,
    onTertiary = Color.Black,
    tertiaryContainer = Color(0xFF2E2E2E),
    onTertiaryContainer = Color.White,
    background = Color.Black,
    onBackground = Color.White,
    surface = Color.Black,
    onSurface = Color.White,
    surfaceVariant = Color(0xFF2C2C2C),
    onSurfaceVariant = Color(0xFFBBBBBB),
    surfaceTint = Color.White,
    inverseSurface = Color(0xFFE5E5E5),
    inverseOnSurface = Color.Black,
    error = Color.White,
    onError = Color.Black,
    errorContainer = Color(0xFF2E2E2E),
    onErrorContainer = Color.White,
    outline = Color(0xFF999999),
    outlineVariant = Color(0xFF444444),
    scrim = Color.Black,
    surfaceBright = Color(0xFF303030),
    surfaceDim = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0E0E0E),
    surfaceContainer = Color(0xFF181818),
    surfaceContainerHigh = Color(0xFF222222),
    surfaceContainerHighest = Color(0xFF2C2C2C),
    primaryFixed = Color(0xFFE0E0E0),
    primaryFixedDim = Color(0xFFC6C6C6),
    onPrimaryFixed = Color.Black,
    onPrimaryFixedVariant = Color(0xFF444444),
    secondaryFixed = Color(0xFFE0E0E0),
    secondaryFixedDim = Color(0xFFC6C6C6),
    onSecondaryFixed = Color.Black,
    onSecondaryFixedVariant = Color(0xFF444444),
    tertiaryFixed = Color(0xFFE0E0E0),
    tertiaryFixedDim = Color(0xFFC6C6C6),
    onTertiaryFixed = Color.Black,
    onTertiaryFixedVariant = Color(0xFF444444),
)

@Composable
fun NaarTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = NaarTypography,
    ) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            LiquidGlassRoot(content)
        }
    }
}
