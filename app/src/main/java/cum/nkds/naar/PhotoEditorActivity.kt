package cum.nkds.naar

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.ui.editor.PhotoEditorScreen
import cum.nkds.naar.ui.editor.PhotoEditorViewModel
import cum.nkds.naar.ui.theme.NaarTheme

class PhotoEditorActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent.getStringExtra(PhotoEditorViewModel.SOURCE_URI) == null) {
            finish()
            return
        }
        enableEdgeToEdge()
        setContent {
            NaarTheme(darkTheme = true) {
                val model: PhotoEditorViewModel = viewModel()
                val state by model.uiState.collectAsStateWithLifecycle()
                LaunchedEffect(state.savedUri) {
                    state.savedUri?.let { uri ->
                        setResult(RESULT_OK, Intent().setData(uri))
                        Toast.makeText(this@PhotoEditorActivity, R.string.editor_saved, Toast.LENGTH_LONG).show()
                        finish()
                    }
                }
                PhotoEditorScreen(state = state, model = model, onClose = ::finish)
            }
        }
    }

    companion object {
        fun intent(context: Context, media: GalleryMedia): Intent = Intent(context, PhotoEditorActivity::class.java).apply {
            // This private activity shares the viewer's UID and its existing content URI grants.
            putExtra(PhotoEditorViewModel.SOURCE_URI, media.uri.toString())
            putExtra(PhotoEditorViewModel.SOURCE_NAME, media.displayName)
            putExtra(PhotoEditorViewModel.SOURCE_DATE, media.dateTaken)
        }
    }
}
