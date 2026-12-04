package cum.nkds.naar.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val LightFallback = lightColorScheme(
    primary = Color(0xFF315E54),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFB5EBDD),
    onPrimaryContainer = Color(0xFF002019),
    secondary = Color(0xFF4B635B),
    tertiary = Color(0xFF456179),
    background = Color(0xFFF8FAF8),
    surface = Color(0xFFF8FAF8),
)

private val DarkFallback = darkColorScheme(
    primary = Color(0xFF9BD2C2),
    onPrimary = Color(0xFF00382E),
    primaryContainer = Color(0xFF174E42),
    onPrimaryContainer = Color(0xFFB5EBDD),
    secondary = Color(0xFFB4CCC2),
    tertiary = Color(0xFFA9C9E7),
    background = Color(0xFF101411),
    surface = Color(0xFF101411),
)

@Composable
fun NaarTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> DarkFallback
        else -> LightFallback
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content,
    )
}
