package cum.nkds.naar.ui.glass

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog as MaterialAlertDialog
import androidx.compose.material3.DatePickerDialog as MaterialDatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

@Composable
internal fun LiquidAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    properties: DialogProperties = DialogProperties(),
) {
    val scene = LocalLiquidScene.current ?: rememberLiquidBackdrop()
    val surface = rememberLayerBackdrop()
    val shape = RoundedCornerShape(32.dp)
    val glass = modifier.liquidGlass(
        backdrop = scene,
        shape = shape,
        tint = MaterialTheme.colorScheme.surface.copy(alpha = 0.80f),
        blurRadius = 20.dp,
        refraction = 20.dp,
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
