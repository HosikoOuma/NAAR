package cum.nkds.naar.ui.components

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import cum.nkds.naar.ui.glass.LiquidAlertDialog as AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import cum.nkds.naar.ui.glass.LiquidButton as FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import cum.nkds.naar.ui.glass.LiquidTextButton as TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cum.nkds.naar.R
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.data.ImageDisplayInfo
import cum.nkds.naar.data.MediaDetails
import cum.nkds.naar.data.MediaDetailsRepository
import cum.nkds.naar.data.MediaDynamicRange
import cum.nkds.naar.data.setPhotoAsWallpaper
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date

@Composable
fun MediaDetailsDialog(media: GalleryMedia, imageInfo: ImageDisplayInfo? = null, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val repository = remember(context) { MediaDetailsRepository(context) }
    val loaded by produceState<MediaDetails?>(null, media) { value = repository.read(media) }
    val details = loaded ?: MediaDetails.from(media)
    val unknown = stringResource(R.string.media_info_unknown)
    val numbers = remember { NumberFormat.getNumberInstance().apply { maximumFractionDigits = 2 } }
    val dates = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.MEDIUM) }
    val location = media.relativePath?.let { "${it.trimEnd('/')}/${media.displayName}" }
        ?: media.uri.takeIf { it.scheme == "file" }?.path
        ?: media.uri.toString()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(stringResource(R.string.media_information))
                if (!media.isVideo && !media.isTrashed) {
                    FilledTonalButton(
                        onClick = { if (setPhotoAsWallpaper(context, media)) onDismiss() },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.set_as_wallpaper))
                    }
                }
            }
        },
        text = {
            SelectionContainer {
                Column(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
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
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.done)) } },
    )
}

@Composable
private fun Detail(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}
