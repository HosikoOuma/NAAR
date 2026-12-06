package cum.nkds.naar.ui.browse

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import cum.nkds.naar.data.GalleryMedia

@Stable
class MediaSelectionState(initialKeys: Set<String> = emptySet()) {
    // Keep insertion order so sharing starts with the first selected item.
    var selectedKeys: Set<String> by mutableStateOf(initialKeys.toSet())
        private set

    val isActive: Boolean get() = selectedKeys.isNotEmpty()

    fun toggle(key: String) {
        selectedKeys = if (key in selectedKeys) selectedKeys - key else selectedKeys + key
    }

    fun selectAll(keys: Collection<String>) { selectedKeys = selectedKeys + keys }

    fun clear() { selectedKeys = emptySet() }

    internal fun retain(keys: Set<String>) { selectedKeys = selectedKeys.intersect(keys) }

    internal fun startRange(keys: List<String>, anchor: Int): MediaSelectionRange {
        require(anchor in keys.indices)
        return MediaSelectionRange(keys, anchor, selectedKeys) { selectedKeys = it }.also { it.update(anchor) }
    }

    companion object {
        val Saver = listSaver<MediaSelectionState, String>(
            save = { it.selectedKeys.toList() },
            restore = { MediaSelectionState(it.toSet()) },
        )
    }
}

/** Rebuilds the range from its starting selection so reversing a drag restores earlier choices. */
internal class MediaSelectionRange(
    private val keys: List<String>,
    private val anchor: Int,
    private val initial: Set<String>,
    private val onChange: (Set<String>) -> Unit,
) {
    private val selecting = keys[anchor] !in initial
    private var previous = -1

    fun update(index: Int) {
        if (index !in keys.indices || index == previous) return
        previous = index
        val indices = if (index >= anchor) anchor..index else anchor downTo index
        val range = indices.mapTo(LinkedHashSet()) { keys[it] }
        onChange(if (selecting) initial + range else initial - range)
    }
}

@Composable
internal fun rememberMediaSelectionState(
    media: List<GalleryMedia>?,
    vararg inputs: Any?,
): MediaSelectionState {
    val state = rememberSaveable(*inputs, saver = MediaSelectionState.Saver) { MediaSelectionState() }
    LaunchedEffect(media, state) {
        if (media != null) state.retain(media.mapTo(HashSet()) { it.key })
    }
    return state
}

data class MediaSelectionActions(
    val onDelete: (List<GalleryMedia>) -> Unit = {},
    val onCreateTag: (String) -> Unit = {},
    val onSetTag: (List<GalleryMedia>, String, Boolean) -> Unit = { _, _, _ -> },
    val onMove: (List<GalleryMedia>) -> Unit = {},
    val onCopy: (List<GalleryMedia>) -> Unit = {},
)
