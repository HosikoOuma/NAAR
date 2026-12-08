package cum.nkds.naar.data

import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class GalleryPreferences(private val preferences: SharedPreferences) {
    private val _gridColumns = MutableStateFlow(preferences.getInt(GRID_COLUMNS, 2).coerceIn(2, 4))
    val gridColumns = _gridColumns.asStateFlow()

    private val _showShuffleButton = MutableStateFlow(preferences.getBoolean(SHOW_SHUFFLE_BUTTON, false))
    val showShuffleButton = _showShuffleButton.asStateFlow()

    private val _saveViewingHistory = MutableStateFlow(preferences.getBoolean(SAVE_VIEWING_HISTORY, false))
    val saveViewingHistory = _saveViewingHistory.asStateFlow()

    private val _hiddenFolderIds = MutableStateFlow(
        preferences.getStringSet(HIDDEN_FOLDER_IDS, emptySet()).orEmpty().toSet(),
    )
    val hiddenFolderIds = _hiddenFolderIds.asStateFlow()

    private val _blurPreviews = MutableStateFlow(preferences.getBoolean(BLUR_PREVIEWS, false))
    val blurPreviews = _blurPreviews.asStateFlow()

    private val _blurFolders = MutableStateFlow(preferences.getBoolean(BLUR_FOLDERS, false))
    val blurFolders = _blurFolders.asStateFlow()

    private val _blurTrash = MutableStateFlow(preferences.getBoolean(BLUR_TRASH, false))
    val blurTrash = _blurTrash.asStateFlow()

    private val _hideContentInRecents = MutableStateFlow(preferences.getBoolean(HIDE_CONTENT_IN_RECENTS, false))
    val hideContentInRecents = _hideContentInRecents.asStateFlow()

    private val _blurredFolderIds = MutableStateFlow(
        preferences.getStringSet(BLURRED_FOLDER_IDS, emptySet()).orEmpty().toSet(),
    )
    val blurredFolderIds = _blurredFolderIds.asStateFlow()

    fun setGridColumns(columns: Int) {
        val next = columns.coerceIn(2, 4)
        if (next == _gridColumns.value) return
        preferences.edit().putInt(GRID_COLUMNS, next).apply()
        _gridColumns.value = next
    }

    fun setShowShuffleButton(enabled: Boolean) = setBoolean(SHOW_SHUFFLE_BUTTON, enabled, _showShuffleButton)

    fun setSaveViewingHistory(enabled: Boolean) = setBoolean(SAVE_VIEWING_HISTORY, enabled, _saveViewingHistory)

    fun setFolderHidden(folderId: String, hidden: Boolean) {
        val current = _hiddenFolderIds.value
        saveHiddenFolders(if (hidden) current + folderId else current - folderId)
    }

    fun invertHiddenFolders(folderIds: Collection<String>) {
        val next = _hiddenFolderIds.value.toMutableSet()
        folderIds.toSet().forEach { id ->
            if (!next.add(id)) next.remove(id)
        }
        saveHiddenFolders(next)
    }

    fun setBlurPreviews(enabled: Boolean) = setBoolean(BLUR_PREVIEWS, enabled, _blurPreviews)

    fun setBlurFolders(enabled: Boolean) = setBoolean(BLUR_FOLDERS, enabled, _blurFolders)

    fun setBlurTrash(enabled: Boolean) = setBoolean(BLUR_TRASH, enabled, _blurTrash)

    fun setHideContentInRecents(enabled: Boolean) = setBoolean(HIDE_CONTENT_IN_RECENTS, enabled, _hideContentInRecents)

    fun setFolderBlurred(folderId: String, blurred: Boolean) {
        val current = _blurredFolderIds.value
        saveBlurredFolders(if (blurred) current + folderId else current - folderId)
    }

    private fun setBoolean(key: String, value: Boolean, state: MutableStateFlow<Boolean>) {
        if (value == state.value) return
        preferences.edit().putBoolean(key, value).apply()
        state.value = value
    }

    private fun saveHiddenFolders(folderIds: Set<String>) {
        val next = folderIds.toSet()
        if (next == _hiddenFolderIds.value) return
        preferences.edit().putStringSet(HIDDEN_FOLDER_IDS, next).apply()
        _hiddenFolderIds.value = next
    }

    private fun saveBlurredFolders(folderIds: Set<String>) {
        val next = folderIds.toSet()
        if (next == _blurredFolderIds.value) return
        preferences.edit().putStringSet(BLURRED_FOLDER_IDS, next).apply()
        _blurredFolderIds.value = next
    }

    private companion object {
        const val GRID_COLUMNS = "grid_columns"
        const val SHOW_SHUFFLE_BUTTON = "show_shuffle_button"
        const val SAVE_VIEWING_HISTORY = "save_viewing_history"
        const val HIDDEN_FOLDER_IDS = "hidden_folder_ids"
        const val BLUR_PREVIEWS = "blur_previews"
        const val BLUR_FOLDERS = "blur_folders"
        const val BLUR_TRASH = "blur_trash"
        const val HIDE_CONTENT_IN_RECENTS = "hide_content_in_recents"
        const val BLURRED_FOLDER_IDS = "blurred_folder_ids"
    }
}
