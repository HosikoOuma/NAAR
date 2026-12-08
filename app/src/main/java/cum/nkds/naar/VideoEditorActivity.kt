package cum.nkds.naar

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.ui.editor.VideoEditorScreen
import cum.nkds.naar.ui.editor.VideoEditorViewModel
import cum.nkds.naar.ui.theme.NaarTheme

class VideoEditorActivity : NaarActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent.getStringExtra(VideoEditorViewModel.SOURCE_URI) == null) {
            finish()
            return
        }
        enableEdgeToEdge()
        setContent {
            NaarTheme(darkTheme = true) {
                val model: VideoEditorViewModel = viewModel()
                val state by model.uiState.collectAsStateWithLifecycle()
                LaunchedEffect(state.savedUri) {
                    state.savedUri?.let { uri ->
                        setResult(RESULT_OK, Intent().setData(uri))
                        Toast.makeText(this@VideoEditorActivity, R.string.video_editor_saved, Toast.LENGTH_LONG).show()
                        finish()
                    }
                }
                VideoEditorScreen(state, model, onClose = ::finish)
            }
        }
    }

    companion object {
        fun intent(context: Context, media: GalleryMedia): Intent = Intent(context, VideoEditorActivity::class.java).apply {
            putExtra(VideoEditorViewModel.SOURCE_URI, media.uri.toString())
            putExtra(VideoEditorViewModel.SOURCE_NAME, media.displayName)
            putExtra(VideoEditorViewModel.SOURCE_DATE, media.dateTaken)
        }
    }
}
