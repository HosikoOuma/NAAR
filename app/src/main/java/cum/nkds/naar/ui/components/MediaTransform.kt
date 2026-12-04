package cum.nkds.naar.ui.components

import kotlin.math.max
import kotlin.math.min

internal data class MediaSize(val width: Float, val height: Float)

internal fun fittedMediaSize(viewport: MediaSize, aspectRatio: Float): MediaSize {
    if (viewport.width <= 0f || viewport.height <= 0f || !aspectRatio.isFinite() || aspectRatio <= 0f) {
        return viewport
    }
    val width = min(viewport.width, viewport.height * aspectRatio)
    return MediaSize(width, width / aspectRatio)
}

internal data class MediaTransform(
    val scale: Float = 1f,
    val x: Float = 0f,
    val y: Float = 0f,
) {
    fun transformed(
        zoom: Float,
        panX: Float,
        panY: Float,
        focusX: Float,
        focusY: Float,
        viewport: MediaSize,
        content: MediaSize,
    ): MediaTransform {
        val nextScale = (scale * zoom).coerceIn(1f, 5f)
        if (nextScale == 1f) return MediaTransform()
        val ratio = nextScale / scale
        val centeredX = focusX - viewport.width / 2f
        val centeredY = focusY - viewport.height / 2f
        val maxX = max(0f, (content.width * nextScale - viewport.width) / 2f)
        val maxY = max(0f, (content.height * nextScale - viewport.height) / 2f)
        return MediaTransform(
            scale = nextScale,
            x = (centeredX - (centeredX - x) * ratio + panX).coerceIn(-maxX, maxX),
            y = (centeredY - (centeredY - y) * ratio + panY).coerceIn(-maxY, maxY),
        )
    }
}
