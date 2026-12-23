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
 * Client Multimodal Vision AI berbasis Gemini REST API (gaya Google Lens).
 *
 * Hanya digunakan untuk OBJEK / PRODUK BUKAN MANUSIA (gambar wajah tidak pernah dikirim).
 * Menggunakan API key milik pengguna yang disimpan lokal di SharedPreferences HP.
 */
object GeminiVisionClient {

    const val DEFAULT_MODEL = "gemini-3.1-flash-lite"

    private const val PROMPT_ID = """
Anda adalah asisten pemindai objek & produk visual seperti Google Lens.
Analisislah gambar objek/produk (BUKAN wajah manusia) di dalam frame ini secara teliti.
Balas HANYA dalam format JSON valid (tanpa markdown code fence) dengan field berikut:
{
  "nama_produk": "nama objek/produk yang spesifik dalam Bahasa Indonesia (contoh: Air Mineral Botol Le Minerale 600 ml, Remote TV Samsung, Motor Honda PCX 160, Buku Laskar Pelangi)",
  "kategori": "kategori singkat (contoh: Minuman Kemasan, Elektronik, Kendaraan, Buku)",
  "merek": "merek jika terlihat/teridentifikasi, atau string kosong",
  "volume_atau_spek": "ukuran/volume/spesifikasi utama jika ada (contoh: 600 ml), atau string kosong",
  "produsen": "nama perusahaan produsen & lokasi produksi jika diketahui/terbaca, atau string kosong",
  "kandungan_atau_bahan": "ringkasan komposisi/kandungan/bahan utama jika produk konsumsi/perawatan/obat, atau string kosong",
  "bpom_atau_izin": "kode BPOM / sertifikasi jika terbaca, atau string kosong",
  "teks_terbaca": ["baris teks penting yang jelas terbaca pada label/objek"],
  "deskripsi": "penjelasan ringkas dan informatif 2-3 kalimat dalam Bahasa Indonesia",
  "catatan": "informasi tambahan bermanfaat (mis. kegunaan, tips, atau info keamanan produk) atau string kosong"
}
Jika gambar kurang jelas atau buram, tetap jelaskan perkiraan terbaik dengan jujur di field deskripsi.
"""

    sealed class VisionResult {
        data class Success(val objectResult: ObjectAnalysisResult) : VisionResult()
        data class Error(val message: String) : VisionResult()
    }

    fun analyzeObjectImage(
        jpegBytes: ByteArray,
        apiKey: String,
        model: String = DEFAULT_MODEL
    ): VisionResult {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return VisionResult.Error("Gemini API Key belum diatur. Buka ikon ⚙️ di kanan atas untuk menambahkannya.")
        }

