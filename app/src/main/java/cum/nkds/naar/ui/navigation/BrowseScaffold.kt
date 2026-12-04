package cum.nkds.naar.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BrowseScaffold(
    selectedTab: String,
    onSelectTab: (String) -> Unit,
    content: @Composable () -> Unit,
) {
    // Keep each browsing destination's bounds stable while the viewer hides system bars.
    val insets = WindowInsets.systemBarsIgnoringVisibility.union(WindowInsets.displayCutout)
    Scaffold(
        contentWindowInsets = insets,
        bottomBar = {
            NaarNavigationBar(
                selectedTab = selectedTab,
                onSelectTab = onSelectTab,
                windowInsets = insets.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
            )
        },
    ) { contentPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .consumeWindowInsets(contentPadding),
        ) {
            content()
        }
    }
}
