package com.whouare.app.ml

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AskMeClientTest {

    @Test
    fun parseAskMeJson_parsesMarkdownWrappedJson() {
        val raw = """
            ```json
            {
              "subject": "Mathematics",
              "question_text": "Solve 2x + 4 = 12",
              "short_answer": "x = 4",
              "steps": ["Subtract 4 from both sides: 2x = 8", "Divide by 2: x = 4"],
              "formula_or_concept": "Linear equation isolation",
              "confidence_note": ""
            }
            ```
        """.trimIndent()

        val result = AskMeClient.parseAskMeJson(raw)
        assertEquals("Mathematics", result.subject)
        assertEquals("Solve 2x + 4 = 12", result.questionText)
        assertEquals("x = 4", result.shortAnswer)
        assertEquals(2, result.steps.size)
        assertEquals("Linear equation isolation", result.formulaOrConcept)
        assertNull(result.confidenceNote)
        assertTrue(result.poweredByAi)
    }

    @Test
    fun parseAskMeJson_handlesMissingOptionalFields() {
        val raw = """{"short_answer": "B. Jakarta"}"""
        val result = AskMeClient.parseAskMeJson(raw)
        assertEquals("General", result.subject)
        assertEquals("B. Jakarta", result.shortAnswer)
        assertNull(result.questionText)
        assertTrue(result.steps.isEmpty())
    }

    @Test
    fun buildOfflineFallback_withOcrText() {
        val result = AskMeClient.buildOfflineFallback(listOf("What is the capital of France?", "A. Paris"))
        assertEquals("Offline OCR", result.subject)
        assertFalse(result.poweredByAi)
        assertTrue(result.questionText!!.contains("Paris"))
    }
}
