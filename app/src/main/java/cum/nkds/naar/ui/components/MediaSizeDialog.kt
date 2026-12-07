package cum.nkds.naar.ui.components

import android.text.format.Formatter
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import cum.nkds.naar.R
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.ui.glass.LiquidAlertDialog as AlertDialog
import cum.nkds.naar.ui.glass.LiquidTextButton as TextButton

@Composable
internal fun MediaSizeDialog(media: List<GalleryMedia>, onDismiss: () -> Unit) {
    val size = mediaSizeText(media)
    AlertDialog(
        onDismissRequest = onDismiss,
        text = {
            SelectionContainer {
                Text(
                    text = size,
                    modifier = Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.displaySmall,
                    textAlign = TextAlign.Center,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.done)) }
        },
    )
}

@Composable
internal fun mediaSizeText(media: List<GalleryMedia>): String {
    val (bytes, knownCount) = remember(media) {
        var bytes = 0L
        var knownCount = 0
        for (item in media) {
            item.sizeBytes?.takeIf { it >= 0 }?.let {
                bytes += it
                knownCount++
            }
        }
        bytes to knownCount
    }
    if (media.isNotEmpty() && knownCount == 0) return stringResource(R.string.media_info_unknown)
    val formatted = Formatter.formatFileSize(LocalContext.current, bytes)
    return if (knownCount < media.size) stringResource(R.string.media_size_at_least, formatted) else formatted
}
