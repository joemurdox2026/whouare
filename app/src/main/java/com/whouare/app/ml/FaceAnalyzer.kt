package com.whouare.app.ml

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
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
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Snapshot produk non-manusia di RAM saat pengguna mengetuk tombol jepret Google Lens.
 */
data class ProductCapturePayload(
    val previewBitmap: Bitmap?,
    val jpegBytes: ByteArray?,
    val detectedBarcode: String? = null,
    val detectedBarcodeFormat: String? = null,
    val detectedQrPayload: String? = null,
    val offlineFallback: ObjectAnalysisResult? = null
)

/**
 * Analyzer kamera multi-mode ala Google Lens:
 * - CaptureMode.PRODUCT : jepret sekali -> cek barcode/QR -> kirim snapshot fokus ke Vision AI
 *                         atau fallback ML Kit + OCR (non-manusia saja).
 * - CaptureMode.QRIS    : scan cepat QR / QRIS offline + cek keamanan CRC-16.
 * - CaptureMode.FACE    : scan wajah 100% offline (Umur, Jenis Kelamin, Mood).
 */
class FaceAnalyzer(
    context: Context,
    private val captureModeProvider: () -> CaptureMode,
    private val isFrontCameraProvider: () -> Boolean,
    private val isScanningProvider: () -> Boolean,
    private val onProductCaptured: (ProductCapturePayload) -> Unit = {},
    private val onResult: (FaceAnalysisResult) -> Unit
) : ImageAnalysis.Analyzer, Closeable {

    private val qrScanner = BarcodeScanning.getClient(
        BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
            .build()
    )

    private val allBarcodeScanner = BarcodeScanning.getClient(
        BarcodeScannerOptions.Builder()
            .setBarcodeFormats(
                Barcode.FORMAT_QR_CODE,
                Barcode.FORMAT_EAN_13,
                Barcode.FORMAT_EAN_8,
                Barcode.FORMAT_UPC_A,
                Barcode.FORMAT_UPC_E,
                Barcode.FORMAT_CODE_128
            )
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
    private val productCaptureRequested = AtomicBoolean(false)

    fun requestProductCapture() {
        productCaptureRequested.set(true)
    }

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(imageProxy: ImageProxy) {
        val mode = captureModeProvider()
        val isSingleShotMode = mode == CaptureMode.PRODUCT ||
            mode == CaptureMode.ASK_ME ||
            mode == CaptureMode.CODE ||
            mode == CaptureMode.BUILDING
        val shouldCaptureSnapshot = isSingleShotMode && productCaptureRequested.get()
        if (!shouldCaptureSnapshot && !isScanningProvider()) {
            imageProxy.close()
            return
        }
        if (isProcessing.get()) {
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

        when (mode) {
            CaptureMode.PRODUCT, CaptureMode.ASK_ME, CaptureMode.CODE, CaptureMode.BUILDING -> {
                if (productCaptureRequested.compareAndSet(true, false)) {
                    handleSingleProductCapture(
                        imageProxy = imageProxy,
                        inputImage = inputImage,
                        rotationDegrees = rotationDegrees,
                        isCodeMode = mode == CaptureMode.ASK_ME || mode == CaptureMode.CODE || mode == CaptureMode.BUILDING
                    )
                } else {
                    imageProxy.close()
                    isProcessing.set(false)
                }
            }
            CaptureMode.QRIS -> handleQrisScan(imageProxy, inputImage)
            CaptureMode.FACE -> handleFaceScan(imageProxy, inputImage, rotationDegrees)
        }
    }

    private fun handleSingleProductCapture(
        imageProxy: ImageProxy,
        inputImage: InputImage,
        rotationDegrees: Int,
        isCodeMode: Boolean = false
    ) {
        val rotatedBitmap = runCatching {
            imageProxyToRotatedBitmap(imageProxy, rotationDegrees)
        }.getOrNull()

        val focusCrop = rotatedBitmap?.let {
            cropFocusRegion(
                bitmap = it,
                widthRatio = if (isCodeMode) CODE_WIDTH_RATIO else FOCUS_WIDTH_RATIO,
                heightRatio = if (isCodeMode) CODE_HEIGHT_RATIO else FOCUS_HEIGHT_RATIO
            )
        }
        if (rotatedBitmap != null && focusCrop !== rotatedBitmap && !rotatedBitmap.isRecycled) {
            rotatedBitmap.recycle()
        }

        val jpegBytes = focusCrop?.let {
            encodeSnapshotJpeg(it, maxDim = if (isCodeMode) 1280 else 960, quality = if (isCodeMode) 88 else 85)
        }
        val previewCopy = focusCrop?.let { crop ->
            runCatching {
                val maxPrev = 360
                val scale = if (maxOf(crop.width, crop.height) > maxPrev) {
                    maxPrev.toFloat() / maxOf(crop.width, crop.height).toFloat()
                } else 1f
                Bitmap.createScaledBitmap(
                    crop,
                    (crop.width * scale).toInt().coerceAtLeast(1),
                    (crop.height * scale).toInt().coerceAtLeast(1),
                    true
                )
            }.getOrNull()
        }

        val scanInput = if (focusCrop != null) InputImage.fromBitmap(focusCrop, 0) else inputImage

        fun finish(payload: ProductCapturePayload) {
            focusCrop?.let { if (!it.isRecycled) it.recycle() }
            imageProxy.close()
            isProcessing.set(false)
            onProductCaptured(payload)
        }

        if (isCodeMode) {
            objectAnalyzer.analyze(scanInput) { fallbackObj ->
                finish(
                    ProductCapturePayload(
                        previewBitmap = previewCopy,
                        jpegBytes = jpegBytes,
                        offlineFallback = fallbackObj
                    )
                )
            }
            return
        }

        // Cek Barcode/QR terlebih dahulu pada gambar yang dijepret
        allBarcodeScanner.process(scanInput)
            .addOnSuccessListener { barcodes ->
                val detected = barcodes.firstOrNull { !it.rawValue.isNullOrBlank() }
                if (detected != null) {
                    val value = detected.rawValue!!.trim()
                    if (detected.format == Barcode.FORMAT_QR_CODE) {
                        finish(
                            ProductCapturePayload(
                                previewBitmap = previewCopy,
                                jpegBytes = jpegBytes,
                                detectedQrPayload = value
                            )
                        )
                    } else {
                        val fmt = when (detected.format) {
                            Barcode.FORMAT_EAN_13 -> "EAN-13"
                            Barcode.FORMAT_EAN_8 -> "EAN-8"
                            Barcode.FORMAT_UPC_A -> "UPC-A"
                            Barcode.FORMAT_UPC_E -> "UPC-E"
                            Barcode.FORMAT_CODE_128 -> "Code-128"
                            else -> "Barcode"
                        }
                        finish(
                            ProductCapturePayload(
                                previewBitmap = previewCopy,
                                jpegBytes = jpegBytes,
                                detectedBarcode = value,
                                detectedBarcodeFormat = fmt
                            )
                        )
                    }
                } else {
                    // Jalankan fallback ML Kit + OCR pada crop yang sama untuk kasus offline / tanpa API key
                    objectAnalyzer.analyze(scanInput) { fallbackObj ->
                        finish(
                            ProductCapturePayload(
                                previewBitmap = previewCopy,
                                jpegBytes = jpegBytes,
                                offlineFallback = fallbackObj
                            )
                        )
                    }
                }
            }
            .addOnFailureListener {
                objectAnalyzer.analyze(scanInput) { fallbackObj ->
                    finish(
                        ProductCapturePayload(
                            previewBitmap = previewCopy,
                            jpegBytes = jpegBytes,
                            offlineFallback = fallbackObj
                        )
                    )
                }
            }
    }

    private fun handleQrisScan(imageProxy: ImageProxy, inputImage: InputImage) {
        qrScanner.process(inputImage)
            .addOnSuccessListener { barcodes ->
                val qrValue = barcodes.firstNotNullOfOrNull { it.rawValue?.takeIf(String::isNotBlank) }
                if (qrValue != null) {
                    val info = QrisParser.parse(qrValue)
                    onResult(
                        FaceAnalysisResult(
                            mode = ScanMode.QRIS,
                            qrisInfo = info,
                            isLocked = true,
                            stabilityProgress = 1f
                        )
                    )
                }
            }
            .addOnCompleteListener {
                imageProxy.close()
                isProcessing.set(false)
            }
    }

    private fun handleFaceScan(
        imageProxy: ImageProxy,
        inputImage: InputImage,
        rotationDegrees: Int
    ) {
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

        val rotatedBitmap = if (ageGenderEstimator.isAgeModelLoaded || ageGenderEstimator.isGenderModelLoaded) {
            runCatching { imageProxyToRotatedBitmap(imageProxy, rotationDegrees) }.getOrNull()
        } else null

        detector.process(inputImage)
            .addOnSuccessListener { faces ->
                val primaryFace = faces.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() }
                if (primaryFace != null) {
                    onResult(buildFaceResult(primaryFace, frameWidth, frameHeight, rotatedBitmap))
                } else {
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
            }
            .addOnCompleteListener {
                rotatedBitmap?.let { if (!it.isRecycled) it.recycle() }
                imageProxy.close()
                isProcessing.set(false)
            }
    }

    private fun cropFocusRegion(
        bitmap: Bitmap,
        widthRatio: Float = FOCUS_WIDTH_RATIO,
        heightRatio: Float = FOCUS_HEIGHT_RATIO
    ): Bitmap? {
        val cropW = (bitmap.width * widthRatio).toInt().coerceAtLeast(1)
        val cropH = (bitmap.height * heightRatio).toInt().coerceAtLeast(1)
        val left = ((bitmap.width - cropW) / 2).coerceIn(0, bitmap.width - 1)
        val top = ((bitmap.height - cropH) * 0.40f).toInt().coerceIn(0, bitmap.height - 1)
        val safeW = cropW.coerceAtMost(bitmap.width - left)
        val safeH = cropH.coerceAtMost(bitmap.height - top)
        if (safeW < 32 || safeH < 32) return null
        return runCatching { Bitmap.createBitmap(bitmap, left, top, safeW, safeH) }.getOrNull()
    }

    private fun encodeSnapshotJpeg(bitmap: Bitmap, maxDim: Int = 960, quality: Int = 85): ByteArray? {
        return runCatching {
            val scale = if (maxOf(bitmap.width, bitmap.height) > maxDim) {
                maxDim.toFloat() / maxOf(bitmap.width, bitmap.height).toFloat()
            } else 1f
            val target = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * scale).toInt().coerceAtLeast(1),
                    (bitmap.height * scale).toInt().coerceAtLeast(1),
                    true
                )
            } else bitmap
            val out = ByteArrayOutputStream()
            target.compress(Bitmap.CompressFormat.JPEG, quality, out)
            if (target !== bitmap && !target.isRecycled) {
                target.recycle()
            }
            out.toByteArray()
        }.getOrNull()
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
            mood = mood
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
        qrScanner.close()
        allBarcodeScanner.close()
        detector.close()
        objectAnalyzer.close()
        ageGenderEstimator.close()
    }

    companion object {
        private const val FOCUS_WIDTH_RATIO = 0.78f
        private const val FOCUS_HEIGHT_RATIO = 0.56f
        private const val CODE_WIDTH_RATIO = 0.90f
        private const val CODE_HEIGHT_RATIO = 0.48f
    }
}
