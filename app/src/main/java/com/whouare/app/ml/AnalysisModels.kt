package com.whouare.app.ml

/**
 * Mode kamera pilihan pengguna ala Google Lens.
 */
enum class CaptureMode(val label: String) {
    PRODUCT("Product"),
    ASK_ME("Ask Me"),
    QRIS("QRIS & QR"),
    FACE("Face Scan"),
    CODE("Code & SQL"),
    BUILDING("Building")
}

/**
 * Mode analisis aktif berdasarkan hasil deteksi kamera.
 */
enum class ScanMode {
    SEARCHING,
    FACE,
    OBJECT,
    QRIS,
    BARCODE
}

/**
 * Klasifikasi keamanan struktural hasil pemeriksaan QRIS / QR secara offline.
 */
enum class QrisSafetyLevel(val label: String) {
    SAFE("Aman (Struktur Valid)"),
    CAUTION("Perlu Waspada"),
    DANGEROUS("Berbahaya"),
    INFO("QR Non-QRIS")
}

/**
 * Hasil pemeriksaan keamanan tambahan dari AI untuk payload teks QR/QRIS saja.
 */
data class QrisAiAnalysis(
    val level: QrisSafetyLevel,
    val score: Int,
    val summary: String,
    val indicators: List<String> = emptyList(),
    val advice: String? = null,
    val isLoading: Boolean = false
)

/**
 * Detail lengkap hasil parsing QRIS (standar EMVCo TLV) atau QR umum.
 */
data class QrisInfo(
    val rawPayload: String,
    val isQris: Boolean,
    val safetyLevel: QrisSafetyLevel,
    val riskScore: Int = 0, // 0 (sangat aman) .. 100 (sangat berbahaya)
    val safetyReasons: List<String> = emptyList(),
    val recommendations: List<String> = emptyList(),
    val merchantName: String? = null,
    val merchantCity: String? = null,
    val nmid: String? = null,
    val merchantId: String? = null,
    val qrType: String? = null, // "Statis" / "Dinamis"
    val currency: String? = null,
    val amount: String? = null,
    val countryCode: String? = null,
    val mcc: String? = null,
    val postalCode: String? = null,
    val crcValid: Boolean? = null,
    val crcValue: String? = null,
    val billNumber: String? = null,
    val terminalId: String? = null,
    val providerHint: String? = null,
    val detectedUrlHost: String? = null,
    val resolvedUrl: String? = null,
    val aiAnalysis: QrisAiAnalysis? = null
)

/**
 * Informasi produk hasil scan barcode (EAN-13 / UPC / ISBN) dari Open Food Facts / Open Library.
 */
data class BarcodeProductInfo(
    val barcode: String,
    val formatLabel: String = "Barcode",
    val productName: String? = null,
    val brand: String? = null,
    val quantity: String? = null,
    val category: String? = null,
    val manufacturer: String? = null,
    val ingredients: String? = null,
    val nutriScore: String? = null,
    val allergens: String? = null,
    val source: String? = null,
    val isLoading: Boolean = false,
    val notFoundMessage: String? = null
)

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
 * Informasi produk yang diekstrak secara offline dari label kemasan / OCR
 * atau secara akurat melalui Cloud Vision AI (Gemini).
 */
data class ProductInfo(
    val productType: String? = null,
    val brand: String? = null,
    val volume: String? = null,
    val producer: String? = null,
    val ingredients: String? = null,
    val bpomCode: String? = null,
    val description: String? = null,
    val notes: String? = null,
    val sourceLabel: String? = null,
    val suggestedSearchQuery: String? = null
)

/**
 * Hasil deteksi benda, kendaraan, produk, atau buku saat tidak ada wajah yang terdeteksi.
 */
data class ObjectAnalysisResult(
    val primaryName: String = "",
    val primaryConfidence: Float? = null,
    val labels: List<ObjectLabel> = emptyList(),
    val matchedBrandModel: String? = null,
    val bookInfo: BookInfo? = null,
    val productInfo: ProductInfo? = null,
    val detectedTextLines: List<String> = emptyList(),
    val poweredByAi: Boolean = false
)

/**
 * Hasil analisis sementara di memori (RAM).
 * Tidak pernah disimpan ke penyimpanan lokal maupun dikirim ke internet (kecuali
 * fitur Search / Vision AI untuk objek non-manusia).
 */
data class FaceAnalysisResult(
    val mode: ScanMode = ScanMode.SEARCHING,
    val faceDetected: Boolean = false,
    val boundingBox: NormalizedRect? = null,
    val age: AgeResult = AgeResult(modelAvailable = false),
    val gender: GenderResult = GenderResult(GenderLabel.UNKNOWN, modelAvailable = false),
    val mood: MoodResult = MoodResult(MoodType.UNKNOWN),
    val objectResult: ObjectAnalysisResult? = null,
    val qrisInfo: QrisInfo? = null,
    val barcodeInfo: BarcodeProductInfo? = null,
    val isLocked: Boolean = false,
    val stabilityProgress: Float = 0f
)
