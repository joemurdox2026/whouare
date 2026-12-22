package com.whouare.app.ml

import kotlin.math.roundToInt

/**
 * Mengklasifikasikan perkiraan mood berdasarkan probabilitas ekspresi wajah
 * dari Google ML Kit Face Detection (smiling & eye-open probabilities).
 */
object MoodClassifier {

    fun classify(
        smilingProbability: Float?,
        leftEyeOpenProbability: Float?,
        rightEyeOpenProbability: Float?
    ): MoodResult {
        if (smilingProbability == null &&
            leftEyeOpenProbability == null &&
            rightEyeOpenProbability == null
        ) {
            return MoodResult(type = MoodType.UNKNOWN)
        }

        val eyesAvg = when {
            leftEyeOpenProbability != null && rightEyeOpenProbability != null ->
                (leftEyeOpenProbability + rightEyeOpenProbability) / 2f
            leftEyeOpenProbability != null -> leftEyeOpenProbability
            else -> rightEyeOpenProbability
        }

        // Jika kedua mata tampak sangat tertutup dan tidak tersenyum lebar
        if (eyesAvg != null && eyesAvg < 0.25f && (smilingProbability ?: 0f) < 0.4f) {
            return MoodResult(
                type = MoodType.TIRED,
                confidence = (1f - eyesAvg).coerceIn(0f, 1f),
                smilingProbability = smilingProbability,
                eyesOpenAverage = eyesAvg
            )
        }

        val smile = smilingProbability ?: return MoodResult(
            type = MoodType.NEUTRAL,
            confidence = 0.5f,
            eyesOpenAverage = eyesAvg
        )

        return when {
            smile >= 0.72f -> MoodResult(
                type = MoodType.HAPPY,
                confidence = smile.coerceIn(0f, 1f),
                smilingProbability = smile,
                eyesOpenAverage = eyesAvg
            )
            smile >= 0.40f -> MoodResult(
                type = MoodType.RELAXED,
                confidence = smile.coerceIn(0f, 1f),
                smilingProbability = smile,
                eyesOpenAverage = eyesAvg
            )
            smile <= 0.08f && (eyesAvg == null || eyesAvg >= 0.5f) -> MoodResult(
                type = MoodType.SAD,
                confidence = (1f - smile).coerceIn(0f, 1f),
                smilingProbability = smile,
                eyesOpenAverage = eyesAvg
            )
            else -> MoodResult(
                type = MoodType.NEUTRAL,
                confidence = (1f - kotlin.math.abs(smile - 0.24f) * 2f).coerceIn(0.35f, 0.9f),
                smilingProbability = smile,
                eyesOpenAverage = eyesAvg
            )
        }
    }

    /**
     * Format perkiraan umur menjadi rentang yang mudah dibaca, mis. "22 – 28 thn".
     */
    fun formatAgeRange(rawAge: Float): Pair<Int, String> {
        val clamped = rawAge.coerceIn(1f, 100f).roundToInt()
        val low = (clamped - 3).coerceAtLeast(1)
        val high = (clamped + 3).coerceAtMost(100)
        return clamped to "$low – $high thn"
    }
}
