package cum.nkds.naar.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cum.nkds.naar.NaarApplication
import cum.nkds.naar.R
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.data.GalleryPreferences
import cum.nkds.naar.data.history.ViewedMedia
import cum.nkds.naar.ui.glass.LiquidAlertDialog as AlertDialog
import cum.nkds.naar.ui.glass.LiquidIconButton as IconButton
import cum.nkds.naar.ui.glass.LiquidSwitch as Switch
import cum.nkds.naar.ui.glass.LiquidTextButton as TextButton
import cum.nkds.naar.ui.glass.LocalBrowseBottomPadding

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    history: List<ViewedMedia>,
    hasEntries: Boolean,
    isLoading: Boolean,
    error: Int?,
    onBack: () -> Unit,
    onClear: () -> Unit,
    onMediaClick: (List<GalleryMedia>, Int) -> Unit,
    hasPermission: Boolean = true,
    canRequestMoreMedia: Boolean = false,
    onRequestPermission: () -> Unit = {},
    preferences: GalleryPreferences = (LocalContext.current.applicationContext as NaarApplication).galleryPreferences,
) {
    val saveHistory by preferences.saveViewingHistory.collectAsStateWithLifecycle()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    val media = remember(history) { history.map { it.media } }
    val controls: @Composable () -> Unit = {
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ListItem(
                onClick = { preferences.setSaveViewingHistory(!saveHistory) },
                supportingContent = { Text(stringResource(R.string.save_viewing_history_description)) },
                trailingContent = {
                    Switch(checked = saveHistory, onCheckedChange = preferences::setSaveViewingHistory)
                },
            ) { Text(stringResource(R.string.save_viewing_history)) }
            Text(stringResource(R.string.viewing_history_description), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = { confirmClear = true }, enabled = hasEntries && !isLoading) {
                Text(stringResource(R.string.clear_viewing_history))
            }
            if (canRequestMoreMedia) {
                Text(stringResource(R.string.limited_media_access))
                TextButton(onClick = onRequestPermission) { Text(stringResource(R.string.manage_media_access)) }
            }
            if (error != null) Text(stringResource(error), color = MaterialTheme.colorScheme.error)
        }
    }

    Column(Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection)) {
        LargeTopAppBar(
            title = { Text(stringResource(R.string.viewing_history)) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.back))
                }
            },
            windowInsets = WindowInsets(0.dp),
            scrollBehavior = scrollBehavior,
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surface,
                scrolledContainerColor = MaterialTheme.colorScheme.surface,
            ),
        )
        if (hasPermission && media.isNotEmpty()) {
            MediaGrid(
                media = media,
                preferences = preferences,
                modifier = Modifier.weight(1f),
                showDateBubble = false,
                header = controls,
                onMediaClick = { index -> onMediaClick(media, index) },
            )
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(bottom = 16.dp + LocalBrowseBottomPadding.current),
            ) {
                item(key = "controls") { controls() }
                if (!hasPermission) {
                    item(key = "permission") {
                        Box(Modifier.fillMaxWidth().fillParentMaxHeight(0.65f)) { MediaPermissionContent(onRequestPermission) }
                    }
                } else {
                    item(key = "empty") {
                        Box(Modifier.fillMaxWidth().fillParentMaxHeight(0.5f)) {
                            if (isLoading) GalleryLoadingContent() else EmptyGalleryContent(
                                title = stringResource(R.string.empty_history_title),
                                message = stringResource(R.string.empty_history_message),
                            )
                        }
                    }
                }
            }
        }
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.clear_viewing_history)) },
            text = { Text(stringResource(R.string.clear_viewing_history_confirmation)) },
            confirmButton = {
                TextButton(onClick = { confirmClear = false; onClear() }) { Text(stringResource(R.string.clear_history_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}
