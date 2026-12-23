package com.whouare.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Dangerous
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Mood
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import com.whouare.app.ml.BarcodeProductInfo
import com.whouare.app.ml.BookInfo
import com.whouare.app.ml.FaceAnalysisResult
import com.whouare.app.ml.GenderLabel
import com.whouare.app.ml.ObjectAnalysisResult
import com.whouare.app.ml.QrisInfo
import com.whouare.app.ml.QrisSafetyLevel
import com.whouare.app.ml.ScanMode
import com.whouare.app.ui.theme.AccentCyan
import com.whouare.app.ui.theme.AccentEmerald
import com.whouare.app.ui.theme.DangerRed
import com.whouare.app.ui.theme.SurfaceDark
import com.whouare.app.ui.theme.SurfaceElevated
import com.whouare.app.ui.theme.TextPrimary
import com.whouare.app.ui.theme.TextSecondary
import com.whouare.app.ui.theme.WarningAmber
import kotlin.math.roundToInt

@Composable
fun ResultCard(
    result: FaceAnalysisResult,
    isScanning: Boolean,
    modifier: Modifier = Modifier
) {
    val isObserving = isScanning && result.mode != ScanMode.SEARCHING && !result.isLocked

    val headerTitle = when {
        result.isLocked && result.mode == ScanMode.QRIS -> "QRIS / QR • Selesai"
        result.isLocked && result.mode == ScanMode.BARCODE -> "Barcode Produk • Selesai"
        result.isLocked && result.mode == ScanMode.FACE -> "Wajah • Hasil Pasti"
        result.isLocked && result.mode == ScanMode.OBJECT && result.objectResult?.poweredByAi == true ->
            "Vision AI • Hasil Akurat"
        result.isLocked && result.mode == ScanMode.OBJECT -> "Benda • Hasil Pasti"
        isObserving && result.mode == ScanMode.FACE -> "Mengamati Wajah..."
        isObserving && result.mode == ScanMode.OBJECT -> "Mengamati Benda..."
        isScanning -> "Memindai... Arahkan Kamera"
        else -> "Siap Memindai"
    }

    val headerColor = when {
        result.isLocked && result.mode == ScanMode.QRIS -> when (result.qrisInfo?.safetyLevel) {
            QrisSafetyLevel.DANGEROUS -> DangerRed
            QrisSafetyLevel.CAUTION -> WarningAmber
            QrisSafetyLevel.SAFE -> AccentEmerald
            else -> AccentCyan
        }
        result.isLocked -> AccentEmerald
        isScanning -> AccentCyan
        else -> TextSecondary
    }

    val borderColor = when {
        result.isLocked -> headerColor.copy(alpha = 0.4f)
        else -> Color.White.copy(alpha = 0.08f)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(SurfaceDark.copy(alpha = 0.94f))
            .border(1.dp, borderColor, RoundedCornerShape(24.dp))
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (result.isLocked) {
                    Icon(
                        imageVector = if (result.mode == ScanMode.QRIS || result.mode == ScanMode.BARCODE) {
                            Icons.Rounded.QrCode2
                        } else {
                            Icons.Rounded.Lock
                        },
                        contentDescription = null,
                        tint = headerColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    text = headerTitle,
                    color = headerColor,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(AccentEmerald.copy(alpha = 0.14f))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = if (result.mode == ScanMode.FACE) "100% Offline" else "Privat",
                    tint = AccentEmerald,
                    modifier = Modifier.size(14.dp)
                )
                if (result.mode == ScanMode.FACE) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "100% Offline",
                        color = AccentEmerald,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        if (isObserving) {
            Spacer(modifier = Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { result.stabilityProgress.coerceIn(0.05f, 1f) },
                color = AccentCyan,
                trackColor = SurfaceElevated,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(50))
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        when {
            result.mode == ScanMode.QRIS && result.isLocked -> QrisResultContent(result.qrisInfo)
            result.mode == ScanMode.BARCODE && result.isLocked -> BarcodeResultContent(result.barcodeInfo)
            result.mode == ScanMode.OBJECT && result.isLocked -> ObjectResultContent(result.objectResult)
            result.mode == ScanMode.FACE && result.isLocked -> FaceResultContent(result)
            isObserving -> ObservingPlaceholder(mode = result.mode)
            isScanning -> IdlePlaceholder(
                text = "Arahkan kamera ke kode QRIS, QR, atau wajah di dalam kotak siku."
            )
            else -> IdlePlaceholder(
                text = "Tekan Start untuk memulai pemindaian. Hasil akan terkunci otomatis."
            )
        }
    }
}

@Composable
private fun IdlePlaceholder(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(SurfaceElevated)
            .padding(horizontal = 14.dp, vertical = 14.dp)
    ) {
        Text(
            text = text,
            color = TextSecondary,
            fontSize = 13.sp,
            lineHeight = 18.sp
        )
    }
}

@Composable
private fun ObservingPlaceholder(mode: ScanMode) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(SurfaceElevated)
            .padding(horizontal = 14.dp, vertical = 14.dp)
    ) {
        Text(
            text = if (mode == ScanMode.FACE) {
                "Tahan sebentar agar kamera mengunci perkiraan umur, jenis kelamin, dan mood..."
            } else {
                "Tahan sebentar agar kamera mengunci hasil benda / teks yang paling pasti..."
            },
            color = TextSecondary,
            fontSize = 13.sp,
            lineHeight = 18.sp
        )
    }
}

