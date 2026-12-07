package cum.nkds.naar.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import cum.nkds.naar.ui.glass.LiquidIconButton as IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import cum.nkds.naar.ui.glass.LiquidTextButton as TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cum.nkds.naar.R
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.ui.browse.MediaBrowseState
import cum.nkds.naar.ui.browse.MediaSelectionActions
import cum.nkds.naar.ui.browse.rememberMediaSelectionState
import cum.nkds.naar.ui.browse.rememberBrowseMedia
import cum.nkds.naar.ui.browse.rememberMediaBrowseState
import cum.nkds.naar.ui.components.SelectableMediaTopBar
import cum.nkds.naar.ui.components.SearchGlyph
import cum.nkds.naar.ui.components.rememberBrowseScrollBehavior
import cum.nkds.naar.ui.gallery.GalleryUiState

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SearchScreen(
    uiState: GalleryUiState,
    query: String,
    onQueryChange: (String) -> Unit,
    onRequestPermission: () -> Unit,
    onMediaClick: (List<GalleryMedia>, Int) -> Unit,
    browseState: MediaBrowseState = rememberMediaBrowseState(),
    selectionActions: MediaSelectionActions = MediaSelectionActions(),
    onShuffleMedia: ((List<GalleryMedia>) -> Unit)? = null,
) {
    val focusManager = LocalFocusManager.current
    val name = query.trim()
    val matches by rememberBrowseMedia(
        media = if (uiState.hasPermission) uiState.media else emptyList(),
        options = browseState.options,
        query = name,
    )

    val selection = rememberMediaSelectionState(
        if (uiState.hasPermission && name.isNotEmpty()) matches else emptyList(), name, browseState.options,
    )
    val scrollBehavior = rememberBrowseScrollBehavior()
    Column(modifier = Modifier.fillMaxSize().imePadding().nestedScroll(scrollBehavior.nestedScrollConnection)) {
        SelectableMediaTopBar(
            title = stringResource(R.string.tab_search),
            state = browseState,
            enabled = uiState.hasPermission,
            scrollBehavior = scrollBehavior,
            selection = selection,
            media = matches,
            uiState = uiState,
            selectionActions = selectionActions,
        )
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            enabled = uiState.hasPermission,
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            label = { Text(stringResource(R.string.search_by_filename)) },
            leadingIcon = {
                SearchGlyph(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp),
                )
            },
            trailingIcon = if (query.isNotEmpty()) {
                {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.clear_search),
                        )
                    }
                }
            } else null,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
        )
        if (uiState.hasPermission && uiState.canRequestMoreMedia) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.limited_media_access),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onRequestPermission) {
                    Text(stringResource(R.string.manage_media_access))
                }
            }
        }
        Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
            val results = matches
            when {
                !uiState.hasPermission -> MediaPermissionContent(onRequestPermission)
                uiState.isLoading && uiState.media.isEmpty() -> GalleryLoadingContent()
                uiState.hasError -> GalleryMessage(stringResource(R.string.gallery_load_error))
                uiState.media.isEmpty() -> EmptyGalleryContent(
                    title = stringResource(R.string.empty_gallery_title),
                    message = stringResource(R.string.empty_gallery_message),
                )
                name.isEmpty() -> SearchMessage(
                    title = stringResource(R.string.search_prompt_title),
                    message = stringResource(R.string.search_prompt_message),
                )
                results == null -> Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    LoadingIndicator(modifier = Modifier.size(48.dp))
                    Text(
                        text = stringResource(R.string.searching_media),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
                results.isEmpty() && browseState.options.hasFilters -> EmptyFilteredMediaContent(browseState)
                results.isEmpty() -> SearchMessage(
                    title = stringResource(R.string.no_search_results),
                    message = stringResource(R.string.try_another_filename),
                )
                else -> Column(modifier = Modifier.fillMaxSize()) {
                    Text(
                        text = pluralStringResource(R.plurals.media_count, results.size, results.size),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 4.dp),
                    )
                    key(name, browseState.options) {
                        MediaGrid(
                            media = results,
                            sort = browseState.options.sort,
                            modifier = Modifier.weight(1f),
                            selection = selection,
                            onShuffleClick = onShuffleMedia?.let { shuffle ->
                                {
                                    focusManager.clearFocus()
                                    shuffle(results)
                                }
                            },
                        ) { index ->
                            focusManager.clearFocus()
                            onMediaClick(results, index)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchMessage(title: String, message: String) {
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        SearchGlyph(color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(56.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 20.dp),
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}
