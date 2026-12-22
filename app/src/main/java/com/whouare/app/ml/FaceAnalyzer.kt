package com.whouare.app.ml

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import java.io.Closeable
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Menganalisis frame kamera secara real-time di memori (RAM) menggunakan
 * ML Kit Face Detection (offline) dan AgeGenderEstimator (opsional TFLite).
 *
 * Tidak ada gambar atau hasil analisis yang disimpan ke disk.
 */
class FaceAnalyzer(
    context: Context,
    private val isFrontCameraProvider: () -> Boolean,
    private val isPausedProvider: () -> Boolean,
    private val onResult: (FaceAnalysisResult) -> Unit
) : ImageAnalysis.Analyzer, Closeable {

    private val detector = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .setMinFaceSize(0.18f)
            .build()
    )

    private val ageGenderEstimator = AgeGenderEstimator(context.applicationContext)
    private val isProcessing = AtomicBoolean(false)

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(imageProxy: ImageProxy) {
        if (isPausedProvider() || isProcessing.get()) {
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

        // Dimensi frame setelah memperhitungkan rotasi tampilan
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

        // Konversi bitmap hanya jika model TFLite umur/jenis kelamin tersedia
        val needsBitmap = ageGenderEstimator.isAgeModelLoaded || ageGenderEstimator.isGenderModelLoaded
        val rotatedBitmap: Bitmap? = if (needsBitmap) {
            runCatching { imageProxyToRotatedBitmap(imageProxy, rotationDegrees) }.getOrNull()
        } else {
            null
        }

        detector.process(inputImage)
            .addOnSuccessListener { faces ->
                val primaryFace = faces.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() }
                if (primaryFace == null) {
                    onResult(
                        FaceAnalysisResult(
                            faceDetected = false,
                            age = AgeResult(modelAvailable = ageGenderEstimator.isAgeModelLoaded),
                            gender = GenderResult(
                                GenderLabel.UNKNOWN,
                                modelAvailable = ageGenderEstimator.isGenderModelLoaded
                            )
                        )
                    )
                } else {
                    onResult(buildResult(primaryFace, frameWidth, frameHeight, rotatedBitmap))
                }
            }
            .addOnFailureListener {
                onResult(
                    FaceAnalysisResult(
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
                rotatedBitmap?.let { if (!it.isRecycled) it.recycle() }
                imageProxy.close()
                isProcessing.set(false)
            }
    }

    private fun buildResult(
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
        detector.close()
        ageGenderEstimator.close()
    }
}