@Composable
private fun BarcodeResultContent(info: BarcodeProductInfo?) {
    if (info == null) {
        IdlePlaceholder("Barcode tidak dapat dibaca.")
        return
    }

    if (info.isLoading) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(SurfaceElevated)
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CircularProgressIndicator(
                color = AccentCyan,
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp
            )
            Text(
                text = "Mencari produk untuk barcode ${info.barcode}...",
                color = TextPrimary,
                fontSize = 13.sp
            )
        }
        return
    }

    if (info.productName.isNullOrBlank()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(SurfaceElevated)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            MetaRow("Barcode (${info.formatLabel})", info.barcode)
            Text(
                text = info.notFoundMessage ?: "Produk belum terdaftar di database.",
                color = WarningAmber,
                fontSize = 12.sp,
                lineHeight = 16.sp
            )
        }
        return
    }

    MetricTile(
        icon = Icons.Rounded.Category,
        label = "${info.formatLabel} • ${info.barcode}",
        value = info.productName,
        isPlaceholder = false,
        modifier = Modifier.fillMaxWidth()
    )

    Spacer(modifier = Modifier.height(10.dp))

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(SurfaceElevated)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        info.brand?.let { MetaRow("Merek", it) }
        info.quantity?.let { MetaRow("Isi / Ukuran", it) }
        info.category?.let { MetaRow("Kategori", it) }
        info.manufacturer?.let { MetaRow("Produsen / Asal", it) }
        info.ingredients?.let { MetaRow("Kandungan", it) }
        info.nutriScore?.let { MetaRow("Nutri-Score", it) }
        info.allergens?.let { MetaRow("Alergen", it) }
    }

    info.source?.let { src ->
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Sumber: $src",
            color = TextSecondary,
            fontSize = 11.sp
        )
    }
}

