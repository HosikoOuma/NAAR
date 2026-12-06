package cum.nkds.naar.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke

@Composable
internal fun ShuffleGlyph(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val arrows = Path().apply {
            moveTo(size.width * 0.12f, size.height * 0.24f)
            lineTo(size.width * 0.28f, size.height * 0.24f)
            cubicTo(size.width * 0.44f, size.height * 0.24f, size.width * 0.56f, size.height * 0.76f, size.width * 0.72f, size.height * 0.76f)
            lineTo(size.width * 0.88f, size.height * 0.76f)
            moveTo(size.width * 0.72f, size.height * 0.6f)
            lineTo(size.width * 0.88f, size.height * 0.76f)
            lineTo(size.width * 0.72f, size.height * 0.92f)
            moveTo(size.width * 0.12f, size.height * 0.76f)
            lineTo(size.width * 0.28f, size.height * 0.76f)
            cubicTo(size.width * 0.34f, size.height * 0.76f, size.width * 0.39f, size.height * 0.68f, size.width * 0.43f, size.height * 0.6f)
            moveTo(size.width * 0.57f, size.height * 0.4f)
            cubicTo(size.width * 0.61f, size.height * 0.32f, size.width * 0.66f, size.height * 0.24f, size.width * 0.72f, size.height * 0.24f)
            lineTo(size.width * 0.88f, size.height * 0.24f)
            moveTo(size.width * 0.72f, size.height * 0.08f)
            lineTo(size.width * 0.88f, size.height * 0.24f)
            lineTo(size.width * 0.72f, size.height * 0.4f)
        }
        drawPath(arrows, color, style = Stroke(size.minDimension * 0.075f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
internal fun SortGlyph(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        for (index in 0..2) {
            drawLine(
                color = color,
                start = Offset(size.width * 0.14f, size.height * (0.26f + 0.24f * index)),
                end = Offset(size.width * (0.86f - 0.22f * index), size.height * (0.26f + 0.24f * index)),
                strokeWidth = size.minDimension * 0.075f,
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
internal fun ReverseGlyph(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val arrows = Path().apply {
            moveTo(size.width * 0.29f, size.height * 0.82f)
            lineTo(size.width * 0.29f, size.height * 0.18f)
            moveTo(size.width * 0.12f, size.height * 0.35f)
            lineTo(size.width * 0.29f, size.height * 0.18f)
            lineTo(size.width * 0.46f, size.height * 0.35f)
            moveTo(size.width * 0.71f, size.height * 0.18f)
            lineTo(size.width * 0.71f, size.height * 0.82f)
            moveTo(size.width * 0.54f, size.height * 0.65f)
            lineTo(size.width * 0.71f, size.height * 0.82f)
            lineTo(size.width * 0.88f, size.height * 0.65f)
        }
        drawPath(arrows, color, style = Stroke(size.minDimension * 0.075f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
internal fun TagGlyph(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val tag = Path().apply {
            moveTo(size.width * 0.12f, size.height * 0.18f)
            lineTo(size.width * 0.48f, size.height * 0.18f)
            lineTo(size.width * 0.88f, size.height * 0.58f)
            lineTo(size.width * 0.55f, size.height * 0.91f)
            lineTo(size.width * 0.12f, size.height * 0.48f)
            close()
        }
        drawPath(tag, color, style = Stroke(size.minDimension * 0.075f, join = StrokeJoin.Round))
        drawCircle(color, size.minDimension * 0.06f, Offset(size.width * 0.3f, size.height * 0.35f))
    }
}

@Composable
internal fun BackupGlyph(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val box = Path().apply {
            moveTo(size.width * 0.16f, size.height * 0.52f)
            lineTo(size.width * 0.16f, size.height * 0.85f)
            lineTo(size.width * 0.84f, size.height * 0.85f)
            lineTo(size.width * 0.84f, size.height * 0.52f)
            moveTo(size.width * 0.5f, size.height * 0.63f)
            lineTo(size.width * 0.5f, size.height * 0.14f)
            moveTo(size.width * 0.3f, size.height * 0.34f)
            lineTo(size.width * 0.5f, size.height * 0.14f)
            lineTo(size.width * 0.7f, size.height * 0.34f)
        }
        drawPath(box, color, style = Stroke(size.minDimension * 0.075f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
