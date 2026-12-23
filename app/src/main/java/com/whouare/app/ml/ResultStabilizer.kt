package com.whouare.app.ml

import kotlin.math.roundToInt

/**
 * Menstabilkan hasil pemindaian kamera selama beberapa frame pengamatan,
 * lalu otomatis mengunci hasil yang paling konsisten (median umur, voting mayoritas
 * jenis kelamin / mood / benda) tanpa meminta pengguna menekan tombol.
 *
 * Jika objek atau wajah berganti (atau keluar dari kamera), pengunci akan
 * terbuka otomatis untuk mengamati target baru.
 */
class ResultStabilizer(
    private val faceSamplesToLock: Int = 8,
    private val objectSamplesToLock: Int = 4,
    private val switchFramesToUnlock: Int = 3
) {
    private var activeMode: ScanMode = ScanMode.SEARCHING
    private val faceSamples = mutableListOf<FaceAnalysisResult>()
    private val objectSamples = mutableListOf<ObjectAnalysisResult>()
    private var lockedResult: FaceAnalysisResult? = null
    private var mismatchCount = 0

    fun reset() {
        activeMode = ScanMode.SEARCHING
        faceSamples.clear()
        objectSamples.clear()
        lockedResult = null
        mismatchCount = 0
    }

    fun update(raw: FaceAnalysisResult): FaceAnalysisResult {
        if ((raw.mode == ScanMode.QRIS && raw.qrisInfo != null) ||
            (raw.mode == ScanMode.BARCODE && raw.barcodeInfo != null)
        ) {
            val locked = raw.copy(isLocked = true, stabilityProgress = 1f)
            lockedResult = locked
            activeMode = raw.mode
            mismatchCount = 0
            return locked
        }

        if (raw.mode == ScanMode.SEARCHING) {
            mismatchCount++
            val currentLocked = lockedResult
            if (currentLocked != null && mismatchCount < switchFramesToUnlock) {
                return currentLocked
            }
            reset()
            return raw
        }

        // Jika sudah terkunci, pertahankan hasil stabil kecuali target benar-benar berubah
        val currentLocked = lockedResult
        if (currentLocked != null) {
            val isSameTarget = when {
                raw.mode != currentLocked.mode -> false
                raw.mode == ScanMode.OBJECT -> {
                    val lockedName = currentLocked.objectResult?.primaryName.orEmpty()
                    val incomingName = raw.objectResult?.primaryName.orEmpty()
                    incomingName.equals(lockedName, ignoreCase = true) ||
                        incomingName == "Tidak Dikenali"
                }
                else -> true
            }

            if (isSameTarget) {
                mismatchCount = 0
                // Hanya perbarui posisi kotak wajah agar bingkai tetap mengikuti wajah
                return if (raw.mode == ScanMode.FACE) {
                    currentLocked.copy(boundingBox = raw.boundingBox)
                } else {
                    currentLocked
                }
            } else {
                mismatchCount++
                if (mismatchCount < switchFramesToUnlock) {
                    return currentLocked
                }
                // Target benar-benar berubah -> buka kunci dan mulai amati target baru
                reset()
            }
        }

        // Jika mode berganti saat proses mengamati, reset jendela pengamatan
        if (activeMode != raw.mode) {
            faceSamples.clear()
            objectSamples.clear()
            activeMode = raw.mode
        }
        mismatchCount = 0

        return when (raw.mode) {
            ScanMode.FACE -> processFaceSample(raw)
            ScanMode.OBJECT -> processObjectSample(raw)
            ScanMode.QRIS, ScanMode.BARCODE, ScanMode.SEARCHING -> raw
        }
    }

    private fun processFaceSample(sample: FaceAnalysisResult): FaceAnalysisResult {
        faceSamples.add(sample)
        val count = faceSamples.size
        val progress = (count.toFloat() / faceSamplesToLock).coerceIn(0f, 1f)
        val aggregated = aggregateFaceSamples(sample, isLocked = count >= faceSamplesToLock, progress = progress)
        if (count >= faceSamplesToLock) {
            lockedResult = aggregated
        }
        return aggregated
    }

    private fun aggregateFaceSamples(
        latest: FaceAnalysisResult,
        isLocked: Boolean,
        progress: Float
    ): FaceAnalysisResult {
        val validAges = faceSamples.mapNotNull { it.age.estimatedYears }.sorted()
        val stableAge = if (validAges.isNotEmpty()) {
            val median = validAges[validAges.size / 2]
            val (_, rangeLabel) = MoodClassifier.formatAgeRange(median.toFloat())
            AgeResult(
                estimatedYears = median,
                rangeLabel = rangeLabel,
                modelAvailable = latest.age.modelAvailable
            )
        } else {
            latest.age
        }

        val genderVotes = faceSamples
            .filter { it.gender.modelAvailable && it.gender.label != GenderLabel.UNKNOWN }
            .groupBy { it.gender.label }
        val winningGenderEntry = genderVotes.maxByOrNull { it.value.size }
        val stableGender = if (winningGenderEntry != null) {
            val avgConf = winningGenderEntry.value.mapNotNull { it.gender.confidence }.average()
                .takeIf { !it.isNaN() }?.toFloat()
            GenderResult(
                label = winningGenderEntry.key,
                confidence = avgConf,
                modelAvailable = true
            )
        } else {
            latest.gender
        }

        val moodVotes = faceSamples
            .filter { it.mood.type != MoodType.UNKNOWN }
            .groupBy { it.mood.type }
        val winningMoodEntry = moodVotes.maxByOrNull { it.value.size }
        val stableMood = if (winningMoodEntry != null) {
            val avgConf = winningMoodEntry.value.mapNotNull { it.mood.confidence }.average()
                .takeIf { !it.isNaN() }?.toFloat()
            MoodResult(
                type = winningMoodEntry.key,
                confidence = avgConf
            )
        } else {
            latest.mood
        }

        return FaceAnalysisResult(
            mode = ScanMode.FACE,
            faceDetected = true,
            boundingBox = latest.boundingBox,
            age = stableAge,
            gender = stableGender,
            mood = stableMood,
            objectResult = null,
            isLocked = isLocked,
            stabilityProgress = progress
        )
    }

    private fun processObjectSample(sample: FaceAnalysisResult): FaceAnalysisResult {
        val obj = sample.objectResult ?: return sample
        if (obj.primaryName == "Tidak Dikenali") {
            return sample.copy(
                stabilityProgress = (objectSamples.size.toFloat() / objectSamplesToLock).coerceIn(0f, 1f)
            )
        }

        objectSamples.add(obj)
        val count = objectSamples.size
        val progress = (count.toFloat() / objectSamplesToLock).coerceIn(0f, 1f)

        val grouped = objectSamples.groupBy { it.primaryName }
        val winnerEntry = grouped.maxByOrNull { it.value.size } ?: return sample
        val winnerSamples = winnerEntry.value
        val winnerRatio = winnerSamples.size.toFloat() / count

        val bestBookInfo = winnerSamples
            .mapNotNull { it.bookInfo }
            .maxByOrNull { info ->
                (if (info.title != null) 1 else 0) +
                    (if (info.author != null) 1 else 0) +
                    (if (info.publisher != null) 1 else 0) +
                    (if (info.isNotebookHint) 1 else 0)
            }

        val bestProductInfo = winnerSamples
            .mapNotNull { it.productInfo }
            .maxByOrNull { info ->
                (if (info.brand != null) 2 else 0) +
                    (if (info.volume != null) 1 else 0) +
                    (if (info.producer != null) 2 else 0) +
                    (if (info.ingredients != null) 2 else 0) +
                    (if (info.bpomCode != null) 1 else 0)
            }

        val mergedTextLines = winnerSamples
            .flatMap { it.detectedTextLines }
            .distinctBy { it.lowercase() }
            .take(8)

        val avgConf = winnerSamples.mapNotNull { it.primaryConfidence }
            .takeIf { it.isNotEmpty() }
            ?.average()
            ?.toFloat()

        val stableObj = winnerSamples.first().copy(
            primaryName = winnerEntry.key,
            primaryConfidence = avgConf,
            bookInfo = bestBookInfo,
            productInfo = bestProductInfo,
            detectedTextLines = mergedTextLines,
            matchedBrandModel = winnerSamples.firstNotNullOfOrNull { it.matchedBrandModel }
        )

        val shouldLock = count >= objectSamplesToLock && winnerRatio >= 0.6f
        // Jika sampel sudah cukup tetapi hasil masih belum sepakat, buang sampel terlama
        if (count > objectSamplesToLock + 2 && !shouldLock) {
            objectSamples.removeAt(0)
        }

        val aggregated = sample.copy(
            mode = ScanMode.OBJECT,
            objectResult = stableObj,
            isLocked = shouldLock,
            stabilityProgress = if (shouldLock) 1f else progress.coerceAtMost(0.95f)
        )

        if (shouldLock) {
            lockedResult = aggregated
        }
        return aggregated
    }
}
