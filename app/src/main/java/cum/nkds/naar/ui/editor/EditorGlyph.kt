package cum.nkds.naar.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.rotate

internal enum class EditorGlyph { Trim, Crop, Adjust, Filters, Draw, Undo, Redo, Rotate, FlipHorizontal, FlipVertical, Compare, Reset, Save }

@Composable
internal fun EditorGlyph(glyph: EditorGlyph, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        scale(size.width / 24f, size.height / 24f, pivot = Offset.Zero) {
            val stroke = Stroke(1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
                drawLine(color, Offset(x1, y1), Offset(x2, y2), 1.8f, StrokeCap.Round)
            when (glyph) {
                EditorGlyph.Trim -> {
                    drawCircle(color, 3f, Offset(6f, 6f), style = stroke)
                    drawCircle(color, 3f, Offset(6f, 18f), style = stroke)
                    line(8.2f, 8.2f, 21f, 21f)
                    line(8.2f, 15.8f, 21f, 3f)
                }
                EditorGlyph.Crop -> {
                    val path = Path().apply { moveTo(7f, 3f); lineTo(7f, 17f); lineTo(21f, 17f)
                        moveTo(3f, 7f); lineTo(17f, 7f); lineTo(17f, 21f) }
                    drawPath(path, color, style = stroke)
                }
                EditorGlyph.Adjust -> {
                    for ((y, x) in listOf(6f to 9f, 12f to 16f, 18f to 7f)) {
                        line(3f, y, x - 3f, y); line(x + 3f, y, 21f, y)
                        drawCircle(color, 2.7f, Offset(x, y), style = stroke)
                    }
                }
                EditorGlyph.Filters -> {
                    drawCircle(color, 5.5f, Offset(9f, 9f), style = stroke)
                    drawCircle(color, 5.5f, Offset(16f, 10f), style = stroke)
                    drawCircle(color, 5.5f, Offset(12f, 16f), style = stroke)
                }
                EditorGlyph.Draw -> {
                    val path = Path().apply { moveTo(5f, 15f); lineTo(15f, 5f); quadraticTo(17f, 3f, 19f, 5f)
                        quadraticTo(21f, 7f, 19f, 9f); lineTo(9f, 19f); lineTo(3f, 21f); close()
                        moveTo(13f, 7f); lineTo(17f, 11f) }
                    drawPath(path, color, style = stroke)
                }
                EditorGlyph.Undo, EditorGlyph.Redo -> {
                    scale(if (glyph == EditorGlyph.Redo) -1f else 1f, 1f, pivot = Offset(12f, 12f)) {
                        val path = Path().apply { moveTo(8f, 5f); lineTo(3f, 10f); lineTo(8f, 15f)
                            moveTo(3f, 10f); lineTo(14f, 10f); cubicTo(23f, 10f, 23f, 20f, 13f, 20f) }
                        drawPath(path, color, style = stroke)
                    }
                }
                EditorGlyph.Rotate, EditorGlyph.Reset -> {
                    drawArc(color, -45f, 290f, false, Offset(4f, 4f), Size(16f, 16f), style = stroke)
                    line(3f, 4f, 3f, 10f); line(3f, 10f, 9f, 10f)
                    if (glyph == EditorGlyph.Rotate) drawRect(color, Offset(9f, 9f), Size(6f, 6f), style = stroke)
                }
                EditorGlyph.FlipHorizontal, EditorGlyph.FlipVertical -> {
                    rotate(if (glyph == EditorGlyph.FlipVertical) 90f else 0f, pivot = Offset(12f, 12f)) {
                        line(12f, 3f, 12f, 5f); line(12f, 8f, 12f, 10f)
                        line(12f, 13f, 12f, 15f); line(12f, 18f, 12f, 21f)
                        val path = Path().apply { moveTo(8f, 6f); lineTo(3f, 18f); lineTo(8f, 18f); close()
                            moveTo(16f, 6f); lineTo(21f, 18f); lineTo(16f, 18f); close() }
                        drawPath(path, color, style = stroke)
                    }
                }
                EditorGlyph.Compare -> {
                    drawRect(color, Offset(4f, 5f), Size(16f, 14f), style = stroke)
                    line(12f, 2f, 12f, 22f)
                    drawRect(color.copy(alpha = .6f), Offset(4f, 5f), Size(8f, 14f))
                }
                EditorGlyph.Save -> {
                    val path = Path().apply {
                        moveTo(3f, 3f); lineTo(17f, 3f); lineTo(21f, 7f)
                        lineTo(21f, 21f); lineTo(3f, 21f); close()
                        moveTo(7f, 3f); lineTo(7f, 9f); lineTo(15f, 9f); lineTo(15f, 3f)
                        moveTo(7f, 21f); lineTo(7f, 14f); lineTo(17f, 14f); lineTo(17f, 21f)
                    }
                    drawPath(path, color, style = stroke)
                }
            }
        }
    }
}
