package cum.nkds.naar.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke

@androidx.compose.runtime.Composable
fun GalleryGlyph(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val strokeWidth = size.minDimension * 0.075f
        drawRoundRect(
            color = color,
            topLeft = Offset(size.width * 0.1f, size.height * 0.1f),
            size = Size(size.width * 0.8f, size.height * 0.8f),
            cornerRadius = CornerRadius(size.minDimension * 0.12f),
            style = Stroke(width = strokeWidth),
        )
        drawCircle(
            color = color,
            radius = size.minDimension * 0.085f,
            center = Offset(size.width * 0.36f, size.height * 0.36f),
        )
        val landscape = Path().apply {
            moveTo(size.width * 0.19f, size.height * 0.76f)
            lineTo(size.width * 0.45f, size.height * 0.48f)
            lineTo(size.width * 0.59f, size.height * 0.62f)
            lineTo(size.width * 0.72f, size.height * 0.5f)
            lineTo(size.width * 0.84f, size.height * 0.76f)
        }
        drawPath(
            path = landscape,
            color = color,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

@androidx.compose.runtime.Composable
fun FolderGlyph(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val folder = Path().apply {
            moveTo(size.width * 0.1f, size.height * 0.27f)
            quadraticTo(size.width * 0.1f, size.height * 0.17f, size.width * 0.2f, size.height * 0.17f)
            lineTo(size.width * 0.41f, size.height * 0.17f)
            quadraticTo(size.width * 0.47f, size.height * 0.17f, size.width * 0.52f, size.height * 0.24f)
            lineTo(size.width * 0.57f, size.height * 0.31f)
            lineTo(size.width * 0.81f, size.height * 0.31f)
            quadraticTo(size.width * 0.91f, size.height * 0.31f, size.width * 0.91f, size.height * 0.41f)
            lineTo(size.width * 0.91f, size.height * 0.72f)
            quadraticTo(size.width * 0.91f, size.height * 0.83f, size.width * 0.8f, size.height * 0.83f)
            lineTo(size.width * 0.2f, size.height * 0.83f)
            quadraticTo(size.width * 0.1f, size.height * 0.83f, size.width * 0.1f, size.height * 0.72f)
            close()
        }
        drawPath(folder, color)
    }
}

@androidx.compose.runtime.Composable
fun SearchGlyph(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val strokeWidth = size.minDimension * 0.075f
        drawCircle(
            color = color,
            radius = size.minDimension * 0.29f,
            center = Offset(size.width * 0.43f, size.height * 0.43f),
            style = Stroke(width = strokeWidth),
        )
        drawLine(
            color = color,
            start = Offset(size.width * 0.64f, size.height * 0.64f),
            end = Offset(size.width * 0.86f, size.height * 0.86f),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round,
        )
    }
}

@androidx.compose.runtime.Composable
fun TrashGlyph(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val strokeWidth = size.minDimension * 0.075f
        drawRoundRect(
            color = color,
            topLeft = Offset(size.width * 0.23f, size.height * 0.29f),
            size = Size(size.width * 0.54f, size.height * 0.57f),
            cornerRadius = CornerRadius(size.minDimension * 0.08f),
            style = Stroke(width = strokeWidth),
        )
        drawLine(
            color = color,
            start = Offset(size.width * 0.16f, size.height * 0.23f),
            end = Offset(size.width * 0.84f, size.height * 0.23f),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round,
        )
        drawRoundRect(
            color = color,
            topLeft = Offset(size.width * 0.39f, size.height * 0.12f),
            size = Size(size.width * 0.22f, size.height * 0.11f),
            cornerRadius = CornerRadius(strokeWidth),
            style = Stroke(width = strokeWidth),
        )
        drawLine(
            color = color,
            start = Offset(size.width * 0.43f, size.height * 0.43f),
            end = Offset(size.width * 0.43f, size.height * 0.72f),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = color,
            start = Offset(size.width * 0.57f, size.height * 0.43f),
            end = Offset(size.width * 0.57f, size.height * 0.72f),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round,
        )
    }
}
