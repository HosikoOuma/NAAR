package cum.nkds.naar.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import cum.nkds.naar.R
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.ui.browse.MediaSort
import cum.nkds.naar.ui.browse.browseDate
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

@Composable
internal fun BoxScope.ScrollingMediaDateBubble(
    media: List<GalleryMedia>,
    state: MasonryGridState,
    modifier: Modifier = Modifier,
    sort: MediaSort = MediaSort.DateAdded,
    isScrollbarDragging: Boolean = false,
) {
    val date by remember(media, state, sort) {
        derivedStateOf { state.firstVisibleItemIndex?.let(media::getOrNull)?.browseDate(sort)?.takeIf { it > 0L } }
    }
    val locale = LocalConfiguration.current.locales[0]
    val formattedDate = remember(date, locale) {
        date?.let { DateFormat.getDateInstance(DateFormat.MEDIUM, locale).format(Date(it)) }
    }
    val dateDescription = formattedDate?.let {
        stringResource(if (sort == MediaSort.Date) R.string.scrolling_media_date else R.string.scrolling_media_added_date, it)
    }
    var visible by remember(state) { mutableStateOf(false) }

    LaunchedEffect(state, isScrollbarDragging) {
        snapshotFlow { state.isScrollInProgress || isScrollbarDragging }.collectLatest { scrolling ->
            if (scrolling) {
                visible = true
            } else {
                delay(700)
                visible = false
            }
        }
    }

    AnimatedVisibility(
        visible = visible && formattedDate != null,
        modifier = modifier.align(Alignment.TopCenter).padding(start = 16.dp, top = 8.dp, end = 16.dp),
        enter = fadeIn(tween(120)),
        exit = fadeOut(tween(180)),
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            tonalElevation = 2.dp,
            shadowElevation = 4.dp,
        ) {
            Text(
                text = formattedDate.orEmpty(),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp).semantics {
                    contentDescription = dateDescription.orEmpty()
                },
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}