@Composable
private fun QrisResultContent(qris: QrisInfo?) {
    if (qris == null) {
        IdlePlaceholder("QR tidak dapat dibaca.")
        return
    }

    val (badgeColor, badgeIcon) = when (qris.safetyLevel) {
        QrisSafetyLevel.SAFE -> AccentEmerald to Icons.Rounded.VerifiedUser
        QrisSafetyLevel.CAUTION -> WarningAmber to Icons.Rounded.Warning
        QrisSafetyLevel.DANGEROUS -> DangerRed to Icons.Rounded.Dangerous
        QrisSafetyLevel.INFO -> AccentCyan to Icons.Rounded.Info
    }

    // Badge klasifikasi keamanan + skor risiko (0-100)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(badgeColor.copy(alpha = 0.16f))
            .border(1.dp, badgeColor.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = badgeIcon,
                contentDescription = qris.safetyLevel.label,
                tint = badgeColor,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Klasifikasi Keamanan",
                    color = TextSecondary,
                    fontSize = 11.sp
                )
                Text(
                    text = qris.safetyLevel.label,
                    color = badgeColor,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = "Risiko ${qris.riskScore}/100",
                color = badgeColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
        LinearProgressIndicator(
            progress = { (qris.riskScore / 100f).coerceIn(0.03f, 1f) },
            color = badgeColor,
            trackColor = Color.Black.copy(alpha = 0.35f),
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(50))
        )
    }

    Spacer(modifier = Modifier.height(10.dp))

    if (qris.isQris) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(SurfaceElevated)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            qris.merchantName?.let { MetaRow("Merchant", it) }
            qris.merchantCity?.let { MetaRow("Kota", it) }
            qris.nmid?.let { MetaRow("NMID", it) }
            qris.qrType?.let { MetaRow("Tipe QRIS", it) }
            qris.amount?.let { MetaRow("Nominal", "${qris.currency ?: "IDR"} $it") }
            qris.providerHint?.let { MetaRow("Penyedia", it) }
            qris.billNumber?.let { MetaRow("No. Tagihan", it) }
            qris.terminalId?.let { MetaRow("Terminal ID", it) }
            qris.crcValid?.let { valid ->
                MetaRow(
                    "Checksum CRC-16",
                    if (valid) "Valid (${qris.crcValue})" else "TIDAK VALID (${qris.crcValue})"
                )
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(SurfaceElevated)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            qris.detectedUrlHost?.let { MetaRow("Domain", it) }
            qris.resolvedUrl?.let { MetaRow("Tujuan Asli", it) }
            Text(
                text = "Isi QR",
                color = TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = qris.rawPayload,
                color = TextPrimary,
                fontSize = 12.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
    }

    if (qris.safetyReasons.isNotEmpty()) {
        Spacer(modifier = Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            qris.safetyReasons.take(5).forEach { reason ->
                Text(
                    text = "• $reason",
                    color = TextSecondary,
                    fontSize = 11.sp,
                    lineHeight = 14.sp
                )
            }
        }
    }

    // Analisis keamanan lanjutan dari AI (hanya mengirim teks QR/QRIS)
    val ai = qris.aiAnalysis
    if (ai != null) {
        Spacer(modifier = Modifier.height(8.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(SurfaceElevated)
                .border(
                    width = 1.dp,
                    color = when {
                        ai.isLoading -> AccentCyan.copy(alpha = 0.35f)
                        ai.level == QrisSafetyLevel.DANGEROUS -> DangerRed.copy(alpha = 0.5f)
                        ai.level == QrisSafetyLevel.CAUTION -> WarningAmber.copy(alpha = 0.45f)
                        else -> AccentEmerald.copy(alpha = 0.4f)
                    },
                    shape = RoundedCornerShape(14.dp)
                )
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (ai.isLoading) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(
                        color = AccentCyan,
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp
                    )
                    Text(
                        text = "Memeriksa potensi penipuan & phishing dengan AI...",
                        color = TextSecondary,
                        fontSize = 11.sp
                    )
                }
            } else {
                val aiColor = when (ai.level) {
                    QrisSafetyLevel.DANGEROUS -> DangerRed
                    QrisSafetyLevel.CAUTION -> WarningAmber
                    else -> AccentEmerald
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "✨ Audit AI: ${ai.level.label}",
                        color = aiColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${ai.score}/100",
                        color = aiColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = ai.summary,
                    color = TextPrimary,
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )
                ai.advice?.let {
                    Text(
                        text = "Saran: $it",
                        color = AccentCyan,
                        fontSize = 11.sp,
                        lineHeight = 14.sp
                    )
                }
            }
        }
    }

    if (qris.recommendations.isNotEmpty()) {
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Tips Aman: ${qris.recommendations.first()}",
            color = if (qris.safetyLevel == QrisSafetyLevel.DANGEROUS) DangerRed else WarningAmber.copy(alpha = 0.9f),
            fontSize = 10.sp,
            lineHeight = 13.sp,
            fontWeight = FontWeight.Medium
        )
    }

    Spacer(modifier = Modifier.height(4.dp))
    Text(
        text = "Proteksi aktif: tautan pada QR tidak pernah dibuka otomatis oleh aplikasi.",
        color = TextSecondary,
        fontSize = 10.sp
    )
}

