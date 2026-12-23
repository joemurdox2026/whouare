package com.whouare.app.ml

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

/**
 * Layanan pemeriksaan keamanan lanjutan khusus untuk QRIS & QR:
 * 1. Membuka tujuan asli short URL (bit.ly, s.id, dll.) dengan HTTP HEAD tanpa mengikuti redirect
 *    dan tanpa mengunduh isi halaman (aman dari malware / drive-by download).
 * 2. Menganalisis payload teks QR/QRIS menggunakan Gemini AI untuk mendeteksi pola penipuan,
 *    phishing, rekayasa sosial, atau penyamaran merchant/merek.
 *
 * TIDAK pernah mengirim foto, gambar wajah, maupun data pribadi pengguna.
 */
object QrisSecurityAiClient {

    /**
     * Memeriksa header "Location" dari tautan pendek tanpa mengunduh isi halaman.
     */
    fun resolveShortUrl(rawUrl: String): String? {
        return runCatching {
            val normalized = if (rawUrl.startsWith("www.", ignoreCase = true)) "https://$rawUrl" else rawUrl
            var current = normalized
            repeat(3) {
                if (!current.startsWith("http://", true) && !current.startsWith("https://", true)) {
                    return current
                }
                val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                    requestMethod = "HEAD"
                    instanceFollowRedirects = false
                    connectTimeout = 5000
                    readTimeout = 5000
                    setRequestProperty("User-Agent", "whouare-security-check/1.0")
                }
                val location = try {
                    val code = conn.responseCode
                    if (code in 300..399) {
                        conn.getHeaderField("Location")?.trim()?.takeIf(String::isNotBlank)
                    } else {
                        null
                    }
                } finally {
                    conn.disconnect()
                } ?: return if (current != normalized) current else null

                current = if (location.startsWith("http", ignoreCase = true)) {
                    location
                } else {
                    URL(URL(current), location).toString()
                }
            }
            if (current != normalized) current else null
        }.getOrNull()
    }

    /**
     * Meminta penilaian keamanan berbasis AI untuk payload teks QR/QRIS saja.
     */
    fun analyzeQrSecurity(
        localInfo: QrisInfo,
        apiKey: String,
        model: String = GeminiVisionClient.DEFAULT_MODEL
    ): Result<QrisAiAnalysis> {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return Result.failure(IllegalStateException("Gemini API Key belum diatur."))
        }

        val cleanModel = model.trim().ifEmpty { GeminiVisionClient.DEFAULT_MODEL }
        val resolvedNote = localInfo.resolvedUrl?.let { "\nTujuan asli redirect (HEAD): $it" }.orEmpty()
        val prompt = """
            Anda adalah analis keamanan siber khusus anti-penipuan QRIS dan phishing di Indonesia.
            Analisis payload teks hasil scan QR berikut (HANYA teks, jangan sarankan membuka tautan):

            Jenis terdeteksi: ${if (localInfo.isQris) "QRIS EMVCo" else "QR Non-QRIS"}
            Nama Merchant: ${localInfo.merchantName ?: "-"}
            Kota: ${localInfo.merchantCity ?: "-"}
            NMID: ${localInfo.nmid ?: "-"}
            Nominal: ${localInfo.amount ?: "-"}
            Checksum CRC-16 valid: ${localInfo.crcValid?.toString() ?: "-"}
            Skor risiko lokal: ${localInfo.riskScore}/100
            Payload mentah: ${localInfo.rawPayload}$resolvedNote

            Balas HANYA dalam format JSON valid (tanpa markdown) dengan struktur:
            {
              "tingkat": "AMAN" atau "WASPADA" atau "BERBAHAYA",
              "skor_risiko": angka 0 sampai 100,
              "ringkasan": "penjelasan singkat 1-2 kalimat dalam Bahasa Indonesia",
              "indikator": ["poin indikator keamanan/bahaya 1", "poin 2"],
              "saran": "langkah aman yang harus dilakukan pengguna dalam 1 kalimat"
            }
        """.trimIndent()

        return try {
            val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$cleanModel:generateContent")
            val body = JSONObject().apply {
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject().put(
                            "parts",
                            JSONArray().put(JSONObject().put("text", prompt))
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
                connectTimeout = 10000
                readTimeout = 15000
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
                    return Result.failure(IllegalStateException("HTTP $code"))
                }

                val root = JSONObject(rawResponse)
                val parts = root.optJSONArray("candidates")
                    ?.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")
                    ?: return Result.failure(IllegalStateException("Respons AI kosong"))

                val text = (0 until parts.length())
                    .mapNotNull { parts.optJSONObject(it)?.optString("text")?.takeIf(String::isNotBlank) }
                    .joinToString("\n")

                Result.success(parseAiSecurityJson(text))
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun parseAiSecurityJson(rawText: String): QrisAiAnalysis {
        val cleaned = rawText
            .trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()

        val json = JSONObject(cleaned)
        val level = when (json.optString("tingkat").uppercase().trim()) {
            "BERBAHAYA", "DANGEROUS" -> QrisSafetyLevel.DANGEROUS
            "AMAN", "SAFE" -> QrisSafetyLevel.SAFE
            else -> QrisSafetyLevel.CAUTION
        }
        val score = json.optInt("skor_risiko", 50).coerceIn(0, 100)
        val summary = json.optString("ringkasan").ifBlank { "Analisis keamanan AI selesai." }
        val advice = json.optString("saran").takeIf { it.isNotBlank() }

        val indicators = mutableListOf<String>()
        val arr = json.optJSONArray("indikator")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val item = arr.optString(i).trim()
                if (item.isNotBlank()) indicators.add(item)
            }
        }

        return QrisAiAnalysis(
            level = level,
            score = score,
            summary = summary,
            indicators = indicators.take(5),
            advice = advice,
            isLoading = false
        )
    }
}
