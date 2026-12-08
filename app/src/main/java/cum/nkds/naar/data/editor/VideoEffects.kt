package cum.nkds.naar.data.editor

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.SpeedParameters
import androidx.media3.common.audio.SpeedProvider
import androidx.media3.common.util.ExperimentalApi
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.RgbMatrix
import androidx.media3.effect.Crop
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects

/** Use the same geometry and color effects for playback and export. */
@androidx.annotation.OptIn(UnstableApi::class)
internal fun videoEffects(edit: VideoEdit): List<Effect> = buildList {
    if (edit.quarterTurns != 0) add(ScaleAndRotateTransformation.Builder()
        .setRotationDegrees(-90f * edit.quarterTurns).build())
    if (edit.flipHorizontal || edit.flipVertical) add(ScaleAndRotateTransformation.Builder()
        .setScale(if (edit.flipHorizontal) -1f else 1f, if (edit.flipVertical) -1f else 1f).build())
    if (edit.crop != PhotoCrop()) add(Crop(
        edit.crop.left * 2f - 1f, edit.crop.right * 2f - 1f,
        1f - edit.crop.bottom * 2f, 1f - edit.crop.top * 2f,
    ))
    if (edit.filter != PhotoFilter.Original) {
        val matrix = videoColorMatrix(edit.filter)
        add(object : RgbMatrix {
            override fun getMatrix(presentationTimeUs: Long, useHdr: Boolean): FloatArray = matrix
        })
    }
}

@androidx.annotation.OptIn(UnstableApi::class, ExperimentalApi::class)
internal fun videoComposition(uri: Uri, edit: VideoEdit, durationMs: Long, hasAudio: Boolean): Composition {
    val normalized = edit.normalized(durationMs)
    val media = MediaItem.Builder().setUri(uri).setClippingConfiguration(
        MediaItem.ClippingConfiguration.Builder().setStartPositionMs(normalized.startMs)
            .setEndPositionMs(normalized.endMs ?: C.TIME_END_OF_SOURCE).build(),
    ).build()
    val speed = object : SpeedProvider {
        override fun getSpeed(timeUs: Long): Float = normalized.speed
        override fun getNextSpeedChangeTimeUs(timeUs: Long): Long = C.TIME_UNSET
    }
    val item = EditedMediaItem.Builder(media)
        .setRemoveAudio(normalized.muted)
        .apply { if (normalized.speed != 1f) setSpeed(SpeedParameters(speed, /* shouldMaintainPitch = */ true)) }
        .setEffects(Effects(emptyList(), videoEffects(normalized)))
        .build()
    val tracks = if (hasAudio && !normalized.muted) setOf(C.TRACK_TYPE_VIDEO, C.TRACK_TYPE_AUDIO)
        else setOf(C.TRACK_TYPE_VIDEO)
    return Composition.Builder(EditedMediaItemSequence.Builder(tracks).addItem(item).build())
        .setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL).build()
}
