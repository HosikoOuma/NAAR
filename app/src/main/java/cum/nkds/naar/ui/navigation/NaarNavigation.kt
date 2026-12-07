package cum.nkds.naar.ui.navigation

import android.net.Uri
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import cum.nkds.naar.R
import cum.nkds.naar.ui.gallery.GalleryUiState
import cum.nkds.naar.ui.screens.AlbumScreen
import cum.nkds.naar.ui.screens.AlbumsScreen
import cum.nkds.naar.ui.screens.BlurFoldersScreen
import cum.nkds.naar.ui.screens.GalleryScreen
import cum.nkds.naar.ui.screens.HiddenFoldersScreen
import cum.nkds.naar.ui.screens.HistoryScreen
import cum.nkds.naar.ui.screens.TagSettingsScreen
import cum.nkds.naar.ui.screens.SearchScreen
import cum.nkds.naar.ui.screens.ViewerScreen
import cum.nkds.naar.ui.screens.SettingsScreen
import cum.nkds.naar.ui.screens.TrashScreen
import cum.nkds.naar.ui.theme.NaarTheme
import cum.nkds.naar.ui.updates.AppUpdateUiState
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.data.history.availableMedia
import cum.nkds.naar.ui.history.MediaHistoryViewModel
import cum.nkds.naar.ui.browse.MediaBrowseOptions
import cum.nkds.naar.ui.browse.MediaSelectionActions
import cum.nkds.naar.ui.browse.rememberBrowseMedia
import cum.nkds.naar.ui.browse.rememberMediaBrowseState
import java.util.Base64
import kotlin.random.Random

