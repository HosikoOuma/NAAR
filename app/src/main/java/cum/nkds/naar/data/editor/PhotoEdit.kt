package cum.nkds.naar.data.editor

import androidx.annotation.Keep
import kotlin.math.pow
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

// The current document is cached with Gson. Keep field names and generic stroke types in release builds.
@Keep
data class PhotoPoint(val x: Float, val y: Float)

/** Coordinates are relative to the full, rotated and mirrored image. */
@Keep
data class PhotoCrop(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f,
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top

    fun rotated() = PhotoCrop(1f - bottom, left, 1f - top, right)
    fun mirrored(horizontal: Boolean) = if (horizontal) PhotoCrop(1f - right, top, 1f - left, bottom)
        else PhotoCrop(left, 1f - bottom, right, 1f - top)
}

@Keep
enum class PhotoFilter { Original, Mono, Sepia, Vivid, Warm, Cool, Fade }
enum class PhotoFormat(val mimeType: String, val extension: String) {
    Jpeg("image/jpeg", "jpg"), Png("image/png", "png"),
}

/** Strokes live in source coordinates, so later crops and rotations also transform the ink. */
@Keep
data class PhotoStroke(val points: List<PhotoPoint>, val color: Int, val width: Float)

@Keep
data class PhotoEdit(
    val quarterTurns: Int = 0,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val crop: PhotoCrop = PhotoCrop(),
    val exposure: Float = 0f,
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    val warmth: Float = 0f,
    val filter: PhotoFilter = PhotoFilter.Original,
    val strokes: List<PhotoStroke> = emptyList(),
) {
    val hasChanges: Boolean get() = this != PhotoEdit()

    fun rotated() = copy(
        quarterTurns = (quarterTurns + 1) % 4,
        flipHorizontal = flipVertical,
        flipVertical = flipHorizontal,
        crop = crop.rotated(),
    )

    fun mirrored(horizontal: Boolean) = copy(
        flipHorizontal = if (horizontal) !flipHorizontal else flipHorizontal,
        flipVertical = if (horizontal) flipVertical else !flipVertical,
        crop = crop.mirrored(horizontal),
    )

    fun orientedPoint(point: PhotoPoint): PhotoPoint {
        val rotated = when (quarterTurns) {
            1 -> PhotoPoint(1f - point.y, point.x)
            2 -> PhotoPoint(1f - point.x, 1f - point.y)
            3 -> PhotoPoint(point.y, 1f - point.x)
            else -> point
        }
        return PhotoPoint(
            if (flipHorizontal) 1f - rotated.x else rotated.x,
            if (flipVertical) 1f - rotated.y else rotated.y,
        )
    }

    fun sourcePoint(point: PhotoPoint): PhotoPoint {
        val x = crop.left + point.x.coerceIn(0f, 1f) * crop.width
        val y = crop.top + point.y.coerceIn(0f, 1f) * crop.height
        val unflipped = PhotoPoint(if (flipHorizontal) 1f - x else x, if (flipVertical) 1f - y else y)
        return when (quarterTurns) {
            1 -> PhotoPoint(unflipped.y, 1f - unflipped.x)
            2 -> PhotoPoint(1f - unflipped.x, 1f - unflipped.y)
            3 -> PhotoPoint(1f - unflipped.y, unflipped.x)
            else -> unflipped
        }
    }

    fun outputSize(width: Int, height: Int, scale: Float = 1f): PhotoSize {
        val oriented = if (quarterTurns % 2 == 0) PhotoSize(width, height) else PhotoSize(height, width)
        return PhotoSize(
            (oriented.width * crop.width * scale).roundToInt().coerceAtLeast(1),
            (oriented.height * crop.height * scale).roundToInt().coerceAtLeast(1),
        )
    }
}

data class PhotoSize(val width: Int, val height: Int)

fun fitPhotoSize(width: Int, height: Int, maxPixels: Long, maxEdge: Int = Int.MAX_VALUE): PhotoSize {
    require(width > 0 && height > 0 && maxPixels > 0 && maxEdge > 0)
    val ratio = minOf(1.0, sqrt(maxPixels.toDouble() / width / height), maxEdge.toDouble() / maxOf(width, height))
    var fittedWidth = (width * ratio).toInt().coerceAtLeast(1)
    var fittedHeight = (height * ratio).toInt().coerceAtLeast(1)
    // An extreme panorama can round its short side up to one pixel and exceed the area budget.
    if (fittedWidth.toLong() * fittedHeight > maxPixels) {
        if (fittedWidth > fittedHeight) fittedWidth = (maxPixels / fittedHeight).toInt().coerceAtLeast(1)
        else fittedHeight = (maxPixels / fittedWidth).toInt().coerceAtLeast(1)
    }
    return PhotoSize(fittedWidth, fittedHeight)
}

fun centeredPhotoCrop(width: Int, height: Int, aspectRatio: Float): PhotoCrop {
    require(width > 0 && height > 0 && aspectRatio > 0f && aspectRatio.isFinite())
    val imageRatio = width.toFloat() / height
    val cropWidth = minOf(1f, aspectRatio / imageRatio)
    val cropHeight = minOf(1f, imageRatio / aspectRatio)
    return PhotoCrop((1f - cropWidth) / 2f, (1f - cropHeight) / 2f, (1f + cropWidth) / 2f, (1f + cropHeight) / 2f)
}

enum class PhotoCropHandle { TopLeft, TopRight, BottomLeft, BottomRight, Move }