@Composable
private fun FaceResultContent(result: FaceAnalysisResult) {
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

    Spacer(modifier = Modifier.height(8.dp))
    Text(
        text = "Fitur Search tidak aktif untuk wajah manusia demi menjaga privasi. Data tidak disimpan.",
        color = TextSecondary,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ObjectResultContent(objectResult: ObjectAnalysisResult?) {
    if (objectResult == null) {
        MetricTile(
            icon = Icons.Rounded.Category,
            label = "Objek",
            value = "Menganalisis...",
            isPlaceholder = true,
            modifier = Modifier.fillMaxWidth()
        )
        return
    }

    val pctSuffix = objectResult.primaryConfidence?.let { " (${(it * 100).roundToInt()}%)" } ?: ""
    val primaryDisplay = if (objectResult.primaryName.isNotBlank()) {
        "${objectResult.primaryName}$pctSuffix"
    } else {
        "Tidak Dikenali"
    }

    MetricTile(
        icon = if (objectResult.bookInfo != null) Icons.Rounded.MenuBook else Icons.Rounded.Category,
        label = if (objectResult.matchedBrandModel != null) "Objek & Merek/Model" else "Objek Terdeteksi",
        value = primaryDisplay,
        isPlaceholder = objectResult.primaryName == "Tidak Dikenali",
        modifier = Modifier.fillMaxWidth()
    )

    val productInfo = objectResult.productInfo
    val hasProductDetails = productInfo != null && (
        productInfo.brand != null ||
            productInfo.volume != null ||
            productInfo.producer != null ||
            productInfo.ingredients != null ||
            productInfo.bpomCode != null ||
            productInfo.description != null ||
            productInfo.notes != null
        )

    if (hasProductDetails && productInfo != null) {
        Spacer(modifier = Modifier.height(10.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(SurfaceElevated)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (objectResult.poweredByAi) Icons.Rounded.Psychology else Icons.Rounded.Category,
                    contentDescription = null,
                    tint = if (objectResult.poweredByAi) AccentEmerald else AccentCyan,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = productInfo.sourceLabel ?: "Kesimpulan Produk",
                    color = if (objectResult.poweredByAi) AccentEmerald else TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            productInfo.brand?.let { MetaRow("Merek", it) }
            productInfo.volume?.let { MetaRow("Isi / Spek", it) }
            productInfo.producer?.let { MetaRow("Diproduksi", it) }
            productInfo.ingredients?.let { MetaRow("Kandungan", it) }
            productInfo.bpomCode?.let { MetaRow("BPOM / Izin", it) }
            productInfo.description?.let {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = it,
                    color = TextPrimary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )
            }
            productInfo.notes?.let {
                Text(
                    text = "Catatan: $it",
                    color = AccentCyan,
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )
            }
        }
    }

    val bookInfo = objectResult.bookInfo
    if (bookInfo != null && (bookInfo.title != null || bookInfo.author != null || bookInfo.publisher != null)) {
        Spacer(modifier = Modifier.height(10.dp))
        BookInfoBlock(bookInfo = bookInfo)
    }

    // Selalu tampilkan teks OCR yang terbaca di dalam kotak fokus
    if (objectResult.detectedTextLines.isNotEmpty()) {
        Spacer(modifier = Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(SurfaceElevated)
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.TextFields,
                        contentDescription = null,
                        tint = AccentCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Teks Terbaca (OCR)",
                        color = TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = objectResult.detectedTextLines.take(5).joinToString(" • "),
                    color = TextPrimary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    if (objectResult.labels.size > 1) {
        Spacer(modifier = Modifier.height(10.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            objectResult.labels.take(4).forEach { label ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(SurfaceElevated)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Category,
                        contentDescription = null,
                        tint = AccentCyan,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "${label.labelId} ${(label.confidence * 100).roundToInt()}%",
                        color = TextPrimary,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }

    Spacer(modifier = Modifier.height(8.dp))
    Text(
        text = "Tekan tombol Search di bawah untuk mencari info detail objek ini di internet (hanya mengirim teks nama objek).",
        color = TextSecondary,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
}

@Composable
private fun BookInfoBlock(bookInfo: BookInfo) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(SurfaceElevated)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Rounded.MenuBook,
                contentDescription = null,
                tint = AccentCyan,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (bookInfo.isNotebookHint) "Info Buku Tulis" else "Detail Buku",
                color = TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }
        bookInfo.title?.let { MetaRow("Judul", it) }
        bookInfo.author?.let { MetaRow("Penulis", it) }
        bookInfo.publisher?.let { MetaRow("Penerbit", it) }
    }
}

@Composable
private fun MetaRow(label: String, value: String) {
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
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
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
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
