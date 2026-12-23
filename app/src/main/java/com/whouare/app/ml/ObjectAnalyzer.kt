package com.whouare.app.ml

import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.Closeable
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * Menganalisis benda dan teks secara offline menggunakan:
 * - ML Kit Image Labeling (kategori benda umum: mobil, motor, buku, dll.)
 * - ML Kit Text Recognition (merek/model kendaraan, judul, penulis, penerbit buku)
 */
class ObjectAnalyzer : Closeable {

    private val imageLabeler = ImageLabeling.getClient(
        ImageLabelerOptions.Builder()
            .setConfidenceThreshold(0.50f)
            .build()
    )

    private val textRecognizer = TextRecognition.getClient(
        TextRecognizerOptions.DEFAULT_OPTIONS
    )

    fun analyze(
        inputImage: InputImage,
        onComplete: (ObjectAnalysisResult) -> Unit
    ) {
        val pending = AtomicInteger(2)
        val labelsRef = AtomicReference<List<Pair<String, Float>>>(emptyList())
        val linesRef = AtomicReference<List<String>>(emptyList())

        fun finishOne() {
            if (pending.decrementAndGet() == 0) {
                val parsed = ObjectTextParser.buildObjectResult(
                    rawLabels = labelsRef.get(),
                    recognizedLines = linesRef.get()
                )
                onComplete(parsed)
            }
        }

        imageLabeler.process(inputImage)
            .addOnSuccessListener { labels ->
                labelsRef.set(labels.map { it.text to it.confidence })
            }
            .addOnCompleteListener {
                finishOne()
            }

        textRecognizer.process(inputImage)
            .addOnSuccessListener { visionText ->
                val lines = visionText.textBlocks.flatMap { block ->
                    block.lines.map { it.text }
                }
                linesRef.set(lines)
            }
            .addOnCompleteListener {
                finishOne()
            }
    }

    override fun close() {
        imageLabeler.close()
        textRecognizer.close()
    }
}
