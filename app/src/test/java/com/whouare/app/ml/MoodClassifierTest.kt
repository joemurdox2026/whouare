package com.whouare.app.ml

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoodClassifierTest {

    @Test
    fun `returns UNKNOWN when all probabilities are null`() {
        val result = MoodClassifier.classify(null, null, null)
        assertEquals(MoodType.UNKNOWN, result.type)
        assertNull(result.confidence)
    }

    @Test
    fun `classifies high smiling probability as HAPPY`() {
        val result = MoodClassifier.classify(
            smilingProbability = 0.88f,
            leftEyeOpenProbability = 0.9f,
            rightEyeOpenProbability = 0.92f
        )
        assertEquals(MoodType.HAPPY, result.type)
    }

    @Test
    fun `classifies moderate smiling probability as RELAXED`() {
        val result = MoodClassifier.classify(
            smilingProbability = 0.55f,
            leftEyeOpenProbability = 0.85f,
            rightEyeOpenProbability = 0.85f
        )
        assertEquals(MoodType.RELAXED, result.type)
    }

    @Test
    fun `classifies closed eyes without big smile as TIRED`() {
        val result = MoodClassifier.classify(
            smilingProbability = 0.1f,
            leftEyeOpenProbability = 0.1f,
            rightEyeOpenProbability = 0.15f
        )
        assertEquals(MoodType.TIRED, result.type)
    }

    @Test
    fun `classifies low smile with open eyes as SAD`() {
        val result = MoodClassifier.classify(
            smilingProbability = 0.04f,
            leftEyeOpenProbability = 0.9f,
            rightEyeOpenProbability = 0.9f
        )
        assertEquals(MoodType.SAD, result.type)
    }

    @Test
    fun `classifies mid-low smile as NEUTRAL`() {
        val result = MoodClassifier.classify(
            smilingProbability = 0.22f,
            leftEyeOpenProbability = 0.8f,
            rightEyeOpenProbability = 0.8f
        )
        assertEquals(MoodType.NEUTRAL, result.type)
    }

    @Test
    fun `formats age range safely within bounds`() {
        val (age, label) = MoodClassifier.formatAgeRange(25.4f)
        assertEquals(25, age)
        assertEquals("22 – 28 thn", label)

        val (minAge, minLabel) = MoodClassifier.formatAgeRange(-2f)
        assertEquals(1, minAge)
        assertEquals("1 – 4 thn", minLabel)
    }
}
