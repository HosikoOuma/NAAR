package cum.nkds.naar

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import cum.nkds.naar.data.ExternalMediaRepository
import cum.nkds.naar.data.ExternalMediaRequest
import cum.nkds.naar.data.ExternalMediaResult
import cum.nkds.naar.data.externalMediaRequest
import cum.nkds.naar.ui.screens.ViewerScreen
import cum.nkds.naar.ui.theme.NaarTheme

/** Keeps the caller's URI grants and Back stack independent of the main gallery. */
class ExternalMediaActivity : AppCompatActivity() {
    private var request by mutableStateOf(ExternalMediaRequest())
    private var requestNumber by mutableLongStateOf(0L)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        request = if (savedInstanceState == null) externalMediaRequest(intent) else ExternalMediaRequest(
            uris = savedInstanceState.getStringArrayList(STATE_URIS).orEmpty().map(Uri::parse),
            mimeType = savedInstanceState.getString(STATE_MIME_TYPE),
        )
        requestNumber = savedInstanceState?.getLong(STATE_REQUEST_NUMBER) ?: 0L
        val repository = ExternalMediaRepository(applicationContext)
        setContent {
            NaarTheme(darkTheme = true) {
                key(requestNumber) {
                    val result by produceState<ExternalMediaResult?>(null, request) {
                        value = repository.read(request)
                    }
                    LaunchedEffect(result) {
                        val loaded = result ?: return@LaunchedEffect
                        if (loaded.media.isNotEmpty() && loaded.skippedCount > 0) {
                            Toast.makeText(this@ExternalMediaActivity, R.string.external_media_skipped, Toast.LENGTH_LONG).show()
                        }
                    }
                    ViewerScreen(
                        media = result?.media.orEmpty(),
                        isLoading = result == null,
                        mediaIndex = 0,
                        onBack = ::finish,
                        allowMediaManagement = false,
                        unavailableMessage = stringResource(R.string.external_media_error),
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        requestNumber++
        request = externalMediaRequest(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putStringArrayList(STATE_URIS, ArrayList(request.uris.map(Uri::toString)))
        outState.putString(STATE_MIME_TYPE, request.mimeType)
        outState.putLong(STATE_REQUEST_NUMBER, requestNumber)
        super.onSaveInstanceState(outState)
    }

    private companion object {
        const val STATE_URIS = "external_media_uris"
        const val STATE_MIME_TYPE = "external_media_mime_type"
        const val STATE_REQUEST_NUMBER = "external_media_request_number"
    }
}
