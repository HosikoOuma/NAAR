package cum.nkds.naar.ui.components

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import cum.nkds.naar.ui.glass.LiquidButton as FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import cum.nkds.naar.ui.glass.LiquidTextButton as TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cum.nkds.naar.R
import cum.nkds.naar.PhotoEditorActivity
import cum.nkds.naar.VideoEditorActivity
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.data.ImageDisplayInfo
import cum.nkds.naar.data.MediaDetails
import cum.nkds.naar.data.MediaDetailsRepository
import cum.nkds.naar.data.MediaDynamicRange
import cum.nkds.naar.data.setPhotoAsWallpaper
import cum.nkds.naar.ui.glass.LiquidModalBottomSheet
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaDetailsSheet(media: GalleryMedia, imageInfo: ImageDisplayInfo? = null, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    val scope = rememberCoroutineScope()
    val dismiss: () -> Unit = {
        scope.launch {
            sheetState.hide()
            onDismiss()
        }
    }
    val repository = remember(context) { MediaDetailsRepository(context) }
    val loaded by produceState<MediaDetails?>(null, media) { value = repository.read(media) }
    val details = loaded ?: MediaDetails.from(media)
    val unknown = stringResource(R.string.media_info_unknown)
    val locale = LocalConfiguration.current.locales[0]
    val numbers = remember(locale) { NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 2 } }
    val dates = remember(locale) { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.MEDIUM, locale) }
    val location = media.relativePath?.let { "${it.trimEnd('/')}/${media.displayName}" }
        ?: media.uri.takeIf { it.scheme == "file" }?.path
        ?: media.uri.toString()

    LiquidModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(Modifier.fillMaxHeight(0.85f).testTag("media_details_sheet")) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    stringResource(R.string.media_information),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                )
                TextButton(onClick = dismiss) { Text(stringResource(R.string.done)) }
            }
            if (!media.isVideo && !media.isTrashed) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    FilledTonalButton(
                        onClick = { if (setPhotoAsWallpaper(context, media)) dismiss() },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(stringResource(R.string.set_as_wallpaper))
                    }
                    BrowseIconButton(
                        description = stringResource(R.string.editor_edit_photo),
                        onClick = {
                            context.startActivity(PhotoEditorActivity.intent(context, media))
                            dismiss()
                        },
                    ) { tint ->
                        Icon(Icons.Rounded.Edit, contentDescription = null, tint = tint)
                    }
                }
            }
            if (media.isVideo && !media.isTrashed) {
                FilledTonalButton(
                    onClick = {
                        context.startActivity(VideoEditorActivity.intent(context, media))
                        dismiss()
                    },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null)
                    Text(stringResource(R.string.video_editor_edit), Modifier.padding(start = 8.dp))
                }
            }
            SelectionContainer(modifier = Modifier.weight(1f)) {
                Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Detail(stringResource(R.string.media_info_name), media.displayName)
                    Detail(stringResource(R.string.media_info_type), media.mimeType)
                    Detail(stringResource(R.string.media_info_size), details.sizeBytes?.let { Formatter.formatFileSize(context, it) } ?: unknown)
                    Detail(
                        stringResource(R.string.media_info_resolution),
                        if (details.width > 0 && details.height > 0) stringResource(R.string.media_info_pixels, details.width, details.height) else unknown,
                    )
                    Detail(stringResource(R.string.media_info_date), media.dateTaken.takeIf { it > 0 }?.let { dates.format(Date(it)) } ?: unknown)
                    details.dateAdded?.let { Detail(stringResource(R.string.media_info_added), dates.format(Date(it))) }
                    details.dateModified?.let { Detail(stringResource(R.string.media_info_modified), dates.format(Date(it))) }
                    Detail(stringResource(R.string.media_info_location), location)
                    media.volumeName?.let { volume ->
                        Detail(stringResource(R.string.media_info_storage), if (volume == "external_primary") stringResource(R.string.media_info_internal_storage) else volume)
                    }
                    details.durationMs?.let { Detail(stringResource(R.string.media_info_duration), formatMediaDuration(it)) }
                    (imageInfo?.dynamicRange ?: details.dynamicRange)?.let { range ->
                        Detail(stringResource(R.string.media_info_dynamic_range), stringResource(when (range) {
                            MediaDynamicRange.Sdr -> R.string.media_info_sdr
                            MediaDynamicRange.UltraHdr -> R.string.media_info_ultra_hdr
                            MediaDynamicRange.Hlg -> R.string.media_info_hlg
                            MediaDynamicRange.Pq -> R.string.media_info_pq
                        }))
                    }
                    (imageInfo?.colorSpace ?: details.colorSpace)?.let { Detail(stringResource(R.string.media_info_color_space), it) }
                    details.camera?.let { Detail(stringResource(R.string.media_info_camera), it) }
                    details.lens?.let { Detail(stringResource(R.string.media_info_lens), it) }
                    details.aperture?.let { Detail(stringResource(R.string.media_info_aperture), "ƒ/${numbers.format(it)}") }
                    details.exposureSeconds?.let { seconds ->
                        val value = if (seconds < 1) "1/${numbers.format(1 / seconds)}" else numbers.format(seconds)
                        Detail(stringResource(R.string.media_info_exposure), stringResource(R.string.media_info_seconds, value))
                    }
                    details.iso?.let { Detail(stringResource(R.string.media_info_iso), numbers.format(it)) }
                    details.focalLengthMm?.let { Detail(stringResource(R.string.media_info_focal_length), stringResource(R.string.media_info_millimeters, numbers.format(it))) }
                    details.rotationDegrees?.takeIf { it != 0 }?.let { Detail(stringResource(R.string.media_info_rotation), "$it°") }
                    details.frameRate?.let { Detail(stringResource(R.string.media_info_frame_rate), stringResource(R.string.media_info_fps, numbers.format(it))) }
                    details.bitrate?.let { Detail(stringResource(R.string.media_info_bitrate), stringResource(R.string.media_info_mbps, numbers.format(it / 1_000_000.0))) }
                    if (loaded == null) {
                        CircularProgressIndicator()
                        Text(stringResource(R.string.media_info_loading))
                    } else if (details.unavailable) {
                        Text(stringResource(R.string.media_info_unavailable), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun Detail(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}
