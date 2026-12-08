package cum.nkds.naar.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import cum.nkds.naar.R
import cum.nkds.naar.data.editor.PhotoCrop
import cum.nkds.naar.data.editor.PhotoCropHandle
import cum.nkds.naar.data.editor.VideoEdit
import cum.nkds.naar.data.editor.dragPhotoCrop

/** The canvas occupies exactly the full, oriented video frame, excluding any letterboxing. */
@Composable
internal fun VideoCropOverlay(
    edit: VideoEdit,
    aspect: Float?,
    enabled: Boolean,
    onPreview: (VideoEdit) -> Unit,
    onCommit: (VideoEdit) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentEdit by rememberUpdatedState(edit)
    val preview by rememberUpdatedState(onPreview)
    val commit by rememberUpdatedState(onCommit)
    val cancel by rememberUpdatedState(onCancel)
    val hitRadius = with(LocalDensity.current) { 32.dp.toPx() }
    val description = stringResource(R.string.video_editor_crop_gesture)
    val gestures = if (!enabled) Modifier else Modifier.pointerInput(aspect, hitRadius) {
        var base = currentEdit
        var crop = base.crop
        var handle = PhotoCropHandle.Move
        var active = false
        detectDragGestures(
            onDragStart = { point ->
                active = size.width > 0 && size.height > 0
                if (active) {
                    base = currentEdit
                    crop = base.crop
                    val selected = videoCropRect(size.width.toFloat(), size.height.toFloat(), crop)
                    val corners = listOf(
                        selected.topLeft to PhotoCropHandle.TopLeft, selected.topRight to PhotoCropHandle.TopRight,
                        selected.bottomLeft to PhotoCropHandle.BottomLeft, selected.bottomRight to PhotoCropHandle.BottomRight,
                    )
                    val closest = corners.minBy { (it.first - point).getDistance() }
                    handle = if ((closest.first - point).getDistance() <= hitRadius || !selected.contains(point)) closest.second
                        else PhotoCropHandle.Move
                }
            },
            onDrag = { change, amount ->
                if (active) {
                    change.consume()
                    val normalizedAspect = aspect?.let { it * size.height / size.width }
                    crop = dragPhotoCrop(crop, handle, amount.x / size.width, amount.y / size.height, normalizedAspect)
                    preview(base.copy(crop = crop))
                }
            },
            onDragEnd = { if (active) commit(base.copy(crop = crop)); active = false },
            onDragCancel = { if (active) cancel(); active = false },
        )
    }
    Canvas(modifier.then(gestures).testTag("video_editor_crop_frame").semantics { contentDescription = description }) {
        if (size.width < 1f || size.height < 1f) return@Canvas
        val selected = videoCropRect(size.width, size.height, edit.crop)
        val shade = Color.Black.copy(alpha = .62f)
        drawRect(shade, Offset.Zero, Size(size.width, selected.top))
        drawRect(shade, Offset(0f, selected.bottom), Size(size.width, size.height - selected.bottom))
        drawRect(shade, Offset(0f, selected.top), Size(selected.left, selected.height))
        drawRect(shade, Offset(selected.right, selected.top), Size(size.width - selected.right, selected.height))
        drawRect(Color.White, selected.topLeft, selected.size, style = Stroke(1.dp.toPx()))
        for (index in 1..2) {
            val x = selected.left + selected.width * index / 3f
            val y = selected.top + selected.height * index / 3f
            drawLine(Color.White.copy(alpha = .45f), Offset(x, selected.top), Offset(x, selected.bottom), 1.dp.toPx())
            drawLine(Color.White.copy(alpha = .45f), Offset(selected.left, y), Offset(selected.right, y), 1.dp.toPx())
        }
        val length = minOf(20.dp.toPx(), selected.width / 3f, selected.height / 3f)
        for ((corner, direction) in listOf(
            selected.topLeft to Offset(1f, 1f), selected.topRight to Offset(-1f, 1f),
            selected.bottomLeft to Offset(1f, -1f), selected.bottomRight to Offset(-1f, -1f),
        )) {
            drawLine(Color.White, corner, corner + Offset(length * direction.x, 0f), 3.dp.toPx(), StrokeCap.Round)
            drawLine(Color.White, corner, corner + Offset(0f, length * direction.y), 3.dp.toPx(), StrokeCap.Round)
        }
    }
}

private fun videoCropRect(width: Float, height: Float, crop: PhotoCrop) =
    Rect(width * crop.left, height * crop.top, width * crop.right, height * crop.bottom)
