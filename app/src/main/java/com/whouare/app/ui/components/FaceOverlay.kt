package com.whouare.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import com.whouare.app.ml.NormalizedRect
import com.whouare.app.ui.theme.AccentCyan

/**
 * Menggambar bingkai sudut di sekitar wajah yang terdeteksi pada preview kamera.
 */
@Composable
fun FaceOverlay(
    boundingBox: NormalizedRect?,
    modifier: Modifier = Modifier,
    color: Color = AccentCyan
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val rect = boundingBox ?: return@Canvas
        val left = rect.left * size.width
        val top = rect.top * size.height
        val right = rect.right * size.width
        val bottom = rect.bottom * size.height

        val boxWidth = right - left
        val boxHeight = bottom - top
        if (boxWidth <= 0f || boxHeight <= 0f) return@Canvas

        val cornerLength = (minOf(boxWidth, boxHeight) * 0.22f).coerceIn(24f, 80f)
        val stroke = 3.5.dp.toPx()

        // Kiri atas
        drawLine(color, Offset(left, top), Offset(left + cornerLength, top), stroke, StrokeCap.Round)
        drawLine(color, Offset(left, top), Offset(left, top + cornerLength), stroke, StrokeCap.Round)

        // Kanan atas
        drawLine(color, Offset(right, top), Offset(right - cornerLength, top), stroke, StrokeCap.Round)
        drawLine(color, Offset(right, top), Offset(right, top + cornerLength), stroke, StrokeCap.Round)

        // Kiri bawah
        drawLine(color, Offset(left, bottom), Offset(left + cornerLength, bottom), stroke, StrokeCap.Round)
        drawLine(color, Offset(left, bottom), Offset(left, bottom - cornerLength), stroke, StrokeCap.Round)

        // Kanan bawah
        drawLine(color, Offset(right, bottom), Offset(right - cornerLength, bottom), stroke, StrokeCap.Round)
        drawLine(color, Offset(right, bottom), Offset(right, bottom - cornerLength), stroke, StrokeCap.Round)
    }
}
