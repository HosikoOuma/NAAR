package cum.nkds.naar.data.editor

import androidx.annotation.Keep
import kotlin.math.roundToInt
import kotlin.math.roundToLong

@Keep
data class VideoEdit(
    val startMs: Long = 0L,
    val endMs: Long? = null,
    val quarterTurns: Int = 0,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val speed: Float = 1f,
    val muted: Boolean = false,
    val filter: PhotoFilter = PhotoFilter.Original,
    val crop: PhotoCrop = PhotoCrop(),
) {
    val hasChanges: Boolean get() = this != VideoEdit()

    fun endPosition(durationMs: Long): Long = endMs ?: durationMs

    fun outputDuration(durationMs: Long): Long =
        ((endPosition(durationMs) - startMs) / speed.toDouble()).roundToLong().coerceAtLeast(1L)

    fun normalized(durationMs: Long): VideoEdit {
        require(durationMs > 0L)
        val minimum = minOf(MIN_VIDEO_CLIP_MS, durationMs)
        val start = startMs.coerceIn(0L, durationMs - minimum)
        val end = endPosition(durationMs).coerceIn(start + minimum, durationMs)
        return copy(
            startMs = start,
            endMs = end.takeIf { it < durationMs },
            quarterTurns = ((quarterTurns % 4) + 4) % 4,
            speed = if (speed.isFinite()) speed.coerceIn(.5f, 2f) else 1f,
            crop = crop.takeIf { it.left.isFinite() && it.top.isFinite() && it.right.isFinite() && it.bottom.isFinite() &&
                it.left >= 0f && it.top >= 0f && it.right <= 1f && it.bottom <= 1f && it.width > 0f && it.height > 0f } ?: PhotoCrop(),
        )
    }

    fun trimStart(positionMs: Long, durationMs: Long): VideoEdit = copy(
        startMs = positionMs.coerceIn(0L, endPosition(durationMs) - minOf(MIN_VIDEO_CLIP_MS, durationMs)),
    )

    fun trimEnd(positionMs: Long, durationMs: Long): VideoEdit {
        val end = positionMs.coerceIn(startMs + minOf(MIN_VIDEO_CLIP_MS, durationMs), durationMs)
        return copy(endMs = end.takeIf { it < durationMs })
    }

    // Mirrors use the displayed axes, including after a rotation.
    fun rotated(): VideoEdit = copy(
        quarterTurns = (quarterTurns + 1) % 4,
        flipHorizontal = flipVertical,
        flipVertical = flipHorizontal,
        crop = crop.rotated(),
    )

    fun mirrored(horizontal: Boolean): VideoEdit = copy(
        flipHorizontal = if (horizontal) !flipHorizontal else flipHorizontal,
        flipVertical = if (horizontal) flipVertical else !flipVertical,
        crop = crop.mirrored(horizontal),
    )

    fun outputSize(width: Int, height: Int): PhotoSize {
        val oriented = if (quarterTurns % 2 == 0) PhotoSize(width, height) else PhotoSize(height, width)
        return PhotoSize((oriented.width * crop.width).roundToInt().coerceAtLeast(1),
            (oriented.height * crop.height).roundToInt().coerceAtLeast(1))
    }
}

const val MIN_VIDEO_CLIP_MS = 100L

class VideoEditHistory(initial: VideoEdit = VideoEdit(), private val limit: Int = 40) {
    var current = initial
        private set
    private val past = ArrayDeque<VideoEdit>()
    private val future = ArrayDeque<VideoEdit>()
    val canUndo: Boolean get() = past.isNotEmpty()
    val canRedo: Boolean get() = future.isNotEmpty()

    fun commit(edit: VideoEdit) {
        if (edit == current) return
        past.addLast(current)
        if (past.size > limit) past.removeFirst()
        current = edit
        future.clear()
    }

    fun undo() {
        if (!canUndo) return
        future.addLast(current)
        current = past.removeLast()
    }

    fun redo() {
        if (!canRedo) return
        past.addLast(current)
        current = future.removeLast()
    }
}

/** Android's 4x5 color matrix, converted to a column-major, normalized OpenGL matrix. */
internal fun videoColorMatrix(filter: PhotoFilter): FloatArray {
    val source = photoColorMatrix(PhotoEdit(filter = filter))
    return FloatArray(16) { index ->
        val row = index % 4
        val column = index / 4
        when {
            row == 3 -> if (column == 3) 1f else 0f
            column == 3 -> source[row * 5 + 4] / 255f
            else -> source[row * 5 + column]
        }
    }
}
