package cum.nkds.naar.data

import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class GalleryPreferences(private val preferences: SharedPreferences) {
    private val _gridColumns = MutableStateFlow(preferences.getInt(GRID_COLUMNS, 2).coerceIn(2, 4))
    val gridColumns = _gridColumns.asStateFlow()

    fun setGridColumns(columns: Int) {
        val next = columns.coerceIn(2, 4)
        if (next == _gridColumns.value) return
        preferences.edit().putInt(GRID_COLUMNS, next).apply()
        _gridColumns.value = next
    }

    private companion object {
        const val GRID_COLUMNS = "grid_columns"
    }
}
