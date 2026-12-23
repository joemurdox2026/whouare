package com.whouare.app.ml

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

/**
 * Result of scanning and solving any academic or general question via Gemini Vision AI.
 */
data class AskMeResult(
    val subject: String,
    val questionText: String? = null,
    val shortAnswer: String,
    val steps: List<String> = emptyList(),
    val formulaOrConcept: String? = null,
    val confidenceNote: String? = null,
    val poweredByAi: Boolean = true
)

/**
 * Scans any question/problem image (math, science, language, multiple choice, essay, etc.)
 * using Gemini Multimodal Vision AI and returns a concise final answer + step-by-step solution.
 */
object AskMeClient {

    private const val ASK_ME_PROMPT = """
You are an expert tutor who can solve ANY type of question from a photo: mathematics, physics, chemistry, biology, economics, programming, logic, history, geography, Indonesian, English, multiple choice, fill-in-the-blank, essay, or word problems with diagrams/tables.

Read the question in the image carefully, solve it accurately, and double-check your calculation or reasoning.
Write your explanation in the same language as the question (default to Bahasa Indonesia if unclear).

Respond ONLY with valid JSON (no markdown code fence) using this exact structure:
{
  "subject": "Subject name (e.g. Mathematics, Physics, Chemistry, English, Biology, General)",
  "question_text": "Transcribed question text from the image",
  "short_answer": "Direct final answer (e.g. 'B. 42' or 'x = 5')",
  "steps": [
    "Step 1 clear explanation",
    "Step 2 clear explanation"
  ],
  "formula_or_concept": "Key formula or concept used (optional, empty string if none)",
  "confidence_note": "Brief note if image is partial, blurry, or ambiguous (optional, empty string if clear)"
}
"""

    fun analyzeQuestionImage(
        jpegBytes: ByteArray,
        apiKey: String,
        model: String = GeminiVisionClient.DEFAULT_MODEL
    ): Result<AskMeResult> {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return Result.failure(IllegalStateException("Gemini API Key is not set yet. Tap ⚙️ to add it."))
        }

        val cleanModel = model.trim().ifEmpty { GeminiVisionClient.DEFAULT_MODEL }
        val base64Image = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)

        return try {
            val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$cleanModel:generateContent")
            val body = JSONObject().apply {
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject().put(
                            "parts",
                            JSONArray()
                                .put(JSONObject().put("text", ASK_ME_PROMPT.trim()))
                                .put(
                                    JSONObject().put(
                                        "inline_data",
                                        JSONObject()
                                            .put("mime_type", "image/jpeg")
                                            .put("data", base64Image)
                                    )
                                )
                        )
                    )
                )
                put(
                    "generationConfig",
                    JSONObject()
                        .put("responseMimeType", "application/json")
                        .put("temperature", 0.2)
                )
            }

            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15000
                readTimeout = 30000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("x-goog-api-key", cleanKey)
            }

            try {
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body.toString()) }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val rawResponse = stream?.let {
                    BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() }
                }.orEmpty()

                if (code !in 200..299) {
                    val apiMsg = runCatching {
                        JSONObject(rawResponse).optJSONObject("error")?.optString("message")
                    }.getOrNull().orEmpty()
                    return Result.failure(
                        IllegalStateException("AI request failed (HTTP $code)${if (apiMsg.isNotBlank()) ": $apiMsg" else ""}")
                    )
                }

                val root = JSONObject(rawResponse)
                val parts = root.optJSONArray("candidates")
                    ?.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")
                    ?: return Result.failure(IllegalStateException("Empty AI response."))

                val text = (0 until parts.length())
                    .mapNotNull { parts.optJSONObject(it)?.optString("text")?.takeIf(String::isNotBlank) }
                    .joinToString("\n")

                Result.success(parseAskMeJson(text))
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun parseAskMeJson(rawText: String): AskMeResult {
        val cleaned = rawText
            .trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()

        val json = JSONObject(cleaned)
        val subject = json.optString("subject").ifBlank { "General" }
        val questionText = json.optString("question_text").takeIf { it.isNotBlank() }
        val shortAnswer = json.optString("short_answer").ifBlank { "See explanation below." }
        val formula = json.optString("formula_or_concept").takeIf { it.isNotBlank() }
        val confidenceNote = json.optString("confidence_note").takeIf { it.isNotBlank() }

        val steps = mutableListOf<String>()
        val arr = json.optJSONArray("steps")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val item = arr.optString(i).trim()
                if (item.isNotBlank()) steps.add(item)
            }
        }

        return AskMeResult(
            subject = subject,
            questionText = questionText,
            shortAnswer = shortAnswer,
            steps = steps.take(10),
            formulaOrConcept = formula,
            confidenceNote = confidenceNote,
            poweredByAi = true
        )
    }

    /**
     * Offline fallback when no Gemini API key is configured.
     */
    fun buildOfflineFallback(ocrLines: List<String>): AskMeResult {
        val joined = ocrLines.joinToString("\n").trim()
        return AskMeResult(
            subject = "Offline OCR",
            questionText = joined.takeIf { it.isNotBlank() },
            shortAnswer = if (joined.isNotBlank()) {
                "Text detected offline. Connect AI API key in Settings to solve this question."
            } else {
                "No readable text detected. Try moving closer with brighter lighting."
            },
            steps = emptyList(),
            poweredByAi = false
        )
    }
}
