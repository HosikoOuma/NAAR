package cum.nkds.naar.data.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoEditTest {
    private fun assertPoint(expected: PhotoPoint, actual: PhotoPoint) {
        assertEquals(expected.x, actual.x, .00001f)
        assertEquals(expected.y, actual.y, .00001f)
    }

    @Test fun drawingCoordinatesRoundTripThroughEveryRotationFlipAndCrop() {
        for (turns in 0..3) for (horizontal in listOf(false, true)) for (vertical in listOf(false, true)) {
            val edit = PhotoEdit(quarterTurns = turns, flipHorizontal = horizontal, flipVertical = vertical,
                crop = PhotoCrop(.1f, .2f, .8f, .9f))
            val displayPoint = PhotoPoint(.3f, .7f)
            val oriented = edit.orientedPoint(edit.sourcePoint(displayPoint))
            assertPoint(PhotoPoint(.1f + .7f * .3f, .2f + .7f * .7f), oriented)
        }
    }

    @Test fun clockwiseRotationAfterMirroringRotatesTheVisibleImageAndCropTogether() {
        val point = PhotoPoint(.2f, .4f)
        val edit = PhotoEdit(flipHorizontal = true, crop = PhotoCrop(.1f, .2f, .7f, .8f))
        val before = edit.orientedPoint(point)
        assertPoint(PhotoPoint(1f - before.y, before.x), edit.rotated().orientedPoint(point))
        assertEquals(.6f, edit.rotated().crop.height, .00001f)
        assertEquals(.6f, edit.rotated().crop.width, .00001f)
        val restored = edit.rotated().rotated().rotated().rotated()
        assertPoint(edit.orientedPoint(point), restored.orientedPoint(point))
        assertEquals(edit.crop.left, restored.crop.left, .00001f)
    }

    @Test fun lockedCropKeepsItsRatioAtTheImageBoundaryAndCanMoveWithoutResizing() {
        val initial = centeredPhotoCrop(400, 300, 1f)
        val resized = dragPhotoCrop(initial, PhotoCropHandle.BottomRight, 2f, 2f, .75f)
        assertEquals(.75f, resized.width / resized.height, .00001f)
        assertTrue(resized.right <= 1f && resized.bottom <= 1f)
        val moved = dragPhotoCrop(resized, PhotoCropHandle.Move, -5f, 5f)
        assertEquals(0f, moved.left, .00001f)
        assertEquals(1f, moved.bottom, .00001f)
        assertEquals(resized.width, moved.width, .00001f)
        assertEquals(resized.height, moved.height, .00001f)
    }

    @Test fun freeCropCannotInvertOrLeaveTheImage() {
        val crop = dragPhotoCrop(PhotoCrop(), PhotoCropHandle.TopLeft, 4f, -2f)
        assertEquals(.02f, crop.width, .00001f)
        assertEquals(0f, crop.top, .00001f)
        assertTrue(crop.width > 0f && crop.height > 0f)
    }

    @Test fun outputDimensionsAccountForRotationCropAndExportScale() {
        val edit = PhotoEdit(quarterTurns = 1, crop = PhotoCrop(.25f, .1f, .75f, .9f))
        assertEquals(PhotoSize(750, 1600), edit.outputSize(4000, 3000, .5f))
        assertEquals(PhotoSize(4000, 3000), fitPhotoSize(4000, 3000, 20_000_000L))
        val reduced = fitPhotoSize(12000, 9000, 12_000_000L)
        assertTrue(reduced.width.toLong() * reduced.height <= 12_000_000L)
        assertEquals(4f / 3f, reduced.width.toFloat() / reduced.height, .001f)
        assertEquals(PhotoSize(1600, 1200), fitPhotoSize(12000, 9000, 12_000_000L, 1600))
        assertEquals(PhotoSize(1, 1000), fitPhotoSize(1, 1_000_000, 1000L))
    }

    @Test fun undoRedoAndNewBranchKeepWholeSnapshotsAndBoundTheHistory() {
        val history = PhotoEditHistory(limit = 2)
        val bright = PhotoEdit(brightness = .3f)
        val rotated = bright.rotated()
        history.commit(bright)
        history.commit(bright)
        history.commit(rotated)
        assertEquals(bright, history.undo())
        assertEquals(PhotoEdit(), history.undo())
        assertFalse(history.canUndo)
        assertEquals(bright, history.redo())
        history.commit(bright.copy(filter = PhotoFilter.Mono))
        assertFalse(history.canRedo)
        history.commit(PhotoEdit(saturation = .5f))
        history.undo(); history.undo()
        assertEquals(bright, history.current)
        assertFalse(history.canUndo)
    }

    @Test fun colorAdjustmentsPreserveAlphaAndMonochromeProducesEqualChannels() {
        for (filter in PhotoFilter.entries) {
            val matrix = photoColorMatrix(PhotoEdit(filter = filter, warmth = .7f, exposure = 1f))
            assertEquals(listOf(0f, 0f, 0f, 1f, 0f), matrix.slice(15..19))
        }
        val matrix = photoColorMatrix(PhotoEdit(filter = PhotoFilter.Mono))
        val input = floatArrayOf(70f, 180f, 230f, 120f, 1f)
        val channels = (0..2).map { row -> (0..4).sumOf { column -> (matrix[row * 5 + column] * input[column]).toDouble() } }
        assertEquals(channels[0], channels[1], .0001)
        assertEquals(channels[1], channels[2], .0001)
        assertEquals(2f, photoColorMatrix(PhotoEdit(exposure = 1f))[0], .00001f)
    }
}
