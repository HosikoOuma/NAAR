package cum.nkds.naar.ui.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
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
import cum.nkds.naar.ui.theme.NaarTheme
import java.util.Base64

private object NaarRoute {
    const val Photos = "photos"
    const val Albums = "albums"
    const val Album = "album/{albumKey}"
    const val Viewer = "viewer/{mediaIndex}?albumKey={albumKey}"
}

@Composable
fun NaarNavigation(
    uiState: GalleryUiState,
    onRequestPermission: () -> Unit,
) {
    val navController = rememberNavController()
    val currentEntry = navController.currentBackStackEntryAsState().value
    val currentRoute = currentEntry?.destination?.route
    val selectedTab = when {
        currentRoute == NaarRoute.Albums || currentRoute == NaarRoute.Album -> NaarRoute.Albums
        else -> NaarRoute.Photos
    }
    val onSelectTab: (String) -> Unit = { route ->
        if (route != selectedTab) {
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
                    onMediaClick = { index -> navController.navigate("viewer/$index") },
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
            val media = if (albumKey == null) {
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
                )
            }
        }
    }
}

private const val NAVIGATION_ANIMATION_DURATION_MS = 300

private fun albumKey(id: String): String =
    Base64.getUrlEncoder().withoutPadding().encodeToString(id.toByteArray(Charsets.UTF_8))
