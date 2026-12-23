package com.whouare.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.whouare.app.ml.CaptureMode
import com.whouare.app.ml.NormalizedRect
import com.whouare.app.ui.theme.AccentCyan
import com.whouare.app.ui.theme.AccentEmerald
import com.whouare.app.ui.theme.SurfaceDark
import com.whouare.app.ui.theme.TextPrimary
import kotlin.math.PI
import kotlin.math.sin

private val ProcessViolet = Color(0xFFA78BFA)

/**
 * Viewfinder ala Google Lens:
 * - Saat live scan (QRIS / Wajah): garis siku fokus + garis scan halus.
 * - Saat gambar sudah tertangkap & sedang diproses (isAnalyzing = true):
 *   animasi modern berupa glow border berputar, dual orbital spinner, dan pulsing dot
 *   sampai solusi/hasil ditemukan. Begitu selesai (isAnalyzing = false), animasi berhenti.
 */
@Composable
fun FaceOverlay(
    boundingBox: NormalizedRect?,
    captureMode: CaptureMode = CaptureMode.PRODUCT,
    isScanning: Boolean = false,
    isAnalyzing: Boolean = false,
    isLocked: Boolean = false,
    modifier: Modifier = Modifier,
    color: Color = AccentCyan
) {
    val activeProcessing = isAnalyzing && !isLocked
    val activeLiveScan = isScanning && !isAnalyzing && !isLocked

    Box(modifier = modifier.fillMaxSize()) {
        // Only run infinite animations when actively scanning or analyzing
        val scanLineFraction = if (activeLiveScan) {
            val transition = rememberInfiniteTransition(label = "live_scan")
            val v by transition.animateFloat(
                initialValue = 0.08f,
                targetValue = 0.92f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1500, easing = LinearEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "scan_line"
            )
            v
        } else 0.5f

        val orbitAngle: Float
        val pulseFactor: Float
        val dotPhase: Float
        if (activeProcessing) {
            val procTransition = rememberInfiniteTransition(label = "modern_process")
            val angle by procTransition.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1600, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                ),
                label = "orbit_angle"
            )
            val pulse by procTransition.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1100, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "pulse_factor"
            )
            val phase by procTransition.animateFloat(
                initialValue = 0f,
                targetValue = (2 * PI).toFloat(),
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1200, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                ),
                label = "dot_phase"
            )
            orbitAngle = angle
            pulseFactor = pulse
            dotPhase = phase
        } else {
            orbitAngle = 0f
            pulseFactor = 0f
            dotPhase = 0f
        }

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
                val cornerPx = 22.dp.toPx()

                val cutout = Path().apply {
                    addRoundRect(
                        RoundRect(
                            rect = Rect(left, top, right, bottom),
                            cornerRadius = CornerRadius(cornerPx, cornerPx)
                        )
                    )
                }
                clipPath(cutout, clipOp = ClipOp.Difference) {
                    drawRect(
                        color = Color.Black.copy(alpha = if (activeProcessing) 0.56f else 0.32f)
                    )
                }

                if (activeProcessing) {
                    // Subtle dark overlay inside viewfinder to highlight the processing animation
                    drawRoundRect(
                        color = Color.Black.copy(alpha = 0.28f),
                        topLeft = Offset(left, top),
                        size = Size(boxWidth, boxHeight),
                        cornerRadius = CornerRadius(cornerPx, cornerPx)
                    )

                    // Animated gradient glow border rotating smoothly around the focus box
                    val accentList = listOf(
                        AccentCyan.copy(alpha = 0.9f),
                        ProcessViolet.copy(alpha = 0.9f),
                        AccentEmerald.copy(alpha = 0.9f),
                        AccentCyan.copy(alpha = 0.3f),
                        AccentCyan.copy(alpha = 0.9f)
                    )
                    val borderBrush = Brush.sweepGradient(
                        colors = accentList,
                        center = Offset(left + boxWidth / 2f, top + boxHeight / 2f)
                    )
                    rotate(degrees = orbitAngle, pivot = Offset(left + boxWidth / 2f, top + boxHeight / 2f)) {
                        drawRoundRect(
                            brush = borderBrush,
                            topLeft = Offset(left - 1.dp.toPx(), top - 1.dp.toPx()),
                            size = Size(boxWidth + 2.dp.toPx(), boxHeight + 2.dp.toPx()),
                            cornerRadius = CornerRadius(cornerPx, cornerPx),
                            style = Stroke(width = (2.5f + pulseFactor * 2f).dp.toPx())
                        )
                    }

                    // Expanding soft ripple ring at center
                    val center = Offset(left + boxWidth / 2f, top + boxHeight / 2f)
                    val maxRipple = minOf(boxWidth, boxHeight) * 0.28f
                    drawCircle(
                        color = AccentCyan.copy(alpha = (1f - pulseFactor) * 0.35f),
                        radius = (26.dp.toPx() + pulseFactor * maxRipple),
                        center = center,
                        style = Stroke(width = 2.dp.toPx())
                    )

                    // Outer rotating orbital gradient arc
                    val outerRadius = 38.dp.toPx()
                    drawArc(
                        brush = Brush.sweepGradient(
                            colors = listOf(
                                Color.Transparent,
                                AccentCyan,
                                ProcessViolet,
                                AccentEmerald
                            ),
                            center = center
                        ),
                        startAngle = orbitAngle,
                        sweepAngle = 260f,
                        useCenter = false,
                        topLeft = Offset(center.x - outerRadius, center.y - outerRadius),
                        size = Size(outerRadius * 2f, outerRadius * 2f),
                        style = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Round)
                    )

                    // Inner counter-rotating arc
                    val innerRadius = 25.dp.toPx()
                    drawArc(
                        color = AccentEmerald.copy(alpha = 0.85f),
                        startAngle = -orbitAngle * 1.4f,
                        sweepAngle = 150f,
                        useCenter = false,
                        topLeft = Offset(center.x - innerRadius, center.y - innerRadius),
                        size = Size(innerRadius * 2f, innerRadius * 2f),
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                    )

                    // Breathing center core glow
                    drawCircle(
                        color = ProcessViolet.copy(alpha = 0.28f + pulseFactor * 0.35f),
                        radius = (9f + pulseFactor * 5f).dp.toPx(),
                        center = center
                    )
                    drawCircle(
                        color = AccentCyan,
                        radius = 5.5.dp.toPx(),
                        center = center
                    )
                }

                val bracketColor = when {
                    isLocked -> AccentEmerald
                    activeProcessing -> AccentCyan
                    activeLiveScan -> AccentCyan
                    else -> Color.White.copy(alpha = 0.92f)
                }
                drawCornerBrackets(left, top, right, bottom, bracketColor, strokeWidth = 4.5.dp.toPx())

                val center = Offset(left + boxWidth / 2f, top + boxHeight / 2f)
                if (!activeLiveScan && !activeProcessing && !isLocked) {
                    drawCircle(
                        color = Color.White.copy(alpha = 0.6f),
                        radius = 3.dp.toPx(),
                        center = center
                    )
                }

                if (activeLiveScan) {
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

        // Top hint / status pill
        if (boundingBox == null) {
            val hintText = when {
                isLocked -> "Result ready — close sheet to scan again"
                activeProcessing && captureMode == CaptureMode.PRODUCT -> "Processing product..."
                activeProcessing && captureMode == CaptureMode.ASK_ME -> "Solving question..."
                activeProcessing && captureMode == CaptureMode.CODE -> "Analyzing SQL / code..."
                activeProcessing && captureMode == CaptureMode.BUILDING -> "Identifying building..."
                activeProcessing -> "Processing..."
                activeLiveScan && captureMode == CaptureMode.QRIS -> "Scanning QRIS / QR code..."
                activeLiveScan && captureMode == CaptureMode.FACE -> "Detecting face (100% offline)..."
                captureMode == CaptureMode.PRODUCT -> "Point at product, then tap shutter"
                captureMode == CaptureMode.ASK_ME -> "Point at any question, then tap shutter"
                captureMode == CaptureMode.CODE -> "Point at SQL query / code, then tap shutter"
                captureMode == CaptureMode.BUILDING -> "Point at building / sign, then tap shutter"
                captureMode == CaptureMode.QRIS -> "Align QRIS / QR code inside the box"
                else -> "Align face inside the box (100% offline)"
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 104.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(SurfaceDark.copy(alpha = if (activeProcessing) 0.88f else 0.72f))
                        .then(
                            if (activeProcessing) {
                                Modifier.border(1.dp, AccentCyan.copy(alpha = 0.45f), RoundedCornerShape(50))
                            } else Modifier
                        )
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = hintText,
                        color = TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )

                    AnimatedVisibility(
                        visible = activeProcessing,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            repeat(3) { index ->
                                val alpha = 0.35f + 0.65f * ((sin(dotPhase + index * 1.1f) + 1f) / 2f)
                                val dotColor = when (index) {
                                    0 -> AccentCyan
                                    1 -> ProcessViolet
                                    else -> AccentEmerald
                                }
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(dotColor.copy(alpha = alpha))
                                )
                            }
                        }
                    }
                }
            }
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
