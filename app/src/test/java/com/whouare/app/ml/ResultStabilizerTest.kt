package com.whouare.app.ml

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ResultStabilizerTest {

    @Test
    fun `locks face result using median age and majority vote without button press`() {
        val stabilizer = ResultStabilizer(faceSamplesToLock = 5, switchFramesToUnlock = 2)
        val ages = listOf(22, 35, 25, 26, 24)
        val moods = listOf(MoodType.HAPPY, MoodType.NEUTRAL, MoodType.HAPPY, MoodType.HAPPY, MoodType.RELAXED)

        var last = FaceAnalysisResult()
        for (i in ages.indices) {
            val raw = FaceAnalysisResult(
                mode = ScanMode.FACE,
                faceDetected = true,
                age = AgeResult(estimatedYears = ages[i], rangeLabel = "${ages[i]} thn", modelAvailable = true),
                gender = GenderResult(
                    label = if (i == 1) GenderLabel.FEMALE else GenderLabel.MALE,
                    confidence = 0.9f,
                    modelAvailable = true
                ),
                mood = MoodResult(type = moods[i], confidence = 0.85f)
            )
            last = stabilizer.update(raw)
            if (i < ages.lastIndex) {
                assertFalse("Should still be observing at index $i", last.isLocked)
            }
        }

        assertTrue(last.isLocked)
        assertEquals(25, last.age.estimatedYears)
        assertEquals(GenderLabel.MALE, last.gender.label)
        assertEquals(MoodType.HAPPY, last.mood.type)
    }

    @Test
    fun `locks object result by majority vote and unlocks when target changes`() {
        val stabilizer = ResultStabilizer(objectSamplesToLock = 3, switchFramesToUnlock = 2)

        val remote = FaceAnalysisResult(
            mode = ScanMode.OBJECT,
            objectResult = ObjectAnalysisResult(primaryName = "Remote Kontrol TV / STB", primaryConfidence = 0.8f)
        )
        val phoneNoise = FaceAnalysisResult(
            mode = ScanMode.OBJECT,
            objectResult = ObjectAnalysisResult(primaryName = "Perangkat Elektronik (Kemungkinan Ponsel/Remote)", primaryConfidence = 0.68f)
        )

        stabilizer.update(remote)
        stabilizer.update(phoneNoise)
        val locked = stabilizer.update(remote)

        assertTrue(locked.isLocked)
        assertEquals("Remote Kontrol TV / STB", locked.objectResult?.primaryName)

        // Single different frame should NOT break the lock
        val book = FaceAnalysisResult(
            mode = ScanMode.OBJECT,
            objectResult = ObjectAnalysisResult(primaryName = "Buku", primaryConfidence = 0.9f)
        )
        val stillLocked = stabilizer.update(book)
        assertTrue(stillLocked.isLocked)
        assertEquals("Remote Kontrol TV / STB", stillLocked.objectResult?.primaryName)

        // Consecutive different frames should automatically unlock and observe new target
        val unlocked = stabilizer.update(book)
        assertFalse(unlocked.isLocked)
        assertEquals("Buku", unlocked.objectResult?.primaryName)
    }
}
