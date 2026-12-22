package com.whouare.app.ml

import android.content.Context
import android.content.res.AssetFileDescriptor
import android.graphics.Bitmap
import android.graphics.Rect
import org.tensorflow.lite.Interpreter
import java.io.Closeable
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel

/**
 * Estimator umur dan jenis kelamin on-device berbasis TensorFlow Lite.
 *
 * Mencari file opsional di app/src/main/assets/:
 * - age_model.tflite    : input [1, 200, 200, 3] float32 (0..1), output [1, 1] float32
 * - gender_model.tflite : input [1, 128, 128, 3] float32 (0..1), output [1, 2] float32 [L, P]
 *
 * Semua pemrosesan dilakukan di RAM dan bitmap crop langsung di-recycle setelah inferensi.
 */
class AgeGenderEstimator(context: Context) : Closeable {

    private var ageInterpreter: Interpreter? = null
    private var genderInterpreter: Interpreter? = null

    val isAgeModelLoaded: Boolean
        get() = ageInterpreter != null

    val isGenderModelLoaded: Boolean
        get() = genderInterpreter != null

    init {
        ageInterpreter = loadModel(context, AGE_MODEL_FILE)
        genderInterpreter = loadModel(context, GENDER_MODEL_FILE)
    }

    private fun loadModel(context: Context, assetName: String): Interpreter? {
        return try {
            val mapped = mapAssetFile(context, assetName)
            val options = Interpreter.Options().apply {
                numThreads = 2
            }
            Interpreter(mapped, options)
        } catch (_: Exception) {
            // File model belum tersedia di assets/ — fallback aman tanpa crash
            null
        }
    }

    private fun mapAssetFile(context: Context, assetName: String): MappedByteBuffer {
        val afd: AssetFileDescriptor = context.assets.openFd(assetName)
        FileInputStream(afd.fileDescriptor).use { inputStream ->
            val fileChannel = inputStream.channel
            return fileChannel.map(
                FileChannel.MapMode.READ_ONLY,
                afd.startOffset,
                afd.declaredLength
            )
        }
    }

    fun estimate(sourceFrame: Bitmap, faceRect: Rect): Pair<AgeResult, GenderResult> {
        if (!isAgeModelLoaded && !isGenderModelLoaded) {
            return AgeResult(modelAvailable = false) to
                GenderResult(GenderLabel.UNKNOWN, modelAvailable = false)
        }

        val cropped = cropFaceSafely(sourceFrame, faceRect) ?: return (
            AgeResult(modelAvailable = isAgeModelLoaded) to
                GenderResult(GenderLabel.UNKNOWN, modelAvailable = isGenderModelLoaded)
            )

        return try {
            val ageResult = ageInterpreter?.let { predictAge(it, cropped) }
                ?: AgeResult(modelAvailable = false)
            val genderResult = genderInterpreter?.let { predictGender(it, cropped) }
                ?: GenderResult(GenderLabel.UNKNOWN, modelAvailable = false)
            ageResult to genderResult
        } finally {
            if (cropped != sourceFrame && !cropped.isRecycled) {
                cropped.recycle()
            }
        }
    }

    private fun predictAge(interpreter: Interpreter, faceBitmap: Bitmap): AgeResult {
        val resized = Bitmap.createScaledBitmap(faceBitmap, AGE_INPUT_SIZE, AGE_INPUT_SIZE, true)
        return try {
            val inputBuffer = bitmapToNormalizedBuffer(resized, AGE_INPUT_SIZE)
            val output = Array(1) { FloatArray(1) }
            interpreter.run(inputBuffer, output)
            val rawAge = output[0][0] * AGE_SCALE_FACTOR
            val (years, rangeLabel) = MoodClassifier.formatAgeRange(rawAge)
            AgeResult(
                estimatedYears = years,
                rangeLabel = rangeLabel,
                modelAvailable = true
            )
        } finally {
            if (resized != faceBitmap && !resized.isRecycled) {
                resized.recycle()
            }
        }
    }

    private fun predictGender(interpreter: Interpreter, faceBitmap: Bitmap): GenderResult {
        val resized = Bitmap.createScaledBitmap(faceBitmap, GENDER_INPUT_SIZE, GENDER_INPUT_SIZE, true)
        return try {
            val inputBuffer = bitmapToNormalizedBuffer(resized, GENDER_INPUT_SIZE)
            val output = Array(1) { FloatArray(2) }
            interpreter.run(inputBuffer, output)
            val maleProb = output[0][0]
            val femaleProb = output[0][1]
            val isMale = maleProb >= femaleProb
            GenderResult(
                label = if (isMale) GenderLabel.MALE else GenderLabel.FEMALE,
                confidence = (if (isMale) maleProb else femaleProb).coerceIn(0f, 1f),
                modelAvailable = true
            )
        } finally {
            if (resized != faceBitmap && !resized.isRecycled) {
                resized.recycle()
            }
        }
    }

    private fun bitmapToNormalizedBuffer(bitmap: Bitmap, size: Int): ByteBuffer {
        val buffer = ByteBuffer.allocateDirect(4 * size * size * 3).apply {
            order(ByteOrder.nativeOrder())
        }
        val pixels = IntArray(size * size)
        bitmap.getPixels(pixels, 0, size, 0, 0, size, size)
        for (pixel in pixels) {
            val r = ((pixel shr 16) and 0xFF) / 255.0f
            val g = ((pixel shr 8) and 0xFF) / 255.0f
            val b = (pixel and 0xFF) / 255.0f
            buffer.putFloat(r)
            buffer.putFloat(g)
            buffer.putFloat(b)
        }
        buffer.rewind()
        return buffer
    }

    private fun cropFaceSafely(bitmap: Bitmap, rect: Rect): Bitmap? {
        val padX = (rect.width() * 0.15f).toInt()
        val padY = (rect.height() * 0.15f).toInt()
        val left = (rect.left - padX).coerceIn(0, bitmap.width - 1)
        val top = (rect.top - padY).coerceIn(0, bitmap.height - 1)
        val right = (rect.right + padX).coerceIn(left + 1, bitmap.width)
        val bottom = (rect.bottom + padY).coerceIn(top + 1, bitmap.height)
        val width = right - left
        val height = bottom - top
        if (width < 20 || height < 20) return null
        return Bitmap.createBitmap(bitmap, left, top, width, height)
    }

    override fun close() {
        ageInterpreter?.close()
        genderInterpreter?.close()
        ageInterpreter = null
        genderInterpreter = null
    }

    companion object {
        const val AGE_MODEL_FILE = "age_model.tflite"
        const val GENDER_MODEL_FILE = "gender_model.tflite"
        private const val AGE_INPUT_SIZE = 200
        private const val GENDER_INPUT_SIZE = 128
        // Output model UTKFace dinormalisasi (0..1], dikali 116 agar kembali ke satuan tahun
        private const val AGE_SCALE_FACTOR = 116f
    }
}
