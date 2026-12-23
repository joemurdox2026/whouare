package com.whouare.app.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.QuestionAnswer
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TextFields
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
import com.whouare.app.ml.BarcodeProductInfo
import com.whouare.app.ml.ObjectAnalysisResult
import com.whouare.app.ml.ObjectSearchResponse
import com.whouare.app.ml.SearchTopicItem
import com.whouare.app.ui.theme.AccentCyan
import com.whouare.app.ui.theme.AccentEmerald
import com.whouare.app.ui.theme.BgDark
import com.whouare.app.ui.theme.SurfaceDark
import com.whouare.app.ui.theme.SurfaceElevated
import com.whouare.app.ui.theme.TextPrimary
import com.whouare.app.ui.theme.TextSecondary
import com.whouare.app.ui.theme.WarningAmber

data class LensChatMessage(
    val question: String,
    val answer: String,
    val isError: Boolean = false
)

/**
 * Sheet hasil pemindaian produk ala Google Lens:
 * - Preview foto yang baru dijepret (hanya di RAM)
 * - Judul produk, merek, kategori, dan sumber (Vision AI / Barcode Database / Offline)
 * - Tombol aksi cepat: Salin, Cari Detail, Scan Lagi
 * - Kartu spesifikasi (Produsen, Kandungan, Isi/Spek, BPOM, Nutri-Score, Alergen)
 * - Teks Terbaca (OCR)
 * - Fitur "Tanya tentang produk ini" (Ask about this image) langsung di dalam app
 * - Topik Terkait Wikipedia (tanpa membuka browser)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LensResultSheet(
    snapshotBitmap: Bitmap?,
    isAnalyzing: Boolean,
    objectResult: ObjectAnalysisResult?,
    barcodeInfo: BarcodeProductInfo?,
    wikiResponse: ObjectSearchResponse?,
    isLoadingWiki: Boolean,
    hasApiKey: Boolean,
    chatMessages: List<LensChatMessage>,
    isAskingAi: Boolean,
    onCopy: () -> Unit,
    onSearchMore: () -> Unit,
    onTopicClick: (SearchTopicItem) -> Unit,
    onAskQuestion: (String) -> Unit,
    onOpenSettings: () -> Unit,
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
        // Drag handle + close button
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
            // Header dengan thumbnail foto produk di RAM
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (snapshotBitmap != null && !snapshotBitmap.isRecycled) {
                    Image(
                        bitmap = snapshotBitmap.asImageBitmap(),
                        contentDescription = "Foto Produk",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .border(1.dp, AccentCyan.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    val badgeText = when {
                        isAnalyzing -> "Menganalisis gambar..."
                        barcodeInfo?.productName != null -> barcodeInfo.source ?: "Database Barcode"
                        objectResult?.poweredByAi == true -> objectResult.productInfo?.sourceLabel ?: "Vision AI"
                        else -> "Mode Dasar Offline"
                    }
                    val badgeColor = when {
                        objectResult?.poweredByAi == true || barcodeInfo?.productName != null -> AccentEmerald
                        isAnalyzing -> AccentCyan
                        else -> WarningAmber
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(badgeColor.copy(alpha = 0.16f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Verified,
                            contentDescription = null,
                            tint = badgeColor,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = badgeText,
                            color = badgeColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    val title = when {
                        isAnalyzing -> "Mencari informasi produk..."
                        barcodeInfo?.productName != null -> barcodeInfo.productName
                        objectResult != null && objectResult.primaryName.isNotBlank() -> objectResult.primaryName
                        else -> "Produk Dipindai"
                    }
                    Text(
                        text = title,
                        color = TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    val subtitle = barcodeInfo?.brand
                        ?: objectResult?.productInfo?.brand
                        ?: objectResult?.productInfo?.productType
                    if (!subtitle.isNullOrBlank() && !isAnalyzing) {
                        Text(
                            text = subtitle,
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
                        text = if (hasApiKey) {
                            "Mengenali produk, merek, produsen, & kandungan dengan Vision AI..."
                        } else {
                            "Membaca barcode, teks label, dan kategori objek..."
                        },
                        color = TextSecondary,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                }
            } else {
                // Tombol aksi cepat ala Google Lens
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LensActionPill(
                        icon = Icons.Rounded.ContentCopy,
                        label = "Salin",
                        onClick = onCopy
                    )
                    LensActionPill(
                        icon = Icons.Rounded.Search,
                        label = if (isLoadingWiki) "Mencari..." else "Cari Detail",
                        accent = AccentEmerald,
                        onClick = {
                            if (!isLoadingWiki) onSearchMore()
                        }
                    )
                    if (!hasApiKey) {
                        LensActionPill(
                            icon = Icons.Rounded.Settings,
                            label = "Aktifkan AI Lens",
                            accent = WarningAmber,
                            onClick = onOpenSettings
                        )
                    }
                }

                // Hasil Pencarian Detail / Referensi (langsung tampil di bawah tombol aksi)
                if (isLoadingWiki) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(SurfaceElevated)
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(color = AccentCyan, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text("Mencari informasi detail...", color = TextSecondary, fontSize = 12.sp)
                    }
                } else if (wikiResponse != null) {
                    if (!wikiResponse.summary.isNullOrBlank()) {
                        DetailCard(title = "Referensi • ${wikiResponse.sourceName ?: "Wikipedia"}") {
                            wikiResponse.title?.let {
                                Text(it, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }
                            Text(wikiResponse.summary, color = TextPrimary, fontSize = 13.sp, lineHeight = 18.sp)
                            if (wikiResponse.relatedTopics.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text("Topik Terkait:", color = AccentCyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                wikiResponse.relatedTopics.forEach { topic ->
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(BgDark.copy(alpha = 0.5f))
                                            .clickable { onTopicClick(topic) }
                                            .padding(10.dp)
                                    ) {
                                        Text(topic.title, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        if (topic.snippet.isNotBlank()) {
                                            Text(
                                                topic.snippet,
                                                color = TextSecondary,
                                                fontSize = 11.sp,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else if (!wikiResponse.errorMessage.isNullOrBlank()) {
                        DetailCard(title = "Cari Detail") {
                            Text(wikiResponse.errorMessage, color = WarningAmber, fontSize = 12.sp, lineHeight = 16.sp)
                        }
                    }
                }

                // Banner jika belum pakai API key
                if (!hasApiKey && barcodeInfo?.productName == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(WarningAmber.copy(alpha = 0.14f))
                            .border(1.dp, WarningAmber.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                            .clickable(onClick = onOpenSettings)
                            .padding(12.dp)
                    ) {
                        Text(
                            text = "Untuk akurasi penuh seperti Google Lens (membaca botol, kemasan, barang elektronik, kendaraan), ketuk di sini untuk memasukkan Gemini API Key di ⚙️.",
                            color = WarningAmber,
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )
                    }
                }

                // Info Barcode jika ada
                if (barcodeInfo != null) {
                    DetailCard(title = "Detail Barcode (${barcodeInfo.formatLabel})") {
                        DetailRow("Kode", barcodeInfo.barcode)
                        barcodeInfo.brand?.let { DetailRow("Merek", it) }
                        barcodeInfo.quantity?.let { DetailRow("Isi / Ukuran", it) }
                        barcodeInfo.category?.let { DetailRow("Kategori", it) }
                        barcodeInfo.manufacturer?.let { DetailRow("Produsen / Asal", it) }
                        barcodeInfo.ingredients?.let { DetailRow("Kandungan", it) }
                        barcodeInfo.nutriScore?.let { DetailRow("Nutri-Score", it) }
                        barcodeInfo.allergens?.let { DetailRow("Alergen", it) }
                        barcodeInfo.notFoundMessage?.let {
                            Text(it, color = WarningAmber, fontSize = 12.sp, lineHeight = 16.sp)
                        }
                    }
                }

                // Info Produk (Vision AI / OCR)
                val product = objectResult?.productInfo
                if (product != null && (
                        product.description != null ||
                            product.brand != null ||
                            product.volume != null ||
                            product.producer != null ||
                            product.ingredients != null ||
                            product.bpomCode != null ||
                            product.notes != null
                        )
                ) {
                    DetailCard(
                        title = if (objectResult.poweredByAi) "Description" else "Kesimpulan Produk"
                    ) {
                        product.description?.let {
                            Text(it, color = TextPrimary, fontSize = 13.sp, lineHeight = 19.sp)
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                        product.brand?.let { DetailRow("Merek", it) }
                        product.volume?.let { DetailRow("Isi / Spek", it) }
                        product.producer?.let { DetailRow("Diproduksi", it) }
                        product.ingredients?.let { DetailRow("Kandungan", it) }
                        product.bpomCode?.let { DetailRow("BPOM / Izin", it) }
                        product.notes?.let {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("Catatan: $it", color = AccentCyan, fontSize = 12.sp, lineHeight = 16.sp)
                        }
                    }
                }

                // Teks Terbaca (OCR)
                val ocrLines = objectResult?.detectedTextLines.orEmpty()
                if (ocrLines.isNotEmpty()) {
                    DetailCard(title = "Teks Terbaca (OCR)", icon = Icons.Rounded.TextFields) {
                        Text(
                            text = ocrLines.joinToString("\n"),
                            color = TextPrimary,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )
                    }
                }

                // Fitur "Tanya tentang produk ini" (Ask about this image ala Google Lens)
                if (hasApiKey && snapshotBitmap != null) {
                    DetailCard(title = "Tanya lebih detail", icon = Icons.Rounded.QuestionAnswer) {
                        chatMessages.forEach { msg ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(BgDark.copy(alpha = 0.55f))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Anda: ${msg.question}",
                                    color = AccentCyan,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = msg.answer,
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
                                placeholder = {
                                    Text(
                                        "Mis. manfaat kandungan / estimasi harga...",
                                        fontSize = 12.sp,
                                        color = TextSecondary
                                    )
                                },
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
                                    CircularProgressIndicator(
                                        color = AccentCyan,
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Send,
                                        contentDescription = "Kirim Pertanyaan",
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

@Composable
private fun LensActionPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    accent: Color = AccentCyan,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(accent.copy(alpha = 0.16f))
            .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = accent, modifier = Modifier.size(15.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(text = label, color = accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun DetailCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector = Icons.Rounded.Info,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(SurfaceElevated)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(imageVector = icon, contentDescription = null, tint = AccentCyan, modifier = Modifier.size(15.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(text = title, color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
        content()
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "$label: ",
            color = TextSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
        Text(
            text = value,
            color = TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}
