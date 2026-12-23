package com.whouare.app.ml

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import java.io.Closeable
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Menganalisis frame kamera secara real-time di memori (RAM):
 * 1. Deteksi QR / QRIS (offline ML Kit Barcode Scanning) -> detail & klasifikasi keamanan.
 * 2. Deteksi wajah (offline ML Kit) -> Umur, Jenis Kelamin, Mood.
 * 3. Jika bukan QR/wajah -> crop area tengah (sesuai kotak siku fokus di layar)
 *    lalu jalankan Deteksi Benda & Teks OCR agar bebas noise latar belakang.
 *
 * Tidak ada gambar atau hasil analisis yang disimpan ke disk.
 */
class FaceAnalyzer(
    context: Context,
    private val isFrontCameraProvider: () -> Boolean,
    private val isScanningProvider: () -> Boolean,
    private val onResult: (FaceAnalysisResult) -> Unit
) : ImageAnalysis.Analyzer, Closeable {

    private val barcodeScanner = BarcodeScanning.getClient(
        BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
            .build()
    )

    private val detector = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .setMinFaceSize(0.18f)
            .build()
    )

    private val objectAnalyzer = ObjectAnalyzer()
    private val ageGenderEstimator = AgeGenderEstimator(context.applicationContext)
    private val isProcessing = AtomicBoolean(false)
    private var lastObjectScanMs = 0L

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(imageProxy: ImageProxy) {
        if (!isScanningProvider() || isProcessing.get()) {
            imageProxy.close()
            return
        }

        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            imageProxy.close()
            return
        }

        isProcessing.set(true)
        val rotationDegrees = imageProxy.imageInfo.rotationDegrees
        val inputImage = InputImage.fromMediaImage(mediaImage, rotationDegrees)

        val frameWidth = if (rotationDegrees == 90 || rotationDegrees == 270) {
            imageProxy.height.toFloat()
        } else {
            imageProxy.width.toFloat()
        }
        val frameHeight = if (rotationDegrees == 90 || rotationDegrees == 270) {
            imageProxy.width.toFloat()
        } else {
            imageProxy.height.toFloat()
        }

        fun releaseResources(rotatedBitmap: Bitmap?, focusCrop: Bitmap?) {
            focusCrop?.let { if (it != rotatedBitmap && !it.isRecycled) it.recycle() }
            rotatedBitmap?.let { if (!it.isRecycled) it.recycle() }
            imageProxy.close()
            isProcessing.set(false)
        }

        // Langkah 1: Prioritaskan deteksi QR / QRIS terlebih dahulu
        barcodeScanner.process(inputImage)
            .addOnSuccessListener { barcodes ->
                val qrPayload = barcodes.firstNotNullOfOrNull { it.rawValue?.takeIf(String::isNotBlank) }
                if (qrPayload != null) {
                    val qrisInfo = QrisParser.parse(qrPayload)
                    onResult(
                        FaceAnalysisResult(
                            mode = ScanMode.QRIS,
                            faceDetected = false,
                            qrisInfo = qrisInfo,
                            isLocked = true,
                            stabilityProgress = 1f
                        )
                    )
                    releaseResources(null, null)
                } else {
                    analyzeFaceOrObject(
                        imageProxy = imageProxy,
                        inputImage = inputImage,
                        rotationDegrees = rotationDegrees,
                        frameWidth = frameWidth,
                        frameHeight = frameHeight,
                        onDone = ::releaseResources
                    )
                }
            }
            .addOnFailureListener {
                analyzeFaceOrObject(
                    imageProxy = imageProxy,
                    inputImage = inputImage,
                    rotationDegrees = rotationDegrees,
                    frameWidth = frameWidth,
                    frameHeight = frameHeight,
                    onDone = ::releaseResources
                )
            }
    }

    private fun analyzeFaceOrObject(
        imageProxy: ImageProxy,
        inputImage: InputImage,
        rotationDegrees: Int,
        frameWidth: Float,
        frameHeight: Float,
        onDone: (Bitmap?, Bitmap?) -> Unit
    ) {
        val rotatedBitmap: Bitmap? = runCatching {
            imageProxyToRotatedBitmap(imageProxy, rotationDegrees)
        }.getOrNull()

        var cleanupHandledByObjectScan = false
        var focusCrop: Bitmap? = null

        detector.process(inputImage)
            .addOnSuccessListener { faces ->
                val primaryFace = faces.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() }
                if (primaryFace != null) {
                    onResult(buildFaceResult(primaryFace, frameWidth, frameHeight, rotatedBitmap))
                } else {
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastObjectScanMs >= OBJECT_SCAN_INTERVAL_MS) {
                        lastObjectScanMs = now
                        cleanupHandledByObjectScan = true

                        // Crop area tengah sesuai kotak siku fokus agar OCR & label lebih akurat
                        focusCrop = rotatedBitmap?.let(::cropFocusRegion)
                        val objectInputImage = if (focusCrop != null) {
                            InputImage.fromBitmap(focusCrop!!, 0)
                        } else {
                            inputImage
                        }

                        objectAnalyzer.analyze(objectInputImage) { objectResult ->
                            onResult(
                                FaceAnalysisResult(
                                    mode = ScanMode.OBJECT,
                                    faceDetected = false,
                                    age = AgeResult(modelAvailable = ageGenderEstimator.isAgeModelLoaded),
                                    gender = GenderResult(
                                        GenderLabel.UNKNOWN,
                                        modelAvailable = ageGenderEstimator.isGenderModelLoaded
                                    ),
                                    objectResult = objectResult
                                )
                            )
                            onDone(rotatedBitmap, focusCrop)
                        }
                    }
                }
            }
            .addOnFailureListener {
                onResult(
                    FaceAnalysisResult(
                        mode = ScanMode.SEARCHING,
                        faceDetected = false,
                        age = AgeResult(modelAvailable = ageGenderEstimator.isAgeModelLoaded),
                        gender = GenderResult(
                            GenderLabel.UNKNOWN,
                            modelAvailable = ageGenderEstimator.isGenderModelLoaded
                        )
                    )
                )
            }
            .addOnCompleteListener {
                if (!cleanupHandledByObjectScan) {
                    onDone(rotatedBitmap, focusCrop)
                }
            }
    }

    /**
     * Memotong area fokus tengah (sekitar 74% lebar x 52% tinggi)
     * agar teks latar belakang dan objek lain di luar kotak siku fokus tidak mengacaukan hasil.
     */
    private fun cropFocusRegion(bitmap: Bitmap): Bitmap? {
        val cropW = (bitmap.width * FOCUS_WIDTH_RATIO).toInt().coerceAtLeast(1)
        val cropH = (bitmap.height * FOCUS_HEIGHT_RATIO).toInt().coerceAtLeast(1)
        val left = ((bitmap.width - cropW) / 2).coerceIn(0, bitmap.width - 1)
        val top = ((bitmap.height - cropH) * 0.42f).toInt().coerceIn(0, bitmap.height - 1)
        val safeW = cropW.coerceAtMost(bitmap.width - left)
        val safeH = cropH.coerceAtMost(bitmap.height - top)
        if (safeW < 32 || safeH < 32) return null
        return runCatching { Bitmap.createBitmap(bitmap, left, top, safeW, safeH) }.getOrNull()
    }

    private fun buildFaceResult(
        face: Face,
        frameWidth: Float,
        frameHeight: Float,
        rotatedBitmap: Bitmap?
    ): FaceAnalysisResult {
        val mood = MoodClassifier.classify(
            smilingProbability = face.smilingProbability,
            leftEyeOpenProbability = face.leftEyeOpenProbability,
            rightEyeOpenProbability = face.rightEyeOpenProbability
        )

        val (ageResult, genderResult) = if (rotatedBitmap != null) {
            ageGenderEstimator.estimate(rotatedBitmap, face.boundingBox)
        } else {
            AgeResult(modelAvailable = false) to
                GenderResult(GenderLabel.UNKNOWN, modelAvailable = false)
        }

        val box = face.boundingBox
        val isMirrored = isFrontCameraProvider()
        val rawLeft = (box.left / frameWidth).coerceIn(0f, 1f)
        val rawRight = (box.right / frameWidth).coerceIn(0f, 1f)

        val normalizedRect = NormalizedRect(
            left = if (isMirrored) 1f - rawRight else rawLeft,
            top = (box.top / frameHeight).coerceIn(0f, 1f),
            right = if (isMirrored) 1f - rawLeft else rawRight,
            bottom = (box.bottom / frameHeight).coerceIn(0f, 1f)
        )

        return FaceAnalysisResult(
            mode = ScanMode.FACE,
            faceDetected = true,
            boundingBox = normalizedRect,
            age = ageResult,
            gender = genderResult,
            mood = mood,
            objectResult = null
        )
    }

    private fun imageProxyToRotatedBitmap(imageProxy: ImageProxy, rotationDegrees: Int): Bitmap {
        val baseBitmap = imageProxy.toBitmap()
        if (rotationDegrees == 0) return baseBitmap
        val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
        val rotated = Bitmap.createBitmap(
            baseBitmap, 0, 0, baseBitmap.width, baseBitmap.height, matrix, true
        )
        if (rotated != baseBitmap && !baseBitmap.isRecycled) {
            baseBitmap.recycle()
        }
        return rotated
    }

    override fun close() {
        barcodeScanner.close()
        detector.close()
        objectAnalyzer.close()
        ageGenderEstimator.close()
    }

    companion object {
        private const val OBJECT_SCAN_INTERVAL_MS = 450L
        private const val FOCUS_WIDTH_RATIO = 0.74f
        private const val FOCUS_HEIGHT_RATIO = 0.52f
    }
}
