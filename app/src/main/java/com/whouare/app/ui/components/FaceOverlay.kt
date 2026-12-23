package com.whouare.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.background
import com.whouare.app.ml.NormalizedRect
import com.whouare.app.ui.theme.AccentCyan
import com.whouare.app.ui.theme.SurfaceDark
import com.whouare.app.ui.theme.TextPrimary

/**
 * Menggambar bingkai siku fokus di tengah kamera (panduan arah bidik wajah / benda / QRIS)
 * serta kotak wajah dinamis jika wajah terdeteksi.
 */
@Composable
fun FaceOverlay(
    boundingBox: NormalizedRect?,
    isScanning: Boolean = false,
    isLocked: Boolean = false,
    modifier: Modifier = Modifier,
    color: Color = AccentCyan
) {
    Box(modifier = modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (boundingBox != null) {
                // Bingkai dinamis mengikuti posisi wajah
                val left = boundingBox.left * size.width
                val top = boundingBox.top * size.height
                val right = boundingBox.right * size.width
                val bottom = boundingBox.bottom * size.height
                drawCornerBrackets(left, top, right, bottom, color, strokeWidth = 4.dp.toPx())
            } else {
                // Kotak siku fokus statis di tengah layar sesuai area crop analisis objek/OCR
                val boxWidth = size.width * 0.72f
                val boxHeight = (size.height * 0.36f).coerceAtMost(size.width * 0.92f)
                val left = (size.width - boxWidth) / 2f
                val top = (size.height - boxHeight) * 0.38f
                val right = left + boxWidth
                val bottom = top + boxHeight

                // Area luar sedikit diredupkan agar pengguna fokus mengarahkan objek ke dalam kotak
                val cutout = Path().apply {
                    addRoundRect(
                        RoundRect(
                            rect = Rect(left, top, right, bottom),
                            cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx())
                        )
                    )
                }
                clipPath(cutout, clipOp = ClipOp.Difference) {
                    drawRect(color = Color.Black.copy(alpha = 0.28f))
                }

                // Garis siku fokus utama
                val bracketColor = if (isScanning || isLocked) color else color.copy(alpha = 0.85f)
                drawCornerBrackets(left, top, right, bottom, bracketColor, strokeWidth = 4.dp.toPx())

                // Titik tengah reticle kecil
                val center = Offset(left + boxWidth / 2f, top + boxHeight / 2f)
                drawCircle(
                    color = bracketColor.copy(alpha = 0.65f),
                    radius = 3.5.dp.toPx(),
                    center = center
                )

                // Garis bantu horizontal tipis saat sedang memindai
                if (isScanning && !isLocked) {
                    drawLine(
                        color = bracketColor.copy(alpha = 0.35f),
                        start = Offset(left + 16.dp.toPx(), center.y),
                        end = Offset(right - 16.dp.toPx(), center.y),
                        strokeWidth = 1.5.dp.toPx()
                    )
                }
            }
        }

        if (boundingBox == null) {
            Text(
                text = when {
                    isLocked -> "Hasil terkunci di area fokus"
                    isScanning -> "Tahan objek di dalam kotak siku"
                    else -> "Arahkan objek / wajah / QRIS ke kotak ini"
                },
                color = TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 96.dp)
                    .clip(RoundedCornerShape(50))
                    .background(SurfaceDark.copy(alpha = 0.72f))
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            )
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCornerBrackets(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    color: Color,
    strokeWidth: Float
) {
    val boxWidth = right - left
    val boxHeight = bottom - top
    if (boxWidth <= 0f || boxHeight <= 0f) return

    val cornerLength = (minOf(boxWidth, boxHeight) * 0.18f).coerceIn(28f, 90f)

    // Kiri atas
    drawLine(color, Offset(left, top), Offset(left + cornerLength, top), strokeWidth, StrokeCap.Round)
    drawLine(color, Offset(left, top), Offset(left, top + cornerLength), strokeWidth, StrokeCap.Round)

    // Kanan atas
    drawLine(color, Offset(right, top), Offset(right - cornerLength, top), strokeWidth, StrokeCap.Round)
    drawLine(color, Offset(right, top), Offset(right, top + cornerLength), strokeWidth, StrokeCap.Round)

    // Kiri bawah
    drawLine(color, Offset(left, bottom), Offset(left + cornerLength, bottom), strokeWidth, StrokeCap.Round)
    drawLine(color, Offset(left, bottom), Offset(left, bottom - cornerLength), strokeWidth, StrokeCap.Round)

    // Kanan bawah
    drawLine(color, Offset(right, bottom), Offset(right - cornerLength, bottom), strokeWidth, StrokeCap.Round)
    drawLine(color, Offset(right, bottom), Offset(right, bottom - cornerLength), strokeWidth, StrokeCap.Round)
}
