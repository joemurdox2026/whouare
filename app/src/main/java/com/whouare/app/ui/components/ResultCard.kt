package com.whouare.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.Mood
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.whouare.app.ml.FaceAnalysisResult
import com.whouare.app.ml.GenderLabel
import com.whouare.app.ui.theme.AccentCyan
import com.whouare.app.ui.theme.AccentEmerald
import com.whouare.app.ui.theme.SurfaceDark
import com.whouare.app.ui.theme.SurfaceElevated
import com.whouare.app.ui.theme.TextPrimary
import com.whouare.app.ui.theme.TextSecondary
import com.whouare.app.ui.theme.WarningAmber
import kotlin.math.roundToInt

@Composable
fun ResultCard(
    result: FaceAnalysisResult,
    isPaused: Boolean,
    modifier: Modifier = Modifier
) {
    val ageText = when {
        !result.age.modelAvailable -> "Model belum ada"
        !result.faceDetected -> "—"
        result.age.rangeLabel != null -> result.age.rangeLabel
        else -> "Menganalisis..."
    }

    val genderText = when {
        !result.gender.modelAvailable -> "Model belum ada"
        !result.faceDetected -> "—"
        result.gender.label != GenderLabel.UNKNOWN -> {
            val pct = result.gender.confidence?.let { " (${(it * 100).roundToInt()}%)" } ?: ""
            "${result.gender.label.displayName}$pct"
        }
        else -> "Menganalisis..."
    }

    val moodText = when {
        !result.faceDetected -> "—"
        else -> {
            val pct = result.mood.confidence?.let { " (${(it * 100).roundToInt()}%)" } ?: ""
            "${result.mood.type.emoji} ${result.mood.type.label}$pct"
        }
    }

    val missingAgeOrGenderModel = !result.age.modelAvailable || !result.gender.modelAvailable

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(SurfaceDark.copy(alpha = 0.94f))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(24.dp))
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = when {
                    isPaused -> "Hasil Sementara (Dijeda)"
                    result.faceDetected -> "Wajah Terdeteksi"
                    else -> "Arahkan Kamera ke Wajah"
                },
                color = if (result.faceDetected) AccentCyan else TextSecondary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(AccentEmerald.copy(alpha = 0.14f))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = AccentEmerald,
                    modifier = Modifier.size(13.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Tidak Disimpan",
                    color = AccentEmerald,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MetricTile(
                icon = Icons.Rounded.Cake,
                label = "Umur",
                value = ageText,
                isPlaceholder = !result.age.modelAvailable || !result.faceDetected,
                modifier = Modifier.weight(1f)
            )
            MetricTile(
                icon = Icons.Rounded.Person,
                label = "Jenis Kelamin",
                value = genderText,
                isPlaceholder = !result.gender.modelAvailable || !result.faceDetected,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        MetricTile(
            icon = Icons.Rounded.Mood,
            label = "Mood",
            value = moodText,
            isPlaceholder = !result.faceDetected,
            modifier = Modifier.fillMaxWidth()
        )

        if (missingAgeOrGenderModel) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Info: Mood aktif offline via ML Kit. Tambahkan age_model.tflite & gender_model.tflite di app/src/main/assets/ untuk mengaktifkan estimasi Umur & Jenis Kelamin.",
                color = WarningAmber.copy(alpha = 0.9f),
                fontSize = 11.sp,
                lineHeight = 15.sp
            )
        } else {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Perkiraan visual on-device saja, bukan identifikasi identitas. Data hanya berada di memori sementara.",
                color = TextSecondary,
                fontSize = 11.sp,
                lineHeight = 14.sp
            )
        }
    }
}

@Composable
private fun MetricTile(
    icon: ImageVector,
    label: String,
    value: String,
    isPlaceholder: Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(SurfaceElevated)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = AccentCyan,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = label,
                    color = TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                color = if (isPlaceholder) TextSecondary else TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
