package com.whouare.app.ml

/**
 * Mode analisis aktif berdasarkan hasil deteksi kamera.
 */
enum class ScanMode {
    SEARCHING,
    FACE,
    OBJECT
}

/**
 * Representasi kotak wajah dalam koordinat ternormalisasi [0..1]
 * relatif terhadap ukuran frame tampilan.
 */
data class NormalizedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

enum class MoodType(val label: String, val emoji: String) {
    HAPPY("Senang", "😊"),
    RELAXED("Cukup Senang", "🙂"),
    NEUTRAL("Netral", "😐"),
    SAD("Kurang Bersemangat", "🙁"),
    TIRED("Mengantuk / Berkedip", "😴"),
    UNKNOWN("Tidak Terdeteksi", "❓")
}

data class MoodResult(
    val type: MoodType,
    val confidence: Float? = null,
    val smilingProbability: Float? = null,
    val eyesOpenAverage: Float? = null
)

enum class GenderLabel(val displayName: String) {
    MALE("Laki-laki"),
    FEMALE("Perempuan"),
    UNKNOWN("Tidak diketahui")
}

data class GenderResult(
    val label: GenderLabel,
    val confidence: Float? = null,
    val modelAvailable: Boolean = true
)

data class AgeResult(
    val estimatedYears: Int? = null,
    val rangeLabel: String? = null,
    val modelAvailable: Boolean = true
)

/**
 * Label benda hasil ML Kit Image Labeling (offline).
 */
data class ObjectLabel(
    val labelId: String,
    val originalLabel: String,
    val confidence: Float
)

/**
 * Informasi buku yang diekstrak secara heuristik dari teks OCR pada sampul/halaman.
 */
data class BookInfo(
    val title: String? = null,
    val author: String? = null,
    val publisher: String? = null,
    val isNotebookHint: Boolean = false
)

/**
 * Hasil deteksi benda, kendaraan, atau buku saat tidak ada wajah yang terdeteksi.
 */
data class ObjectAnalysisResult(
    val primaryName: String = "",
    val primaryConfidence: Float? = null,
    val labels: List<ObjectLabel> = emptyList(),
    val matchedBrandModel: String? = null,
    val bookInfo: BookInfo? = null,
    val detectedTextLines: List<String> = emptyList()
)

/**
 * Hasil analisis sementara di memori (RAM).
 * Tidak pernah disimpan ke penyimpanan lokal maupun dikirim ke internet.
 */
data class FaceAnalysisResult(
    val mode: ScanMode = ScanMode.SEARCHING,
    val faceDetected: Boolean = false,
    val boundingBox: NormalizedRect? = null,
    val age: AgeResult = AgeResult(modelAvailable = false),
    val gender: GenderResult = GenderResult(GenderLabel.UNKNOWN, modelAvailable = false),
    val mood: MoodResult = MoodResult(MoodType.UNKNOWN),
    val objectResult: ObjectAnalysisResult? = null,
    val isLocked: Boolean = false,
    val stabilityProgress: Float = 0f
)
