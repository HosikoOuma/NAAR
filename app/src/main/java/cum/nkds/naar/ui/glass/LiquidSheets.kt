package cum.nkds.naar.ui.glass

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.SheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LiquidModalBottomSheet(
    onDismissRequest: () -> Unit,
    sheetState: SheetState,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scene = LocalLiquidScene.current ?: rememberLiquidBackdrop()
    val surface = rememberLayerBackdrop()
    val shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
    val scope = rememberCoroutineScope()
    val dismissSheet: () -> Unit = {
        scope.launch {
            sheetState.hide()
            onDismissRequest()
        }
    }
    MaterialTheme(motionScheme = MotionScheme.expressive()) {
        CompositionLocalProvider(LocalLiquidBackdrop provides surface) {
            ModalBottomSheet(
                onDismissRequest = onDismissRequest,
                sheetState = sheetState,
                modifier = modifier,
                dragHandle = null,
                contentWindowInsets = { WindowInsets(0.dp) },
                shape = shape,
                containerColor = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onSurface,
                tonalElevation = 0.dp,
            ) {
                // Draw inside the moving sheet, after Material's anchor and drag modifiers.
                Column(
                    Modifier.fillMaxWidth().liquidGlass(
                        backdrop = scene,
                        shape = shape,
                        tint = MaterialTheme.colorScheme.surface.copy(alpha = 0.80f),
                        blurRadius = 20.dp,
                        refraction = 20.dp,
                        exportedBackdrop = surface,
                    ).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)),
                ) {
                    BottomSheetDefaults.DragHandle(
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                            .clickable(onClick = dismissSheet)
                            .semantics { dismiss { dismissSheet(); true } },
                    )
                    content()
                }
            }
        }
    }
}
