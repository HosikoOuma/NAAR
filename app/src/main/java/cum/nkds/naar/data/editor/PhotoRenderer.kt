package cum.nkds.naar.data.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import kotlin.math.min

/** Maps the decoded, EXIF-oriented source directly to the cropped output without intermediate bitmaps. */
fun photoTransform(sourceWidth: Int, sourceHeight: Int, outputWidth: Int, outputHeight: Int, edit: PhotoEdit): Matrix {
    val points = listOf(PhotoPoint(0f, 0f), PhotoPoint(1f, 0f), PhotoPoint(0f, 1f)).map(edit::orientedPoint)
    val destination = points.flatMap { point -> listOf(
        (point.x - edit.crop.left) / edit.crop.width * outputWidth,
        (point.y - edit.crop.top) / edit.crop.height * outputHeight,
    ) }.toFloatArray()
    return Matrix().apply {
        setPolyToPoly(floatArrayOf(0f, 0f, sourceWidth.toFloat(), 0f, 0f, sourceHeight.toFloat()), 0, destination, 0, 3)
    }
}

fun drawEditedPhoto(canvas: Canvas, source: Bitmap, edit: PhotoEdit, width: Int, height: Int) {
    val checkpoint = canvas.save()
    try {
        canvas.clipRect(0, 0, width, height)
        canvas.concat(photoTransform(source.width, source.height, width, height, edit))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(photoColorMatrix(edit))
        }
        canvas.drawBitmap(source, 0f, 0f, paint)
        paint.colorFilter = null
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND
        for (stroke in edit.strokes) {
            paint.color = stroke.color
            paint.strokeWidth = stroke.width * min(source.width, source.height)
            if (stroke.points.size == 1) {
                val point = stroke.points.first()
                canvas.drawPoint(point.x * source.width, point.y * source.height, paint)
            } else {
                val path = Path()
                stroke.points.forEachIndexed { index, point ->
                    val x = point.x * source.width
                    val y = point.y * source.height
                    if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                canvas.drawPath(path, paint)
            }
        }
    } finally {
        canvas.restoreToCount(checkpoint)
    }
}

fun renderEditedPhoto(
    source: Bitmap,
    edit: PhotoEdit,
    format: PhotoFormat,
    size: PhotoSize = edit.outputSize(source.width, source.height),
): Bitmap {
    return Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888).also { bitmap ->
        try {
            val canvas = Canvas(bitmap)
            if (format == PhotoFormat.Jpeg) canvas.drawColor(Color.WHITE)
            drawEditedPhoto(canvas, source, edit, size.width, size.height)
        } catch (error: Throwable) {
            bitmap.recycle()
            throw error
        }
    }
}
