package cum.nkds.naar.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cum.nkds.naar.ui.glass.LocalBrowseBottomPadding

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BrowseScaffold(
    reserveNavigationBarSpace: Boolean = true,
    content: @Composable () -> Unit,
) {
    // Keep each browsing destination's bounds stable while the viewer hides system bars.
    val insets = WindowInsets.systemBarsIgnoringVisibility.union(WindowInsets.displayCutout)
    val background = MaterialTheme.colorScheme.surface
    val bottomInset = insets.asPaddingValues().calculateBottomPadding()
    val bottomPadding = if (reserveNavigationBarSpace) 88.dp + bottomInset else bottomInset
    CompositionLocalProvider(LocalBrowseBottomPadding provides bottomPadding) {
        Box(Modifier.fillMaxSize().background(background)) {
            Box(
                Modifier.fillMaxSize()
                    .windowInsetsPadding(insets.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
            ) { content() }
        }
    }
}
