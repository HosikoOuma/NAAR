package cum.nkds.naar.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cum.nkds.naar.R
import cum.nkds.naar.ui.gallery.GalleryUiState

@Composable
fun TrashScreen(
    uiState: GalleryUiState,
    onRequestPermission: () -> Unit,
    onMediaClick: (Int) -> Unit,
) {
    val trash = uiState.trashedMedia

    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = stringResource(R.string.tab_trash),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp),
        )
        Text(
            text = stringResource(R.string.trash_description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 8.dp),
        )
        if (!uiState.hasPermission) {
            Box(modifier = Modifier.weight(1f)) { MediaPermissionContent(onRequestPermission) }
        } else {
            when {
                uiState.isLoadingTrash && trash.isEmpty() -> Box(modifier = Modifier.weight(1f)) {
                    GalleryLoadingContent()
                }
                uiState.hasTrashError -> Box(modifier = Modifier.weight(1f)) {
                    GalleryMessage(stringResource(R.string.trash_load_error))
                }
                trash.isEmpty() -> Box(modifier = Modifier.weight(1f)) {
                    EmptyGalleryContent(
                        title = stringResource(R.string.empty_trash_title),
                        message = stringResource(R.string.empty_trash_message),
                    )
                }
                else -> MediaGrid(
                    media = trash,
                    modifier = Modifier.weight(1f),
                    onMediaClick = onMediaClick,
                )
            }
        }
    }
}
