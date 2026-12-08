package cum.nkds.naar.data.editor

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoEditTest {
    @Test fun trimHandlesStayInsideTheSourceAndKeepAtLeastOneHundredMilliseconds() {
        val edit = VideoEdit(startMs = 500L, endMs = 1500L)
        assertEquals(1400L, edit.trimStart(1900L, 2000L).startMs)
        assertEquals(0L, edit.trimStart(-500L, 2000L).startMs)
        assertEquals(600L, edit.trimEnd(100L, 2000L).endMs)
        assertEquals(null, edit.trimEnd(9000L, 2000L).endMs)
        assertEquals(VideoEdit(), VideoEdit().trimStart(100L, 50L).trimEnd(0L, 50L))
    }

    @Test fun normalizationRestoresSafeValuesAndCanonicalizesTheFullSourceRange() {
        assertEquals(VideoEdit(), VideoEdit(startMs = -1L, endMs = 2000L, quarterTurns = 4, speed = Float.NaN).normalized(2000L))
        val normalized = VideoEdit(startMs = Long.MAX_VALUE, endMs = -10L, quarterTurns = -1, speed = 99f).normalized(2000L)
        assertEquals(1900L, normalized.startMs)
        assertEquals(null, normalized.endMs)
        assertEquals(3, normalized.quarterTurns)
        assertEquals(2f, normalized.speed)
    }

    @Test fun durationIncludesBothTrimmingAndSpeed() {
        val edit = VideoEdit(startMs = 350L, endMs = 1650L, speed = 2f)
        assertEquals(650L, edit.outputDuration(2000L))
        assertEquals(2600L, edit.copy(speed = .5f).outputDuration(2000L))
        assertEquals(1650L, edit.copy(endMs = null, speed = 1f).outputDuration(2000L))
    }

    @Test fun rotationKeepsMirrorsInDisplayCoordinatesAndSwapsDimensions() {
        val initial = VideoEdit(flipHorizontal = true)
        val rotated = initial.rotated()
        assertEquals(PhotoSize(240, 320), rotated.outputSize(320, 240))
        assertFalse(rotated.flipHorizontal)
        assertTrue(rotated.flipVertical)
        assertEquals(initial, rotated.rotated().rotated().rotated())
    }

    @Test fun croppingChangesOutputDimensionsAndRotationPreservesTheSelectedContent() {
        val edit = VideoEdit(crop = PhotoCrop(.125f, .25f, .875f, .75f))
        assertTrue(edit.hasChanges)
        assertEquals(PhotoSize(240, 120), edit.outputSize(320, 240))
        val rotated = edit.rotated()
        assertEquals(PhotoCrop(.25f, .125f, .75f, .875f), rotated.crop)
        assertEquals(PhotoSize(120, 240), rotated.outputSize(320, 240))
        assertEquals(edit, rotated.rotated().rotated().rotated())
    }

    @Test fun mirroringMovesTheCropToTheCorrespondingPartOfTheDisplayedFrame() {
        val edit = VideoEdit(crop = PhotoCrop(.125f, .25f, .5f, .875f))
        assertEquals(PhotoCrop(.5f, .25f, .875f, .875f), edit.mirrored(true).crop)
        assertEquals(PhotoCrop(.125f, .125f, .5f, .75f), edit.mirrored(false).crop)
        assertEquals(edit, edit.mirrored(true).mirrored(true))
        assertEquals(edit, edit.mirrored(false).mirrored(false))
        assertEquals(edit.outputSize(320, 240), edit.mirrored(true).outputSize(320, 240))
    }

    @Test fun restorationRejectsInvalidCropRectanglesAndKeepsAValidCrop() {
        for (crop in listOf(PhotoCrop(left = Float.NaN), PhotoCrop(right = Float.POSITIVE_INFINITY),
            PhotoCrop(left = -.1f), PhotoCrop(bottom = 1.1f), PhotoCrop(left = .8f, right = .4f), PhotoCrop(top = 1f))) {
            assertEquals(PhotoCrop(), VideoEdit(crop = crop).normalized(2000L).crop)
        }
        val crop = PhotoCrop(.1f, .2f, .7f, .9f)
        assertEquals(crop, VideoEdit(crop = crop).normalized(2000L).crop)
    }

    @Test fun oneCropGestureIsOneUndoStepAndResetCanBeUndone() {
        val history = VideoEditHistory()
        val square = VideoEdit(crop = centeredPhotoCrop(320, 240, 1f))
        val moved = square.copy(crop = dragPhotoCrop(square.crop, PhotoCropHandle.Move, .1f, 0f))
        history.commit(square)
        history.commit(moved)
        history.undo()
        assertEquals(square, history.current)
        history.redo()
        assertEquals(moved, history.current)
        history.commit(VideoEdit())
        history.undo()
        assertEquals(moved, history.current)
    }

    @Test fun gesturesAreSingleUndoStepsAndANewEditDropsTheRedoBranch() {
        val history = VideoEditHistory()
        val trimmed = VideoEdit(startMs = 500L)
        history.commit(trimmed)
        history.commit(trimmed)
        history.commit(trimmed.copy(muted = true))
        history.undo()
        assertEquals(trimmed, history.current)
        history.undo()
        assertEquals(VideoEdit(), history.current)
        assertFalse(history.canUndo)
        history.redo()
        assertEquals(trimmed, history.current)
        history.commit(trimmed.copy(speed = 2f))
        assertFalse(history.canRedo)
    }

    @Test fun historyDiscardsOnlyTheOldestEditsWhenItReachesItsLimit() {
        val history = VideoEditHistory(limit = 2)
        history.commit(VideoEdit(startMs = 100L))
        history.commit(VideoEdit(startMs = 200L))
        history.commit(VideoEdit(startMs = 300L))
        repeat(4) { history.undo() }
        assertEquals(100L, history.current.startMs)
    }

    @Test fun colorMatrixUsesColumnMajorCoordinatesAndNormalizedOffsets() {
        assertArrayEquals(floatArrayOf(1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f,
            0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f), videoColorMatrix(PhotoFilter.Original), .0001f)
        val mono = videoColorMatrix(PhotoFilter.Mono)
        for (column in 0..2) {
            assertEquals(mono[column * 4], mono[column * 4 + 1], .0001f)
            assertEquals(mono[column * 4], mono[column * 4 + 2], .0001f)
        }
        val fade = videoColorMatrix(PhotoFilter.Fade)
        assertEquals(24f / 255f, fade[12], .0001f)
        assertEquals(1f, fade[15], .0001f)
    }
}
