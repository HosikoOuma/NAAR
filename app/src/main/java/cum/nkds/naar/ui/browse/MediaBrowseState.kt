package cum.nkds.naar.ui.browse

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

@Stable
class MediaBrowseState(initialOptions: MediaBrowseOptions = MediaBrowseOptions()) {
    var options by mutableStateOf(initialOptions)

    companion object {
        val Saver = Saver<MediaBrowseState, String>(
            save = { it.options.encode() },
            restore = { MediaBrowseState(MediaBrowseOptions.decode(it)) },
        )
    }
}

@Composable
fun rememberMediaBrowseState(initialOptions: MediaBrowseOptions = MediaBrowseOptions()): MediaBrowseState =
    rememberSaveable(saver = MediaBrowseState.Saver) { MediaBrowseState(initialOptions) }
