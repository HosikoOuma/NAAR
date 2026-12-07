package cum.nkds.naar.ui.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog as MaterialAlertDialog
import androidx.compose.material3.DatePickerDialog as MaterialDatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.window.DialogProperties
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

@Composable
internal fun LiquidAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    properties: DialogProperties = DialogProperties(),
    shape: Shape = RoundedCornerShape(32.dp),
    refraction: Dp = 20.dp,
) {
    val scene = LocalLiquidScene.current ?: rememberLiquidBackdrop()
    val surface = rememberLayerBackdrop()
    val glass = modifier.liquidGlass(
        backdrop = scene,
        shape = shape,
        tint = MaterialTheme.colorScheme.surface.copy(alpha = 0.80f),
        blurRadius = 20.dp,
        refraction = refraction,
        exportedBackdrop = surface,
    )
    CompositionLocalProvider(LocalLiquidBackdrop provides surface) {
        MaterialAlertDialog(
            onDismissRequest = onDismissRequest,
            confirmButton = confirmButton,
            modifier = glass,
            dismissButton = dismissButton,
            title = title,
            text = text,
            shape = shape,
            containerColor = Color.Transparent,
            tonalElevation = 0.dp,
            properties = properties,
        )
    }
}

/** Keep the native dialog mounted until the glass and content have finished closing. */
@Composable
internal fun LiquidAnimatedAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable (dismiss: () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
) {
    var closing by remember { mutableStateOf(false) }
    val expansion = remember { Animatable(0f) }
    val opacity = remember { Animatable(0f) }
    val motion = remember { MotionScheme.expressive() }
    val closingSpec = remember { tween<Float>(durationMillis = 120, easing = FastOutLinearInEasing) }
    val dismiss = remember { { closing = true } }
    val onDismiss by rememberUpdatedState(onDismissRequest)

    // Animatable preserves the short exit spec when it interrupts the opening spring.
    LaunchedEffect(closing) {
        val target = if (closing) 0f else 1f
        coroutineScope {
            launch { expansion.animateTo(target, if (closing) closingSpec else motion.defaultSpatialSpec()) }
            launch { opacity.animateTo(target, if (closing) closingSpec else motion.fastEffectsSpec()) }
        }
        if (closing) onDismiss()
    }

    MaterialTheme(motionScheme = motion) {
        LiquidAlertDialog(
            onDismissRequest = dismiss,
            confirmButton = { confirmButton(dismiss) },
            modifier = modifier.graphicsLayer {
                scaleX = 0.92f + 0.08f * expansion.value
                scaleY = 0.92f + 0.08f * expansion.value
                translationY = 16.dp.toPx() * (1f - expansion.value)
                alpha = opacity.value.coerceIn(0f, 1f)
            },
            title = title,
            text = text,
            shape = RoundedCornerShape(lerp(44.dp, 32.dp, expansion.value.coerceIn(0f, 1f))),
            refraction = lerp(28.dp, 20.dp, expansion.value.coerceIn(0f, 1f)),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LiquidDatePickerDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scene = LocalLiquidScene.current ?: rememberLiquidBackdrop()
    val surface = rememberLayerBackdrop()
    val shape = RoundedCornerShape(32.dp)
    val modifier = Modifier.liquidGlass(
        backdrop = scene,
        shape = shape,
        tint = MaterialTheme.colorScheme.surface.copy(alpha = 0.80f),
        blurRadius = 20.dp,
        refraction = 20.dp,
        exportedBackdrop = surface,
    )
    CompositionLocalProvider(LocalLiquidBackdrop provides surface) {
        MaterialDatePickerDialog(
            onDismissRequest = onDismissRequest,
            confirmButton = confirmButton,
            dismissButton = dismissButton,
            modifier = modifier,
            shape = shape,
            colors = androidx.compose.material3.DatePickerDefaults.colors(containerColor = Color.Transparent),
            tonalElevation = 0.dp,
            content = content,
        )
    }
}