        val cleanModel = model.trim().ifEmpty { DEFAULT_MODEL }
        val base64Image = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)

        return try {
            val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$cleanModel:generateContent")
            val requestBody = JSONObject().apply {
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject().put(
                            "parts",
                            JSONArray()
                                .put(JSONObject().put("text", PROMPT_ID.trim()))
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
                readTimeout = 20000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("x-goog-api-key", cleanKey)
            }

            try {
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                    writer.write(requestBody.toString())
                }

                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val rawResponse = stream?.let {
                    BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() }
                }.orEmpty()

                if (code !in 200..299) {
                    val apiMsg = runCatching {
                        JSONObject(rawResponse).optJSONObject("error")?.optString("message")
                    }.getOrNull().orEmpty()
                    return VisionResult.Error(
                        "Gagal menghubungi Gemini AI (HTTP $code)${if (apiMsg.isNotBlank()) ": $apiMsg" else ""}"
                    )
                }

                val textContent = extractCandidateText(rawResponse)
                    ?: return VisionResult.Error("Respons AI kosong atau tidak dapat dibaca.")

                parseStructuredJson(textContent, cleanModel)
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            VisionResult.Error("Tidak dapat terhubung ke Vision AI: ${e.message ?: "kesalahan jaringan"}")
        }
    }

    /**
     * Fitur "Tanya tentang gambar ini" ala Google Lens Multisearch.
     * Menjawab pertanyaan lanjutan pengguna berdasarkan gambar produk yang sama di RAM.
     */
    fun askFollowUpAboutImage(
        jpegBytes: ByteArray,
        question: String,
        apiKey: String,
        model: String = DEFAULT_MODEL
    ): Result<String> {
        val cleanKey = apiKey.trim()
        val cleanQuestion = question.trim()
        if (cleanKey.isEmpty()) {
            return Result.failure(IllegalStateException("Gemini API Key belum diatur di ⚙️."))
        }
        if (cleanQuestion.isEmpty()) {
            return Result.failure(IllegalArgumentException("Pertanyaan tidak boleh kosong."))
        }

        val cleanModel = model.trim().ifEmpty { DEFAULT_MODEL }
        val base64Image = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
        val prompt = """
            Jawab pertanyaan berikut tentang objek/produk (BUKAN wajah manusia) pada gambar ini
            secara ringkas, jelas, dan akurat dalam Bahasa Indonesia (maksimal 4 kalimat):
            Pertanyaan: $cleanQuestion
        """.trimIndent()

        return try {
            val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$cleanModel:generateContent")
            val requestBody = JSONObject().apply {
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject().put(
                            "parts",
                            JSONArray()
                                .put(JSONObject().put("text", prompt))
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
                    JSONObject().put("temperature", 0.3)
                )
            }

            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15000
                readTimeout = 20000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("x-goog-api-key", cleanKey)
            }

            try {
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                    writer.write(requestBody.toString())
                }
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
                        IllegalStateException("HTTP $code${if (apiMsg.isNotBlank()) ": $apiMsg" else ""}")
                    )
                }

                val answer = extractCandidateText(rawResponse)
                    ?: return Result.failure(IllegalStateException("Jawaban AI kosong."))
                Result.success(answer.trim())
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun extractCandidateText(rawResponse: String): String? {
        val root = JSONObject(rawResponse)
        val candidates = root.optJSONArray("candidates") ?: return null
        if (candidates.length() == 0) return null
        val parts = candidates.getJSONObject(0)
            .optJSONObject("content")
            ?.optJSONArray("parts") ?: return null
        return (0 until parts.length())
            .mapNotNull { parts.optJSONObject(it)?.optString("text")?.takeIf(String::isNotBlank) }
            .joinToString("\n")
            .takeIf { it.isNotBlank() }
    }

    fun parseStructuredJson(rawText: String, modelName: String): VisionResult {
        val cleaned = rawText
            .trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()

        return try {
            val json = JSONObject(cleaned)
            val name = json.optString("nama_produk").ifBlank { "Objek Teridentifikasi" }
            val category = json.optString("kategori").takeIf { it.isNotBlank() }
            val brand = json.optString("merek").takeIf { it.isNotBlank() }
            val volume = json.optString("volume_atau_spek").takeIf { it.isNotBlank() }
            val producer = json.optString("produsen").takeIf { it.isNotBlank() }
            val ingredients = json.optString("kandungan_atau_bahan").takeIf { it.isNotBlank() }
            val bpom = json.optString("bpom_atau_izin").takeIf { it.isNotBlank() }
            val description = json.optString("deskripsi").takeIf { it.isNotBlank() }
            val notes = json.optString("catatan").takeIf { it.isNotBlank() }

            val textArray = json.optJSONArray("teks_terbaca")
            val ocrLines = mutableListOf<String>()
            if (textArray != null) {
                for (i in 0 until textArray.length()) {
                    val line = textArray.optString(i).trim()
                    if (line.isNotBlank()) ocrLines.add(line)
                }
            }

            val query = listOfNotNull(brand, name.takeIf { brand == null || !name.contains(brand, true) })
                .joinToString(" ")
                .ifBlank { name }

            VisionResult.Success(
                ObjectAnalysisResult(
                    primaryName = name,
                    primaryConfidence = null,
                    labels = category?.let {
                        listOf(ObjectLabel(labelId = it, originalLabel = it, confidence = 1f))
                    }.orEmpty(),
                    matchedBrandModel = brand,
                    productInfo = ProductInfo(
                        productType = category,
                        brand = brand,
                        volume = volume,
                        producer = producer,
                        ingredients = ingredients,
                        bpomCode = bpom,
                        description = description,
                        notes = notes,
                        sourceLabel = "Vision AI ($modelName)",
                        suggestedSearchQuery = query
                    ),
                    detectedTextLines = ocrLines.take(8),
                    poweredByAi = true
                )
            )
        } catch (_: Exception) {
            VisionResult.Success(
                ObjectAnalysisResult(
                    primaryName = "Hasil Analisis AI",
                    productInfo = ProductInfo(
                        description = cleaned,
                        sourceLabel = "Vision AI ($modelName)"
                    ),
                    poweredByAi = true
                )
            )
        }
    }
}