private object NaarRoute {
    const val Photos = "photos"
    const val Albums = "albums"
    const val Search = "search"
    const val Trash = "trash"
    const val Album = "album/{albumKey}?options={options}"
    const val Viewer = "viewer/{mediaIndex}?albumKey={albumKey}&searchQuery={searchQuery}&options={options}&trash={trash}&tagId={tagId}&shuffleSeed={shuffleSeed}&history={history}"
    const val Settings = "settings"
    const val HiddenFolders = "hidden-folders"
    const val TagSettings = "tag-settings"
    const val BlurFolders = "blur-folders"
    const val History = "history"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NaarNavigation(
    uiState: GalleryUiState,
    onRequestPermission: () -> Unit,
    onCreateTag: (String) -> Unit = {},
    onSetTag: (GalleryMedia, String, Boolean) -> Unit = { _, _, _ -> },
    onSelectTag: (String?) -> Unit = {},
    onDeleteTag: (String) -> Unit = {},
    onTrashMedia: (GalleryMedia) -> Unit = {},
    onRestoreMedia: (GalleryMedia) -> Unit = {},
    onDeleteTrashedMedia: (GalleryMedia) -> Unit = {},
    onTrashSelection: (List<GalleryMedia>) -> Unit = {},
    onDeleteTrashedSelection: (List<GalleryMedia>) -> Unit = {},
    onSetSelectionTag: (List<GalleryMedia>, String, Boolean) -> Unit = { _, _, _ -> },
    onMoveMedia: (List<GalleryMedia>) -> Unit = {},
    onCopyMedia: (List<GalleryMedia>) -> Unit = {},
    onCreateFolder: () -> Unit = {},
    onSetFolderHidden: (String, Boolean) -> Unit = { _, _ -> },
    onSetFolderBlurred: (String, Boolean) -> Unit = { _, _ -> },
    onInvertHiddenFolders: (List<String>) -> Unit = {},
    updateState: AppUpdateUiState = AppUpdateUiState(),
    onCheckForUpdates: () -> Unit = {},
    onShowUpdate: () -> Unit = {},
    historyViewModel: MediaHistoryViewModel = viewModel(),
    onRenameTag: (String, String) -> Unit = { _, _ -> },
    onMoveTag: (String, Int) -> Unit = { _, _ -> },
) {
    val navController = rememberNavController()
    val historyState by historyViewModel.uiState.collectAsStateWithLifecycle()
    val selectionActions = MediaSelectionActions(
        onDelete = onTrashSelection,
        onCreateTag = onCreateTag,
        onSetTag = onSetSelectionTag,
        onMove = onMoveMedia,
        onCopy = onCopyMedia,
    )
    // Keep the viewer stable when removing the active filter's tag from its photo.
    var viewerMedia by remember { mutableStateOf<List<GalleryMedia>?>(null) }
    var availableViewerMedia by remember { mutableStateOf<List<GalleryMedia>?>(null) }
    val scope = rememberCoroutineScope()
    var isOpeningShuffle by remember { mutableStateOf(false) }
    fun openShuffledViewer(
        media: List<GalleryMedia>,
        options: MediaBrowseOptions,
        albumKey: String? = null,
        searchQuery: String? = null,
        trash: Boolean = false,
        tagId: String? = null,
    ) {
        if (media.isEmpty() || isOpeningShuffle) return
        isOpeningShuffle = true
        val seed = Random.nextLong()
        scope.launch {
            try {
                val shuffled = withContext(Dispatchers.Default) { media.shuffled(Random(seed)) }
                viewerMedia = shuffled
                availableViewerMedia = null
                navController.navigate(viewerRoute(0, options, albumKey, searchQuery, trash, tagId, seed))
            } finally {
                isOpeningShuffle = false
            }
        }
    }
    LaunchedEffect(viewerMedia, uiState.media, uiState.trashedMedia) {
        availableViewerMedia = withContext(Dispatchers.Default) {
            val available = (uiState.media + uiState.trashedMedia).associateBy { it.key }
            // A move to or from the trash removes the item from this viewer's collection.
            viewerMedia?.mapNotNull { item ->
                available[item.key]?.takeIf { it.isTrashed == item.isTrashed }
            }
        }
    }
    val currentEntry = navController.currentBackStackEntryAsState().value
    val currentRoute = currentEntry?.destination?.route
    val selectedTab = when {
        currentRoute == NaarRoute.Albums || currentRoute == NaarRoute.Album -> NaarRoute.Albums
        currentRoute == NaarRoute.Search -> NaarRoute.Search
        currentRoute == NaarRoute.Trash -> NaarRoute.Trash
        else -> NaarRoute.Photos
    }
    val showNavigationBar = currentRoute == NaarRoute.Photos ||
        currentRoute == NaarRoute.Albums ||
        currentRoute == NaarRoute.Search ||
        currentRoute == NaarRoute.Trash ||
        currentRoute == NaarRoute.Album
    val onSelectTab: (String) -> Unit = { route ->
        if (route == selectedTab && (currentRoute == NaarRoute.Settings || currentRoute == NaarRoute.HiddenFolders || currentRoute == NaarRoute.TagSettings || currentRoute == NaarRoute.BlurFolders || currentRoute == NaarRoute.History)) {
            // Return directly so tab restoration does not reopen the settings just popped.
            navController.popBackStack(NaarRoute.Photos, inclusive = false)
        } else if (route != selectedTab) {
            navController.navigate(route) {
                popUpTo(NaarRoute.Photos) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    val background = MaterialTheme.colorScheme.surface
    val backdrop = rememberLayerBackdrop {
        drawRect(background)
        drawContent()
    }
    val insets = WindowInsets.systemBarsIgnoringVisibility.union(WindowInsets.displayCutout)
    Box(Modifier.fillMaxSize().background(background)) {
        NavHost(
            navController = navController,
            startDestination = NaarRoute.Photos,
            modifier = Modifier.fillMaxSize().layerBackdrop(backdrop),
            enterTransition = {
                fadeIn(animationSpec = tween(NAVIGATION_FADE_IN_DURATION_MS)) +
                    scaleIn(
                        animationSpec = tween(NAVIGATION_ANIMATION_DURATION_MS),
                        initialScale = NAVIGATION_INITIAL_SCALE,
                    )
            },
            exitTransition = {
                fadeOut(animationSpec = tween(NAVIGATION_FADE_OUT_DURATION_MS)) +
                    scaleOut(
                        animationSpec = tween(NAVIGATION_FADE_OUT_DURATION_MS),
                        targetScale = NAVIGATION_EXIT_SCALE,
                    )
            },
            popEnterTransition = {
                fadeIn(animationSpec = tween(NAVIGATION_FADE_IN_DURATION_MS)) +
                    scaleIn(
                        animationSpec = tween(NAVIGATION_ANIMATION_DURATION_MS),
                        initialScale = NAVIGATION_INITIAL_SCALE,
                    )
            },
            popExitTransition = {
                fadeOut(animationSpec = tween(NAVIGATION_FADE_OUT_DURATION_MS)) +
                    scaleOut(
                        animationSpec = tween(NAVIGATION_FADE_OUT_DURATION_MS),
                        targetScale = NAVIGATION_EXIT_SCALE,
                    )
            },
            predictivePopEnterTransition = { _ ->
                fadeIn(animationSpec = tween(NAVIGATION_FADE_IN_DURATION_MS)) +
                    scaleIn(
                        animationSpec = tween(NAVIGATION_ANIMATION_DURATION_MS),
                        initialScale = NAVIGATION_INITIAL_SCALE,
                    )
            },
            predictivePopExitTransition = { _ ->
                fadeOut(animationSpec = tween(NAVIGATION_FADE_OUT_DURATION_MS)) +
                    scaleOut(
                        animationSpec = tween(NAVIGATION_FADE_OUT_DURATION_MS),
                        targetScale = NAVIGATION_EXIT_SCALE,
                    )
            },
            sizeTransform = { null },
        ) {
            composable(NaarRoute.Photos) {
                val browseState = rememberMediaBrowseState()
                BrowseScaffold {
                    GalleryScreen(
                        uiState = uiState,
                        onRequestPermission = onRequestPermission,
                        browseState = browseState,
                        onMediaClick = { media, index ->
                            viewerMedia = media
                            availableViewerMedia = null
                            navController.navigate(viewerRoute(index, browseState.options, tagId = uiState.selectedTagId))
                        },
                        onSettings = { navController.navigate(NaarRoute.Settings) },
                        onSelectTag = onSelectTag,
                        selectionActions = selectionActions,
                        onShuffleMedia = { media ->
                            openShuffledViewer(media, browseState.options, tagId = uiState.selectedTagId)
                        },
                    )
                }
            }

            composable(NaarRoute.Albums) {
                val browseState = rememberMediaBrowseState()
                BrowseScaffold {
                    AlbumsScreen(
                        uiState = uiState,
                        onRequestPermission = onRequestPermission,
                        browseState = browseState,
                        onCreateFolder = onCreateFolder,
                        onAlbumClick = { album ->
                            navController.navigate("album/${albumKey(album.id)}?options=${Uri.encode(browseState.options.forMedia().encode())}")
                        },
                    )
                }
            }

            composable(NaarRoute.Search) {
                var query by rememberSaveable { mutableStateOf("") }
                val browseState = rememberMediaBrowseState()
                BrowseScaffold {
                    SearchScreen(
                        uiState = uiState,
                        query = query,
                        onQueryChange = { query = it },
                        onRequestPermission = onRequestPermission,
                        browseState = browseState,
                        selectionActions = selectionActions,
                        onMediaClick = { results, index ->
                            viewerMedia = results
                            availableViewerMedia = null
                            navController.navigate(viewerRoute(index, browseState.options, searchQuery = query.trim()))
                        },
                        onShuffleMedia = { results ->
                            openShuffledViewer(results, browseState.options, searchQuery = query.trim())
                        },
                    )
                }
            }

            composable(NaarRoute.Trash) {
                val browseState = rememberMediaBrowseState()
                BrowseScaffold {
                    TrashScreen(
                        uiState = uiState,
                        onRequestPermission = onRequestPermission,
                        browseState = browseState,
                        selectionActions = selectionActions.copy(onDelete = onDeleteTrashedSelection),
                        onMediaClick = { media, index ->
                            viewerMedia = media
                            availableViewerMedia = null
                            navController.navigate(viewerRoute(index, browseState.options, trash = true))
                        },
                        onShuffleMedia = { media ->
                            openShuffledViewer(media, browseState.options, trash = true)
                        },
                    )
                }
            }

            composable(NaarRoute.Settings) {
                BrowseScaffold(reserveNavigationBarSpace = false) {
                    SettingsScreen(
                        onBack = { navController.navigateUp() },
                        onHiddenFolders = { navController.navigate(NaarRoute.HiddenFolders) },
                        onTags = { navController.navigate(NaarRoute.TagSettings) },
                        onBlurFolders = { navController.navigate(NaarRoute.BlurFolders) },
                        onHistory = { navController.navigate(NaarRoute.History) },
                        updateState = updateState,
                        onCheckForUpdates = onCheckForUpdates,
                        onShowUpdate = onShowUpdate,
                    )
                }
            }

            composable(NaarRoute.History) {
                val history = remember(historyState.entries, uiState.media, uiState.hasPermission) {
                    historyState.entries.availableMedia(if (uiState.hasPermission) uiState.media else emptyList())
                }
                BrowseScaffold(reserveNavigationBarSpace = false) {
                    HistoryScreen(
                        history = history,
                        hasEntries = historyState.entries.isNotEmpty(),
                        isLoading = historyState.isLoading || uiState.isLoading,
                        error = historyState.error ?: if (uiState.hasError) R.string.gallery_load_error else null,
                        onBack = { navController.navigateUp() },
                        onClear = historyViewModel::clear,
                        onMediaClick = { media, index ->
                            viewerMedia = media
                            availableViewerMedia = null
                            navController.navigate(viewerRoute(index, MediaBrowseOptions(), history = true))
                        },
                        hasPermission = uiState.hasPermission,
                        canRequestMoreMedia = uiState.canRequestMoreMedia,
                        onRequestPermission = onRequestPermission,
                    )
                }
            }

            composable(NaarRoute.HiddenFolders) {
                BrowseScaffold(reserveNavigationBarSpace = false) {
                    HiddenFoldersScreen(
                        folders = uiState.availableFolders,
                        hiddenFolderIds = uiState.hiddenFolderIds,
                        isLoading = uiState.isLoading || uiState.isLoadingAlbums || uiState.isLoadingTrash,
                        hasError = uiState.hasError || uiState.hasTrashError,
                        hasPermission = uiState.hasPermission,
                        canRequestMoreMedia = uiState.canRequestMoreMedia,
                        onSetFolderHidden = onSetFolderHidden,
                        onInvertSelection = { onInvertHiddenFolders(uiState.availableFolders.map { it.id }) },
                        onRequestPermission = onRequestPermission,
                        onBack = { navController.navigateUp() },
                    )
                }
            }

            composable(NaarRoute.TagSettings) {
                BrowseScaffold(reserveNavigationBarSpace = false) {
                    TagSettingsScreen(
                        tags = uiState.tags,
                        onCreateTag = onCreateTag,
                        onRenameTag = onRenameTag,
                        onMoveTag = onMoveTag,
                        onDeleteTag = onDeleteTag,
                        onBack = { navController.navigateUp() },
                    )
                }
            }

            composable(NaarRoute.BlurFolders) {
                BrowseScaffold(reserveNavigationBarSpace = false) {
                    BlurFoldersScreen(
                        folders = uiState.availableFolders,
                        blurredFolderIds = uiState.blurredFolderIds,
                        onSetFolderBlurred = onSetFolderBlurred,
                        onBack = { navController.navigateUp() },
                    )
                }
            }

            composable(
                route = NaarRoute.Album,
                arguments = listOf(
                    navArgument("albumKey") { type = NavType.StringType },
                    navArgument("options") { type = NavType.StringType; nullable = true; defaultValue = null },
                ),
            ) { entry ->
                val albumKey = entry.arguments?.getString("albumKey").orEmpty()
                val album = uiState.albums.firstOrNull { albumKey(it.id) == albumKey }
                val browseState = rememberMediaBrowseState(MediaBrowseOptions.decode(entry.arguments?.getString("options")))
                BrowseScaffold {
                    AlbumScreen(
                        uiState = uiState,
                        album = album,
                        onBack = { navController.navigateUp() },
                        browseState = browseState,
                        selectionActions = selectionActions,
                        onMediaClick = { media, index ->
                            album?.let {
                                viewerMedia = media
                                availableViewerMedia = null
                                navController.navigate(
                                    viewerRoute(index, browseState.options, albumKey = albumKey(it.id)),
                                )
                            }
                        },
                        onShuffleMedia = { media ->
                            album?.let { openShuffledViewer(media, browseState.options, albumKey = albumKey(it.id)) }
                        },
                    )
                }
            }

            composable(
                route = NaarRoute.Viewer,
                arguments = listOf(
                    navArgument("mediaIndex") { type = NavType.IntType },
                    navArgument("albumKey") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                    navArgument("searchQuery") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                    navArgument("options") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("trash") { type = NavType.BoolType; defaultValue = false },
                    navArgument("tagId") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("shuffleSeed") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("history") { type = NavType.BoolType; defaultValue = false },
                ),
            ) { entry ->
                val albumKey = entry.arguments?.getString("albumKey")
                val searchQuery = entry.arguments?.getString("searchQuery")
                val isTrash = entry.arguments?.getBoolean("trash") == true
                val isHistory = entry.arguments?.getBoolean("history") == true
                // Viewing an item updates history. Keep this viewer's original order across recreation.
                val historyKeys by rememberSaveable {
                    mutableStateOf(if (isHistory) viewerMedia?.mapTo(ArrayList()) { it.key } else null)
                }
                val sourceMedia = if (isTrash) uiState.trashedMedia else if (albumKey != null) {
                    uiState.albums.firstOrNull { albumKey(it.id) == albumKey }?.media.orEmpty()
                } else uiState.media
                // Rebuild the same filtered and sorted collection after activity or process recreation.
                val restoredMedia = if (viewerMedia == null) {
                    if (isHistory) remember(historyKeys, historyState.entries, uiState.media) {
                        val available = historyState.entries.availableMedia(uiState.media).associateBy { it.media.key }
                        historyKeys.orEmpty().mapNotNull { available[it]?.media }
                    } else rememberBrowseMedia(
                        media = if (uiState.hasPermission) sourceMedia else emptyList(),
                        options = MediaBrowseOptions.decode(entry.arguments?.getString("options")),
                        query = searchQuery,
                        tagId = entry.arguments?.getString("tagId"),
                        mediaTags = uiState.mediaTags,
                        shuffleSeed = entry.arguments?.getString("shuffleSeed")?.toLongOrNull(),
                    ).value
                } else null
                val media = if (!uiState.hasPermission) emptyList() else availableViewerMedia ?: viewerMedia ?: restoredMedia.orEmpty()
                NaarTheme(darkTheme = true) {
                    ViewerScreen(
                        media = media,
                        isLoading = (if (isTrash) uiState.isLoadingTrash else uiState.isLoading) ||
                            (isHistory && historyState.isLoading) ||
                            (uiState.hasPermission && viewerMedia == null && restoredMedia == null),
                        mediaIndex = entry.arguments?.getInt("mediaIndex") ?: 0,
                        isCurrentDestination = currentEntry == entry,
                        onBack = { navController.navigateUp() },
                        tags = uiState.tags,
                        mediaTags = uiState.mediaTags,
                        onCreateTag = onCreateTag,
                        onSetTag = onSetTag,
                        onMoveToTrash = onTrashMedia,
                        onRestoreFromTrash = onRestoreMedia,
                        onDeleteTrashedMedia = onDeleteTrashedMedia,
                        onMoveMedia = { onMoveMedia(listOf(it)) },
                        onCopyMedia = { onCopyMedia(listOf(it)) },
                        onMediaViewed = historyViewModel::record,
                    )
                }
            }
        }
        if (showNavigationBar) {
            NaarNavigationBar(
                selectedTab = selectedTab,
                onSelectTab = onSelectTab,
                backdrop = backdrop,
                modifier = Modifier.align(Alignment.BottomCenter),
                windowInsets = insets.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
            )
        }
    }
}

private const val NAVIGATION_ANIMATION_DURATION_MS = 300
private const val NAVIGATION_FADE_IN_DURATION_MS = 180
private const val NAVIGATION_FADE_OUT_DURATION_MS = 150
private const val NAVIGATION_INITIAL_SCALE = 0.97f
private const val NAVIGATION_EXIT_SCALE = 0.99f

private fun viewerRoute(
    index: Int,
    options: MediaBrowseOptions,
    albumKey: String? = null,
    searchQuery: String? = null,
    trash: Boolean = false,
    tagId: String? = null,
    shuffleSeed: Long? = null,
    history: Boolean = false,
): String = buildString {
    append("viewer/$index?options=${Uri.encode(options.encode())}")
    if (albumKey != null) append("&albumKey=${Uri.encode(albumKey)}")
    if (searchQuery != null) append("&searchQuery=${Uri.encode(searchQuery)}")
    if (trash) append("&trash=true")
    if (tagId != null) append("&tagId=${Uri.encode(tagId)}")
    if (shuffleSeed != null) append("&shuffleSeed=$shuffleSeed")
    if (history) append("&history=true")
}

private fun albumKey(id: String): String =
    Base64.getUrlEncoder().withoutPadding().encodeToString(id.toByteArray(Charsets.UTF_8))
