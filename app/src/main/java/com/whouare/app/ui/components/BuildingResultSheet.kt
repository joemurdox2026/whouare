package com.whouare.app.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.QuestionAnswer
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.whouare.app.ml.BuildingAnalysisResult
import com.whouare.app.ui.theme.AccentCyan
import com.whouare.app.ui.theme.AccentEmerald
import com.whouare.app.ui.theme.BgDark
import com.whouare.app.ui.theme.SurfaceDark
import com.whouare.app.ui.theme.SurfaceElevated
import com.whouare.app.ui.theme.TextPrimary
import com.whouare.app.ui.theme.TextSecondary
import com.whouare.app.ui.theme.WarningAmber

/**
 * Sheet hasil pemindaian gedung / landmark (GPS + OpenStreetMap + Vision AI).
 */
@Composable
fun BuildingResultSheet(
    snapshotBitmap: Bitmap?,
    isAnalyzing: Boolean,
    buildingResult: BuildingAnalysisResult?,
    hasApiKey: Boolean,
    chatMessages: List<LensChatMessage>,
    isAskingAi: Boolean,
    onCopy: () -> Unit,
    onAskQuestion: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    var questionText by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            .background(SurfaceDark.copy(alpha = 0.98f))
            .border(
                width = 1.dp,
                color = Color.White.copy(alpha = 0.08f),
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
            )
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .width(40.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.25f))
                    .align(Alignment.Center)
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .size(32.dp)
                    .align(Alignment.CenterEnd)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Tutup",
                    tint = TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 180.dp, max = 500.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (snapshotBitmap != null && !snapshotBitmap.isRecycled) {
                    Image(
                        bitmap = snapshotBitmap.asImageBitmap(),
                        contentDescription = "Foto Gedung",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .border(1.dp, AccentCyan.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    val badgeColor = if (buildingResult?.poweredByAi == true) AccentEmerald else AccentCyan
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(badgeColor.copy(alpha = 0.16f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Apartment,
                            contentDescription = null,
                            tint = badgeColor,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isAnalyzing) "Mencari gedung..." else (buildingResult?.sourceLabel ?: "Gedung"),
                            color = badgeColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = if (isAnalyzing) "Mengidentifikasi gedung & lokasi..." else (buildingResult?.buildingName ?: "Gedung"),
                        color = TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    buildingResult?.buildingType?.takeIf { !isAnalyzing }?.let { type ->
                        Text(
                            text = type,
                            color = AccentCyan,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            if (isAnalyzing) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(SurfaceElevated)
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(
                        color = AccentCyan,
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.5.dp
                    )
                    Text(
                        text = "Mengambil koordinat GPS, data OpenStreetMap, dan mencocokkan tampilan gedung...",
                        color = TextSecondary,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                }
            } else if (buildingResult != null) {
                // Tombol Salin
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(AccentCyan.copy(alpha = 0.16f))
                        .border(1.dp, AccentCyan.copy(alpha = 0.4f), RoundedCornerShape(50))
                        .clickable(onClick = onCopy)
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = AccentCyan, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Salin Info Lokasi", color = AccentCyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }

                // Detail lokasi & deskripsi
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(SurfaceElevated)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.LocationOn, contentDescription = null, tint = AccentCyan, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Informasi Lokasi", color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                    buildingResult.address?.let {
                        Text(it, color = TextPrimary, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold)
                    }
                    if (buildingResult.latitude != null && buildingResult.longitude != null) {
                        Text(
                            text = "Koordinat: ${"%.5f".format(buildingResult.latitude)}, ${"%.5f".format(buildingResult.longitude)}",
                            color = TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                    buildingResult.description?.let {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(it, color = TextPrimary, fontSize = 12.sp, lineHeight = 17.sp)
                    }
                    buildingResult.notes?.let {
                        Text("Catatan: $it", color = AccentCyan, fontSize = 11.sp, lineHeight = 15.sp)
                    }
                }

                // Daftar gedung/tempat terdekat dari OpenStreetMap
                if (buildingResult.nearbyPlaces.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(SurfaceElevated)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Gedung / Tempat Terdekat (GPS)",
                            color = AccentCyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        buildingResult.nearbyPlaces.forEach { place ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(BgDark.copy(alpha = 0.5f))
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(place.name, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    Text(place.category, color = TextSecondary, fontSize = 11.sp)
                                }
                                Text(
                                    text = "~${place.distanceMeters} m",
                                    color = AccentEmerald,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // Tanya AI lanjutan
                if (hasApiKey && snapshotBitmap != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(SurfaceElevated)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.QuestionAnswer, contentDescription = null, tint = AccentCyan, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Tanya lebih detail tentang gedung", color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        }

                        chatMessages.forEach { msg ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(BgDark.copy(alpha = 0.55f))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text("Anda: ${msg.question}", color = AccentCyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Text(
                                    msg.answer,
                                    color = if (msg.isError) WarningAmber else TextPrimary,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = questionText,
                                onValueChange = { questionText = it },
                                placeholder = { Text("Mis. sejarah gedung / jam buka...", fontSize = 12.sp, color = TextSecondary) },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = AccentCyan,
                                    unfocusedBorderColor = Color.White.copy(alpha = 0.16f),
                                    focusedTextColor = TextPrimary,
                                    unfocusedTextColor = TextPrimary
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f)
                            )

                            IconButton(
                                onClick = {
                                    val q = questionText.trim()
                                    if (q.isNotEmpty() && !isAskingAi) {
                                        questionText = ""
                                        onAskQuestion(q)
                                    }
                                },
                                enabled = questionText.isNotBlank() && !isAskingAi,
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (questionText.isNotBlank() && !isAskingAi) AccentEmerald else SurfaceDark)
                            ) {
                                if (isAskingAi) {
                                    CircularProgressIndicator(color = AccentCyan, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(
                                        Icons.Rounded.Send,
                                        contentDescription = "Kirim",
                                        tint = if (questionText.isNotBlank()) BgDark else TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}
