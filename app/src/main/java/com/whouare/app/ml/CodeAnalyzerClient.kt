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
 * Hasil analisis & perbaikan query SQL atau kode pemrograman dari foto layar/kertas.
 */
data class CodeAnalysisResult(
    val language: String,
    val status: String, // "ADA ERROR" | "PERLU OPTIMASI" | "VALID"
    val errorSummary: String,
    val errorCause: String? = null,
    val originalCode: String? = null,
    val fixedCode: String? = null,
    val tips: List<String> = emptyList(),
    val poweredByAi: Boolean = true
)

/**
 * Menganalisis foto query SQL, error log, stack trace, atau source code menggunakan
 * Gemini Multimodal Vision AI. Mengembalikan penyebab error dan kode perbaikan siap salin.
 */
object CodeAnalyzerClient {

    private const val CODE_PROMPT_ID = """
Anda adalah senior software engineer & database engineer (ahli SQL, PostgreSQL, MySQL, SQL Server, Oracle, Kotlin, Java, Python, JavaScript, TypeScript, PHP, Go, C#, C++, HTML/CSS).
Analisislah gambar berisi query SQL, kode pemrograman, atau pesan error/stack trace di dalam frame ini secara teliti.
Temukan penyebab error (syntax error, typo, tipe data, missing semicolon/bracket, SQL injection risk, logic bug, dll.) dan berikan kode perbaikan yang siap dipakai.

Balas HANYA dalam format JSON valid (tanpa markdown code fence) dengan struktur:
{
  "bahasa": "nama bahasa/dialect (contoh: SQL (MySQL), SQL (PostgreSQL), Kotlin, Python, JavaScript, PHP)",
  "status": "ADA ERROR" atau "PERLU OPTIMASI" atau "VALID",
  "ringkasan_error": "ringkasan 1 kalimat singkat dalam Bahasa Indonesia",
  "penyebab_error": "penjelasan jelas penyebab error dan di baris/bagian mana masalahnya",
  "kode_terbaca": "kode atau query asli yang terbaca dari gambar (gunakan \n untuk baris baru)",
  "kode_perbaikan": "kode atau query versi sudah diperbaiki & siap disalin (gunakan \n untuk baris baru)",
  "tips": ["tips perbaikan / best practice / performa singkat 1", "tips 2"]
}
"""

    fun analyzeCodeImage(
        jpegBytes: ByteArray,
        apiKey: String,
        model: String = GeminiVisionClient.DEFAULT_MODEL
    ): Result<CodeAnalysisResult> {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return Result.failure(IllegalStateException("API Key AI belum diatur di ikon ⚙️."))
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
                                .put(JSONObject().put("text", CODE_PROMPT_ID.trim()))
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
                        .put("temperature", 0.1)
                )
            }

            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15000
                readTimeout = 25000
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
                        IllegalStateException("Gagal menghubungi AI (HTTP $code)${if (apiMsg.isNotBlank()) ": $apiMsg" else ""}")
                    )
                }

                val root = JSONObject(rawResponse)
                val parts = root.optJSONArray("candidates")
                    ?.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")
                    ?: return Result.failure(IllegalStateException("Respons AI kosong."))

                val text = (0 until parts.length())
                    .mapNotNull { parts.optJSONObject(it)?.optString("text")?.takeIf(String::isNotBlank) }
                    .joinToString("\n")

                Result.success(parseCodeAnalysisJson(text))
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun parseCodeAnalysisJson(rawText: String): CodeAnalysisResult {
        val cleaned = rawText
            .trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()

        val json = JSONObject(cleaned)
        val language = json.optString("bahasa").ifBlank { "Kode / SQL" }
        val status = json.optString("status").uppercase().ifBlank { "ADA ERROR" }
        val summary = json.optString("ringkasan_error").ifBlank { "Analisis kode selesai." }
        val cause = json.optString("penyebab_error").takeIf { it.isNotBlank() }
        val original = json.optString("kode_terbaca").takeIf { it.isNotBlank() }
        val fixed = json.optString("kode_perbaikan").takeIf { it.isNotBlank() }

        val tips = mutableListOf<String>()
        val arr = json.optJSONArray("tips")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val item = arr.optString(i).trim()
                if (item.isNotBlank()) tips.add(item)
            }
        }

        return CodeAnalysisResult(
            language = language,
            status = status,
            errorSummary = summary,
            errorCause = cause,
            originalCode = original,
            fixedCode = fixed,
            tips = tips.take(5),
            poweredByAi = true
        )
    }

    /**
     * Fallback offline sederhana bila AI tidak aktif: menampilkan hasil OCR kode.
     */
    fun buildOfflineFallback(ocrLines: List<String>): CodeAnalysisResult {
        val joined = ocrLines.joinToString("\n").trim()
        val looksSql = Regex("""\b(SELECT|INSERT|UPDATE|DELETE|FROM|WHERE|JOIN|CREATE|ALTER|TABLE)\b""", RegexOption.IGNORE_CASE)
            .containsMatchIn(joined)
        return CodeAnalysisResult(
            language = if (looksSql) "SQL (Offline OCR)" else "Kode (Offline OCR)",
            status = "TERBACA",
            errorSummary = if (joined.isNotBlank()) {
                "Teks kode berhasil dibaca secara offline."
            } else {
                "Teks kode tidak terbaca jelas. Pastikan layar terang dan berada di dalam kotak fokus."
            },
            originalCode = joined.takeIf { it.isNotBlank() },
            poweredByAi = false
        )
    }
}
