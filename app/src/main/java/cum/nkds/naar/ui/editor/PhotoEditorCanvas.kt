package cum.nkds.naar.ui.editor

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import cum.nkds.naar.R
import cum.nkds.naar.data.editor.PhotoCrop
import cum.nkds.naar.data.editor.PhotoCropHandle
import cum.nkds.naar.data.editor.PhotoEdit
import cum.nkds.naar.data.editor.PhotoPoint
import cum.nkds.naar.data.editor.PhotoStroke
import cum.nkds.naar.data.editor.dragPhotoCrop
import cum.nkds.naar.data.editor.drawEditedPhoto
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
internal fun PhotoEditorCanvas(
    bitmap: Bitmap,
    edit: PhotoEdit,
    tool: EditorTool,
    compare: Boolean,
    cropAspect: Float?,
    brushColor: Int,
    brushWidth: Float,
    enabled: Boolean,
    onPreview: (PhotoEdit) -> Unit,
    onCommit: (PhotoEdit) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var liveStroke by remember { mutableStateOf<PhotoStroke?>(null) }
    val currentEdit by rememberUpdatedState(edit)
    val preview by rememberUpdatedState(onPreview)
    val commit by rememberUpdatedState(onCommit)
    val cancel by rememberUpdatedState(onCancel)
    val hitRadius = with(LocalDensity.current) { 36.dp.toPx() }
    val label = stringResource(if (tool == EditorTool.Crop) R.string.editor_crop_gesture else R.string.editor_preview)
    val fullImage = tool == EditorTool.Crop
    val bounds = photoBounds(canvasSize, bitmap, if (compare) PhotoEdit() else edit, fullImage && !compare)
    val currentBounds by rememberUpdatedState(bounds)

    val gestures = if (!enabled || compare) Modifier else when (tool) {
        EditorTool.Crop -> Modifier.pointerInput(bitmap, canvasSize, cropAspect) {
            var gestureEdit = currentEdit
            var crop = gestureEdit.crop
            var handle = PhotoCropHandle.Move
            var active = false
            detectDragGestures(
                onDragStart = { point ->
                    val image = currentBounds
                    active = image.contains(point)
                    if (active) {
                        gestureEdit = currentEdit
                        crop = gestureEdit.crop
                        val selected = cropRect(image, crop)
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
                        val image = currentBounds
                        val ratio = cropAspect?.let { it / (image.width / image.height) }
                        crop = dragPhotoCrop(crop, handle, amount.x / image.width, amount.y / image.height, ratio)
                        preview(gestureEdit.copy(crop = crop))
                    }
                },
                onDragEnd = { if (active) commit(gestureEdit.copy(crop = crop)); active = false },
                onDragCancel = { if (active) cancel(); active = false },
            )
        }
        EditorTool.Draw -> Modifier
            .pointerInput(bitmap, canvasSize, brushColor, brushWidth) {
                detectTapGestures { point ->
                    val image = currentBounds
                    if (image.contains(point)) {
                        val base = currentEdit
                        val stroke = PhotoStroke(listOf(base.sourcePoint(normalizedPoint(point, image))), brushColor,
                            sourceBrushWidth(base, bitmap, brushWidth))
                        commit(base.copy(strokes = base.strokes + stroke))
                    }
                }
            }
            .pointerInput(bitmap, canvasSize, brushColor, brushWidth) {
                var base = currentEdit
                var points = emptyList<PhotoPoint>()
                var active = false
                detectDragGestures(
                    onDragStart = { point ->
                        active = currentBounds.contains(point)
                        if (active) {
                            base = currentEdit
                            points = listOf(base.sourcePoint(normalizedPoint(point, currentBounds)))
                            liveStroke = PhotoStroke(points, brushColor, sourceBrushWidth(base, bitmap, brushWidth))
                        }
                    },
                    onDrag = { change, _ ->
                        if (active) {
                            change.consume()
                            val point = base.sourcePoint(normalizedPoint(change.position, currentBounds))
                            // Bound the path's size while retaining both the beginning and the latest point.
                            if (points.size >= 2048) points = points.filterIndexed { index, _ -> index % 2 == 0 }
                            points = points + point
                            liveStroke = liveStroke?.copy(points = points)
                        }
                    },
                    onDragEnd = {
                        liveStroke?.let { commit(base.copy(strokes = base.strokes + it)) }
                        liveStroke = null
                        active = false
                    },
                    onDragCancel = { liveStroke = null; active = false },
                )
            }
        else -> Modifier
    }

    Canvas(modifier.onSizeChanged { canvasSize = it }.then(gestures).testTag("photo_editor_canvas").semantics {
        contentDescription = label
    }) {
        if (bounds.width < 1f || bounds.height < 1f) return@Canvas
        val display = if (compare) PhotoEdit() else (if (fullImage) edit.copy(crop = PhotoCrop()) else edit)
            .let { liveStroke?.let { ink -> it.copy(strokes = it.strokes + ink) } ?: it }
        val native = drawContext.canvas.nativeCanvas
        val checkpoint = native.save()
        try {
            native.translate(bounds.left, bounds.top)
            drawEditedPhoto(native, bitmap, display, bounds.width.roundToInt(), bounds.height.roundToInt())
        } finally {
            native.restoreToCount(checkpoint)
        }
        if (fullImage && !compare) {
            val selected = cropRect(bounds, edit.crop)
            val shade = Color.Black.copy(alpha = .62f)
            drawRect(shade, bounds.topLeft, Size(bounds.width, selected.top - bounds.top))
            drawRect(shade, Offset(bounds.left, selected.bottom), Size(bounds.width, bounds.bottom - selected.bottom))
            drawRect(shade, Offset(bounds.left, selected.top), Size(selected.left - bounds.left, selected.height))
            drawRect(shade, Offset(selected.right, selected.top), Size(bounds.right - selected.right, selected.height))
            drawRect(Color.White, selected.topLeft, selected.size, style = Stroke(1.dp.toPx()))
            for (index in 1..2) {
                val x = selected.left + selected.width * index / 3f
                val y = selected.top + selected.height * index / 3f
                drawLine(Color.White.copy(alpha = .45f), Offset(x, selected.top), Offset(x, selected.bottom), 1.dp.toPx())
                drawLine(Color.White.copy(alpha = .45f), Offset(selected.left, y), Offset(selected.right, y), 1.dp.toPx())
            }
            val length = min(20.dp.toPx(), min(selected.width, selected.height) / 3f)
            for ((corner, direction) in listOf(
                selected.topLeft to Offset(1f, 1f), selected.topRight to Offset(-1f, 1f),
                selected.bottomLeft to Offset(1f, -1f), selected.bottomRight to Offset(-1f, -1f),
            )) {
                drawLine(Color.White, corner, corner + Offset(length * direction.x, 0f), 3.dp.toPx(), StrokeCap.Round)
                drawLine(Color.White, corner, corner + Offset(0f, length * direction.y), 3.dp.toPx(), StrokeCap.Round)
            }
        }
    }
}

