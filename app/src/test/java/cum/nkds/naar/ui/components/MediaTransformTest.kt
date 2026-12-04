package cum.nkds.naar.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class MediaTransformTest {
    private val viewport = MediaSize(1_000f, 1_000f)

    @Test
    fun pinchKeepsThePointUnderTheFingersStationary() {
        val original = MediaTransform(scale = 2f, x = -100f, y = 80f)
        val focusX = 650f
        val focusY = 400f
        val result = original.transformed(
            zoom = 1.5f, panX = 0f, panY = 0f,
            focusX = focusX, focusY = focusY, viewport = viewport, content = viewport,
        )
        assertEquals(
            (focusX - viewport.width / 2 - original.x) / original.scale,
            (focusX - viewport.width / 2 - result.x) / result.scale,
            0.001f,
        )
        assertEquals(
            (focusY - viewport.height / 2 - original.y) / original.scale,
            (focusY - viewport.height / 2 - result.y) / result.scale,
            0.001f,
        )
    }

    @Test
    fun letterboxedVideoCannotBeDraggedVerticallyUntilItFillsTheViewport() {
        val result = MediaTransform().transformed(
            zoom = 2f, panX = 100f, panY = 900f,
            focusX = 500f, focusY = 500f,
            viewport = viewport, content = fittedMediaSize(viewport, 4f),
        )
        assertEquals(100f, result.x, 0f)
        assertEquals(0f, result.y, 0f)
    }

    @Test
    fun panningStopsAtTheActualImageEdges() {
        val result = MediaTransform().transformed(
            zoom = 3f, panX = 10_000f, panY = -10_000f,
            focusX = 500f, focusY = 500f,
            viewport = viewport, content = fittedMediaSize(viewport, 2f),
        )
        assertEquals(1_000f, result.x, 0f)
        assertEquals(-250f, result.y, 0f)
    }

    @Test
    fun portraitMediaUsesItsNarrowerWidthForPanBounds() {
        val result = MediaTransform().transformed(
            zoom = 3f, panX = -10_000f, panY = 10_000f,
            focusX = 500f, focusY = 500f,
            viewport = viewport, content = fittedMediaSize(viewport, 0.5f),
        )
        assertEquals(-250f, result.x, 0f)
        assertEquals(1_000f, result.y, 0f)
    }

    @Test
    fun zoomingOutToFitResetsTheTranslationAndScale() {
        val result = MediaTransform(scale = 3f, x = 400f, y = -200f).transformed(
            zoom = 0.1f, panX = 50f, panY = -30f,
            focusX = 100f, focusY = 800f, viewport = viewport, content = viewport,
        )
        assertEquals(MediaTransform(), result)
    }

    @Test
    fun excessiveZoomIsLimited() {
        val result = MediaTransform().transformed(
            zoom = 100f, panX = 0f, panY = 0f,
            focusX = 500f, focusY = 500f, viewport = viewport, content = viewport,
        )
        assertEquals(5f, result.scale, 0f)
    }

    @Test
    fun rotatingTheViewportReclampsExistingTranslation() {
        val rotatedViewport = MediaSize(1_600f, 800f)
        val result = MediaTransform(scale = 2f, x = 500f, y = -500f).transformed(
            zoom = 1f, panX = 0f, panY = 0f,
            focusX = 800f, focusY = 400f,
            viewport = rotatedViewport, content = fittedMediaSize(rotatedViewport, 1f),
        )
        assertEquals(0f, result.x, 0f)
        assertEquals(-400f, result.y, 0f)
    }

    @Test
    fun unknownAspectRatioUsesViewportUntilMetadataArrives() {
        assertEquals(viewport, fittedMediaSize(viewport, Float.NaN))
        assertEquals(viewport, fittedMediaSize(viewport, 0f))
    }
}
