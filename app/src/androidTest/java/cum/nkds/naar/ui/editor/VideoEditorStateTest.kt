package cum.nkds.naar.ui.editor

import android.app.Application
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import androidx.test.platform.app.InstrumentationRegistry
import cum.nkds.naar.data.editor.PhotoFilter
import cum.nkds.naar.data.editor.PhotoCrop
import cum.nkds.naar.data.editor.VideoEdit
import cum.nkds.naar.data.editor.createEditorVideo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test

class VideoEditorStateTest {
    @Test fun savedStateRestoresTheEditInANewViewModelAfterProcessRecreation() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val application = context.applicationContext as Application
        val file = createEditorVideo(context, withAudio = false)
        val store = ViewModelStore()
        try {
            val state = SavedStateHandle(mapOf(VideoEditorViewModel.SOURCE_URI to Uri.fromFile(file).toString()))
            val first = withContext(Dispatchers.Main) {
                VideoEditorViewModel(application, state).also { store.put("first", it) }
            }
            withTimeout(10_000L) { first.uiState.first { !it.loading } }
            val edit = VideoEdit(startMs = 350L, endMs = 1650L, speed = .5f, quarterTurns = 1,
                flipHorizontal = true, muted = true, filter = PhotoFilter.Sepia, crop = PhotoCrop(.125f, .25f, .875f, .75f))
            val restored = withContext(Dispatchers.Main) {
                first.commit(edit)
                val restoredState = SavedStateHandle(state.keys().associateWith { state.get<Any?>(it) })
                store.clear()
                VideoEditorViewModel(application, restoredState).also { store.put("restored", it) }
            }
            val result = withTimeout(10_000L) { restored.uiState.first { !it.loading } }
            assertEquals(null, result.error)
            assertEquals(edit, result.edit)
        } finally {
            withContext(Dispatchers.Main) { store.clear() }
            file.delete()
        }
    }
}
