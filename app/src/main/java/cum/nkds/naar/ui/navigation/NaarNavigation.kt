package cum.nkds.naar.ui.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import cum.nkds.naar.ui.gallery.GalleryUiState
import cum.nkds.naar.ui.screens.AlbumScreen
import cum.nkds.naar.ui.screens.AlbumsScreen
import cum.nkds.naar.ui.screens.GalleryScreen
import cum.nkds.naar.ui.screens.ViewerScreen
import cum.nkds.naar.ui.screens.TagBackupsScreen
import cum.nkds.naar.ui.screens.TrashScreen
import cum.nkds.naar.ui.theme.NaarTheme
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.ui.components.TagDialog
import java.util.Base64

private object NaarRoute {
    const val Photos = "photos"
    const val Albums = "albums"
    const val Trash = "trash"
    const val Album = "album/{albumKey}"
    const val Viewer = "viewer/{mediaIndex}?albumKey={albumKey}"
    const val Backups = "tag-backups"
}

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
) {
    val navController = rememberNavController()
    var showTags by remember { mutableStateOf(false) }
    // Keep the viewer stable when removing the active filter's tag from its photo.
    var viewerMedia by remember { mutableStateOf<List<GalleryMedia>?>(null) }
    var availableViewerMedia by remember { mutableStateOf<List<GalleryMedia>?>(null) }
    LaunchedEffect(viewerMedia, uiState.media, uiState.trashedMedia) {
        availableViewerMedia = withContext(Dispatchers.Default) {
            val available = (uiState.media + uiState.trashedMedia).associateBy { it.key }
            // A move to or from the trash removes the item from this viewer's collection.
            viewerMedia?.mapNotNull { item ->
                available[item.key]?.takeIf { it.isTrashed == item.isTrashed }
            }
        }
    }
    if (showTags) TagDialog(uiState.tags, onCreateTag, { showTags = false }, onDelete = onDeleteTag)
    val currentEntry = navController.currentBackStackEntryAsState().value
    val currentRoute = currentEntry?.destination?.route
    val selectedTab = when {
        currentRoute == NaarRoute.Albums || currentRoute == NaarRoute.Album -> NaarRoute.Albums
        currentRoute == NaarRoute.Trash -> NaarRoute.Trash
        else -> NaarRoute.Photos
    }
    val onSelectTab: (String) -> Unit = { route ->
        if (route != selectedTab || currentRoute == NaarRoute.Backups) {
            navController.navigate(route) {
                popUpTo(NaarRoute.Photos) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = NaarRoute.Photos,
        modifier = Modifier.fillMaxSize(),
        enterTransition = {
            slideInHorizontally(
                animationSpec = tween(NAVIGATION_ANIMATION_DURATION_MS),
                initialOffsetX = { width -> -width },
            )
        },
        exitTransition = {
            slideOutHorizontally(
                animationSpec = tween(NAVIGATION_ANIMATION_DURATION_MS),
                targetOffsetX = { width -> width },
            )
        },
        popEnterTransition = {
            slideInHorizontally(
                animationSpec = tween(NAVIGATION_ANIMATION_DURATION_MS),
                initialOffsetX = { width -> width },
            )
        },
        popExitTransition = {
            slideOutHorizontally(
                animationSpec = tween(NAVIGATION_ANIMATION_DURATION_MS),
                targetOffsetX = { width -> -width },
            )
        },
        predictivePopEnterTransition = { _ ->
            slideInHorizontally(
                animationSpec = tween(NAVIGATION_ANIMATION_DURATION_MS),
                initialOffsetX = { width -> width },
            )
        },
        predictivePopExitTransition = { _ ->
            slideOutHorizontally(
                animationSpec = tween(NAVIGATION_ANIMATION_DURATION_MS),
                targetOffsetX = { width -> -width },
            )
        },
        sizeTransform = { null },
    ) {
        composable(NaarRoute.Photos) {
            BrowseScaffold(selectedTab = NaarRoute.Photos, onSelectTab = onSelectTab) {
                GalleryScreen(
                    uiState = uiState,
                    onRequestPermission = onRequestPermission,
                    onMediaClick = { index ->
                        viewerMedia = uiState.visibleMedia
                        availableViewerMedia = null
                        navController.navigate("viewer/$index")
                    },
                    onManageTags = { showTags = true },
                    onSelectTag = onSelectTag,
                    onBackups = { navController.navigate(NaarRoute.Backups) },
                )
            }
        }

        composable(NaarRoute.Albums) {
            BrowseScaffold(selectedTab = NaarRoute.Albums, onSelectTab = onSelectTab) {
                AlbumsScreen(
                    uiState = uiState,
                    onRequestPermission = onRequestPermission,
                    onAlbumClick = { album ->
                        navController.navigate("album/${albumKey(album.id)}")
                    },
                )
            }
        }

        composable(NaarRoute.Trash) {
            BrowseScaffold(selectedTab = NaarRoute.Trash, onSelectTab = onSelectTab) {
                TrashScreen(
                    uiState = uiState,
                    onRequestPermission = onRequestPermission,
                    onMediaClick = { index ->
                        viewerMedia = uiState.trashedMedia
                        availableViewerMedia = null
                        navController.navigate("viewer/$index")
                    },
                )
            }
        }

        composable(NaarRoute.Backups) {
            BrowseScaffold(selectedTab = NaarRoute.Photos, onSelectTab = onSelectTab) {
                TagBackupsScreen(onBack = { navController.navigateUp() })
            }
        }

        composable(
            route = NaarRoute.Album,
            arguments = listOf(navArgument("albumKey") { type = NavType.StringType }),
        ) { entry ->
            val albumKey = entry.arguments?.getString("albumKey").orEmpty()
            val album = uiState.albums.firstOrNull { albumKey(it.id) == albumKey }
            BrowseScaffold(selectedTab = NaarRoute.Albums, onSelectTab = onSelectTab) {
                AlbumScreen(
                    uiState = uiState,
                    album = album,
                    onBack = { navController.navigateUp() },
                    onMediaClick = { index ->
                        album?.let {
                            viewerMedia = it.media
                            availableViewerMedia = null
                            navController.navigate(
                                "viewer/$index?albumKey=${albumKey(it.id)}",
                            )
                        }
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
            ),
        ) { entry ->
            val albumKey = entry.arguments?.getString("albumKey")
            val media = if (!uiState.hasPermission) emptyList() else availableViewerMedia ?: viewerMedia ?: if (albumKey == null) {
                uiState.media
            } else {
                uiState.albums.firstOrNull { albumKey(it.id) == albumKey }?.media.orEmpty()
            }
            NaarTheme(darkTheme = true) {
                ViewerScreen(
                    media = media,
                    isLoading = uiState.isLoading,
                    mediaIndex = entry.arguments?.getInt("mediaIndex") ?: 0,
                    isCurrentDestination = currentEntry == entry,
                    onBack = { navController.navigateUp() },
                    tags = uiState.tags,
                    mediaTags = uiState.mediaTags,
                    onCreateTag = onCreateTag,
                    onSetTag = onSetTag,
                    onDeleteTag = onDeleteTag,
                    onMoveToTrash = onTrashMedia,
                    onRestoreFromTrash = onRestoreMedia,
                    onDeleteTrashedMedia = onDeleteTrashedMedia,
                )
            }
        }
    }
}

private const val NAVIGATION_ANIMATION_DURATION_MS = 300

private fun albumKey(id: String): String =
    Base64.getUrlEncoder().withoutPadding().encodeToString(id.toByteArray(Charsets.UTF_8))
