package com.whouare.app.ml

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
 * Hasil analisis sementara di memori (RAM).
 * Tidak pernah disimpan ke penyimpanan lokal maupun dikirim ke internet.
 */
data class FaceAnalysisResult(
    val faceDetected: Boolean = false,
    val boundingBox: NormalizedRect? = null,
    val age: AgeResult = AgeResult(modelAvailable = false),
    val gender: GenderResult = GenderResult(GenderLabel.UNKNOWN, modelAvailable = false),
    val mood: MoodResult = MoodResult(MoodType.UNKNOWN)
)