fun dragPhotoCrop(crop: PhotoCrop, handle: PhotoCropHandle, dx: Float, dy: Float, normalizedAspect: Float? = null): PhotoCrop {
    if (handle == PhotoCropHandle.Move) {
        val x = dx.coerceIn(-crop.left, 1f - crop.right)
        val y = dy.coerceIn(-crop.top, 1f - crop.bottom)
        return PhotoCrop(crop.left + x, crop.top + y, crop.right + x, crop.bottom + y)
    }
    val right = handle == PhotoCropHandle.TopRight || handle == PhotoCropHandle.BottomRight
    val bottom = handle == PhotoCropHandle.BottomLeft || handle == PhotoCropHandle.BottomRight
    val anchorX = if (right) crop.left else crop.right
    val anchorY = if (bottom) crop.top else crop.bottom
    val maxWidth = if (right) 1f - anchorX else anchorX
    val maxHeight = if (bottom) 1f - anchorY else anchorY
    val proposedWidth = crop.width + if (right) dx else -dx
    val proposedHeight = crop.height + if (bottom) dy else -dy
    val width: Float
    val height: Float
    if (normalizedAspect != null) {
        val maximum = minOf(maxWidth, maxHeight * normalizedAspect)
        val minimum = minOf(maximum, maxOf(.02f, .02f * normalizedAspect))
        width = (if (abs(dx) >= abs(dy * normalizedAspect)) proposedWidth else proposedHeight * normalizedAspect)
            .coerceIn(minimum, maximum)
        height = width / normalizedAspect
    } else {
        width = proposedWidth.coerceIn(minOf(.02f, maxWidth), maxWidth)
        height = proposedHeight.coerceIn(minOf(.02f, maxHeight), maxHeight)
    }
    return PhotoCrop(if (right) anchorX else anchorX - width, if (bottom) anchorY else anchorY - height,
        if (right) anchorX + width else anchorX, if (bottom) anchorY + height else anchorY)
}

/** Keeps a single slider or crop gesture as one undo step. Snapshots share immutable stroke lists. */
class PhotoEditHistory(initial: PhotoEdit = PhotoEdit(), private val limit: Int = 40) {
    var current: PhotoEdit = initial
        private set
    private val past = ArrayDeque<PhotoEdit>()
    private val future = ArrayDeque<PhotoEdit>()
    val canUndo: Boolean get() = past.isNotEmpty()
    val canRedo: Boolean get() = future.isNotEmpty()

    fun commit(edit: PhotoEdit) {
        if (edit == current) return
        past.addLast(current)
        if (past.size > limit) past.removeFirst()
        current = edit
        future.clear()
    }

    fun undo(): PhotoEdit {
        if (canUndo) {
            future.addLast(current)
            current = past.removeLast()
        }
        return current
    }

    fun redo(): PhotoEdit {
        if (canRedo) {
            past.addLast(current)
            current = future.removeLast()
        }
        return current
    }
}

private fun identityMatrix() = floatArrayOf(1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)

private fun composeMatrices(after: FloatArray, before: FloatArray): FloatArray = FloatArray(20) { index ->
    val row = index / 5
    val column = index % 5
    var result = if (column == 4) after[row * 5 + 4] else 0f
    for (k in 0..3) result += after[row * 5 + k] * before[k * 5 + column]
    result
}

private fun saturationMatrix(saturation: Float): FloatArray {
    val inverse = 1f - saturation
    val r = 0.2126f * inverse
    val g = 0.7152f * inverse
    val b = 0.0722f * inverse
    return floatArrayOf(r + saturation, g, b, 0f, 0f, r, g + saturation, b, 0f, 0f,
        r, g, b + saturation, 0f, 0f, 0f, 0f, 0f, 1f, 0f)
}

/** Shared by the on-screen GPU preview and the exported bitmap. Offsets use Android's 0..255 scale. */
fun photoColorMatrix(edit: PhotoEdit): FloatArray {
    val filter = when (edit.filter) {
        PhotoFilter.Original -> identityMatrix()
        PhotoFilter.Mono -> saturationMatrix(0f)
        PhotoFilter.Sepia -> floatArrayOf(.393f, .769f, .189f, 0f, 0f, .349f, .686f, .168f, 0f, 0f,
            .272f, .534f, .131f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)
        PhotoFilter.Vivid -> composeMatrices(floatArrayOf(1.12f, 0f, 0f, 0f, -12f, 0f, 1.12f, 0f, 0f, -12f,
            0f, 0f, 1.12f, 0f, -12f, 0f, 0f, 0f, 1f, 0f), saturationMatrix(1.3f))
        PhotoFilter.Warm -> floatArrayOf(1.08f, 0f, 0f, 0f, 6f, 0f, 1.02f, 0f, 0f, 2f,
            0f, 0f, .9f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)
        PhotoFilter.Cool -> floatArrayOf(.94f, 0f, 0f, 0f, 0f, 0f, 1.02f, 0f, 0f, 2f,
            0f, 0f, 1.1f, 0f, 6f, 0f, 0f, 0f, 1f, 0f)
        PhotoFilter.Fade -> floatArrayOf(.82f, 0f, 0f, 0f, 24f, 0f, .82f, 0f, 0f, 24f,
            0f, 0f, .82f, 0f, 24f, 0f, 0f, 0f, 1f, 0f)
    }
    val exposure = 2f.pow(edit.exposure)
    val contrast = 1f + edit.contrast
    val offset = 128f * (1f - contrast) + edit.brightness * 100f
    val warmth = edit.warmth
    val adjustment = floatArrayOf(
        exposure * contrast * (1f + warmth * .15f), 0f, 0f, 0f, offset + warmth * 10f,
        0f, exposure * contrast, 0f, 0f, offset,
        0f, 0f, exposure * contrast * (1f - warmth * .15f), 0f, offset - warmth * 10f,
        0f, 0f, 0f, 1f, 0f,
    )
    return composeMatrices(adjustment, composeMatrices(saturationMatrix(1f + edit.saturation), filter))
}