private fun normalizedPoint(point: Offset, bounds: Rect) = PhotoPoint(
    ((point.x - bounds.left) / bounds.width).coerceIn(0f, 1f),
    ((point.y - bounds.top) / bounds.height).coerceIn(0f, 1f),
)

private fun sourceBrushWidth(edit: PhotoEdit, bitmap: Bitmap, width: Float): Float {
    val output = edit.outputSize(bitmap.width, bitmap.height)
    return width * min(output.width, output.height) / min(bitmap.width, bitmap.height)
}

private fun photoBounds(size: IntSize, bitmap: Bitmap, edit: PhotoEdit, full: Boolean): Rect {
    val dimensions = (if (full) edit.copy(crop = PhotoCrop()) else edit).outputSize(bitmap.width, bitmap.height)
    val scale = min(size.width.toFloat() / dimensions.width, size.height.toFloat() / dimensions.height)
    val width = dimensions.width * scale
    val height = dimensions.height * scale
    return Rect((size.width - width) / 2f, (size.height - height) / 2f, (size.width + width) / 2f, (size.height + height) / 2f)
}

private fun cropRect(bounds: Rect, crop: PhotoCrop) = Rect(
    bounds.left + crop.left * bounds.width, bounds.top + crop.top * bounds.height,
    bounds.left + crop.right * bounds.width, bounds.top + crop.bottom * bounds.height,
)
