package com.whouare.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.whouare.app.ml.CaptureMode
import com.whouare.app.ml.NormalizedRect
import com.whouare.app.ui.theme.AccentCyan
import com.whouare.app.ui.theme.AccentEmerald
import com.whouare.app.ui.theme.SurfaceDark
import com.whouare.app.ui.theme.TextPrimary

/**
 * Viewfinder ala Google Lens dengan garis siku fokus, area luar sedikit redup,
 * animasi garis scan saat menganalisis, dan kotak wajah dinamis untuk mode Wajah.
 */
@Composable
fun FaceOverlay(
    boundingBox: NormalizedRect?,
    captureMode: CaptureMode = CaptureMode.PRODUCT,
    isScanning: Boolean = false,
    isLocked: Boolean = false,
    modifier: Modifier = Modifier,
    color: Color = AccentCyan
) {
    val infiniteTransition = rememberInfiniteTransition(label = "lens_scan")
    val scanLineFraction by infiniteTransition.animateFloat(
        initialValue = 0.08f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scan_line"
    )

    Box(modifier = modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (boundingBox != null) {
                val left = boundingBox.left * size.width
                val top = boundingBox.top * size.height
                val right = boundingBox.right * size.width
                val bottom = boundingBox.bottom * size.height
                drawCornerBrackets(left, top, right, bottom, color, strokeWidth = 4.dp.toPx())
            } else {
                val boxWidth = when (captureMode) {
                    CaptureMode.QRIS -> size.width * 0.68f
                    CaptureMode.CODE, CaptureMode.ASK_ME -> size.width * 0.88f
                    else -> size.width * 0.76f
                }
                val boxHeight = when (captureMode) {
                    CaptureMode.QRIS -> boxWidth
                    CaptureMode.CODE, CaptureMode.ASK_ME -> (size.height * 0.34f).coerceAtMost(size.width * 0.72f)
                    else -> (size.height * 0.40f).coerceAtMost(size.width * 0.98f)
                }
                val left = (size.width - boxWidth) / 2f
                val top = (size.height - boxHeight) * 0.38f
                val right = left + boxWidth
                val bottom = top + boxHeight

                val cutout = Path().apply {
                    addRoundRect(
                        RoundRect(
                            rect = Rect(left, top, right, bottom),
                            cornerRadius = CornerRadius(22.dp.toPx(), 22.dp.toPx())
                        )
                    )
                }
                clipPath(cutout, clipOp = ClipOp.Difference) {
                    drawRect(color = Color.Black.copy(alpha = 0.32f))
                }

                val bracketColor = when {
                    isLocked -> AccentEmerald
                    isScanning -> AccentCyan
                    else -> Color.White.copy(alpha = 0.92f)
                }
                drawCornerBrackets(left, top, right, bottom, bracketColor, strokeWidth = 4.5.dp.toPx())

                val center = Offset(left + boxWidth / 2f, top + boxHeight / 2f)
                if (!isScanning && !isLocked) {
                    drawCircle(
                        color = Color.White.copy(alpha = 0.6f),
                        radius = 3.dp.toPx(),
                        center = center
                    )
                }

                if (isScanning && !isLocked) {
                    val lineY = top + boxHeight * scanLineFraction
                    val brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            AccentCyan.copy(alpha = 0.9f),
                            AccentEmerald.copy(alpha = 0.95f),
                            AccentCyan.copy(alpha = 0.9f),
                            Color.Transparent
                        ),
                        startX = left,
                        endX = right
                    )
                    drawLine(
                        brush = brush,
                        start = Offset(left + 14.dp.toPx(), lineY),
                        end = Offset(right - 14.dp.toPx(), lineY),
                        strokeWidth = 3.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }
        }

        if (boundingBox == null) {
            val hintText = when {
                isLocked -> "Result ready — close sheet to scan again"
                isScanning && captureMode == CaptureMode.PRODUCT -> "Analyzing object in focus box..."
                isScanning && captureMode == CaptureMode.ASK_ME -> "Reading & solving question with AI..."
                isScanning && captureMode == CaptureMode.CODE -> "Analyzing SQL query / code..."
                isScanning && captureMode == CaptureMode.BUILDING -> "Identifying building & location..."
                isScanning && captureMode == CaptureMode.QRIS -> "Scanning QRIS / QR code..."
                isScanning && captureMode == CaptureMode.FACE -> "Detecting face (100% offline)..."
                captureMode == CaptureMode.PRODUCT -> "Point at product, then tap shutter"
                captureMode == CaptureMode.ASK_ME -> "Point at any question, then tap shutter"
                captureMode == CaptureMode.CODE -> "Point at SQL query / code, then tap shutter"
                captureMode == CaptureMode.BUILDING -> "Point at building / sign, then tap shutter"
                captureMode == CaptureMode.QRIS -> "Align QRIS / QR code inside the box"
                else -> "Align face inside the box (100% offline)"
            }
            Text(
                text = hintText,
                color = TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 104.dp)
                    .clip(RoundedCornerShape(50))
                    .background(SurfaceDark.copy(alpha = 0.72f))
                    .padding(horizontal = 14.dp, vertical = 6.dp)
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

    val cornerLength = (minOf(boxWidth, boxHeight) * 0.18f).coerceIn(30f, 92f)

    drawLine(color, Offset(left, top), Offset(left + cornerLength, top), strokeWidth, StrokeCap.Round)
    drawLine(color, Offset(left, top), Offset(left, top + cornerLength), strokeWidth, StrokeCap.Round)

    drawLine(color, Offset(right, top), Offset(right - cornerLength, top), strokeWidth, StrokeCap.Round)
    drawLine(color, Offset(right, top), Offset(right, top + cornerLength), strokeWidth, StrokeCap.Round)

    drawLine(color, Offset(left, bottom), Offset(left + cornerLength, bottom), strokeWidth, StrokeCap.Round)
    drawLine(color, Offset(left, bottom), Offset(left, bottom - cornerLength), strokeWidth, StrokeCap.Round)

    drawLine(color, Offset(right, bottom), Offset(right - cornerLength, bottom), strokeWidth, StrokeCap.Round)
    drawLine(color, Offset(right, bottom), Offset(right, bottom - cornerLength), strokeWidth, StrokeCap.Round)
}
