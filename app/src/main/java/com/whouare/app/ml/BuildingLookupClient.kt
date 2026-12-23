package com.whouare.app.ml

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class NearbyPlace(
    val name: String,
    val category: String,
    val distanceMeters: Int,
    val address: String? = null
)

data class BuildingAnalysisResult(
    val buildingName: String,
    val buildingType: String? = null,
    val address: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val description: String? = null,
    val notes: String? = null,
    val sourceLabel: String = "OpenStreetMap",
    val nearbyPlaces: List<NearbyPlace> = emptyList(),
    val poweredByAi: Boolean = false
)

/**
 * Mengidentifikasi gedung/landmark dengan menggabungkan:
 * 1. Reverse geocoding OpenStreetMap Nominatim (alamat lengkap dari GPS, gratis).
 * 2. Daftar gedung/POI terdekat via Overpass API (radius 150m, gratis).
 * 3. Gemini Vision AI (opsional) untuk mencocokkan foto gedung & papan nama dengan
 *    kandidat gedung terdekat dari GPS.
 */
object BuildingLookupClient {

    fun analyzeBuilding(
        jpegBytes: ByteArray?,
        latitude: Double?,
        longitude: Double?,
        apiKey: String,
        model: String = GeminiVisionClient.DEFAULT_MODEL
    ): BuildingAnalysisResult {
        val address = if (latitude != null && longitude != null) {
            fetchNominatimAddress(latitude, longitude)
        } else null

        val nearby = if (latitude != null && longitude != null) {
            fetchNearbyBuildings(latitude, longitude)
        } else emptyList()

        val cleanKey = apiKey.trim()
        if (cleanKey.isNotEmpty() && jpegBytes != null) {
            val aiResult = analyzeWithGemini(
                jpegBytes = jpegBytes,
                latitude = latitude,
                longitude = longitude,
                osmAddress = address,
                nearbyPlaces = nearby,
                apiKey = cleanKey,
                model = model
            ).getOrNull()
            if (aiResult != null) return aiResult
        }

        // Fallback gratis tanpa API key: gunakan gedung terdekat & alamat OpenStreetMap
        val nearest = nearby.firstOrNull()
        val fallbackName = nearest?.name
            ?: address?.substringBefore(",")?.trim()
            ?: "Gedung / Lokasi Tidak Diketahui"

        val fallbackType = nearest?.category
        val fallbackDesc = when {
            latitude == null || longitude == null ->
                "Izin lokasi belum aktif atau GPS belum mengunci posisi. Aktifkan lokasi untuk hasil nama gedung dan alamat yang akurat."
            nearest != null ->
                "Terdeteksi di sekitar posisi GPS Anda (${nearest.distanceMeters} m dari titik Anda)."
            else ->
                "Alamat ditemukan berdasarkan posisi GPS Anda saat ini."
        }

        return BuildingAnalysisResult(
            buildingName = fallbackName,
            buildingType = fallbackType,
            address = nearest?.address ?: address,
            latitude = latitude,
            longitude = longitude,
            description = fallbackDesc,
            sourceLabel = if (latitude != null) "OpenStreetMap (GPS)" else "GPS Tidak Aktif",
            nearbyPlaces = nearby,
            poweredByAi = false
        )
    }

    private fun fetchNominatimAddress(lat: Double, lon: Double): String? {
        return runCatching {
            val url = URL("https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=$lat&lon=$lon&zoom=18&addressdetails=1")
            val body = httpGet(url) ?: return null
            val json = JSONObject(body)
            json.optString("display_name").takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    private fun fetchNearbyBuildings(lat: Double, lon: Double, radiusMeters: Int = 150): List<NearbyPlace> {
        return runCatching {
            val query = """
                [out:json][timeout:8];
                (
                  node["name"](around:$radiusMeters,$lat,$lon);
                  way["name"]["building"](around:$radiusMeters,$lat,$lon);
                  way["name"]["amenity"](around:$radiusMeters,$lat,$lon);
                  way["name"]["tourism"](around:$radiusMeters,$lat,$lon);
                  way["name"]["office"](around:$radiusMeters,$lat,$lon);
                );
                out center 15;
            """.trimIndent()
            val encoded = URLEncoder.encode(query, "UTF-8")
            val url = URL("https://overpass-api.de/api/interpreter?data=$encoded")
            val body = httpGet(url) ?: return emptyList()
            val elements = JSONObject(body).optJSONArray("elements") ?: return emptyList()

            val places = mutableListOf<NearbyPlace>()
            for (i in 0 until elements.length()) {
                val el = elements.optJSONObject(i) ?: continue
                val tags = el.optJSONObject("tags") ?: continue
                val name = tags.optString("name").trim().takeIf { it.isNotBlank() } ?: continue

                val elLat = if (el.has("lat")) el.optDouble("lat") else el.optJSONObject("center")?.optDouble("lat") ?: continue
                val elLon = if (el.has("lon")) el.optDouble("lon") else el.optJSONObject("center")?.optDouble("lon") ?: continue

                val dist = haversineMeters(lat, lon, elLat, elLon)
                val cat = tags.optString("amenity")
                    .ifBlank { tags.optString("tourism") }
                    .ifBlank { tags.optString("office") }
                    .ifBlank { tags.optString("shop") }
                    .ifBlank { tags.optString("building") }
                    .replace('_', ' ')
                    .replaceFirstChar { it.uppercase() }
                    .ifBlank { "Gedung" }

                val street = tags.optString("addr:street")
                val city = tags.optString("addr:city")
                val addr = listOf(street, city).filter { it.isNotBlank() }.joinToString(", ").takeIf { it.isNotBlank() }

                places.add(NearbyPlace(name = name, category = cat, distanceMeters = dist, address = addr))
            }

            places
                .distinctBy { it.name.lowercase() }
                .sortedBy { it.distanceMeters }
                .take(6)
        }.getOrDefault(emptyList())
    }

    private fun analyzeWithGemini(
        jpegBytes: ByteArray,
        latitude: Double?,
        longitude: Double?,
        osmAddress: String?,
        nearbyPlaces: List<NearbyPlace>,
        apiKey: String,
        model: String
    ): Result<BuildingAnalysisResult> {
        val cleanModel = model.trim().ifEmpty { GeminiVisionClient.DEFAULT_MODEL }
        val base64Image = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
        val candidatesText = if (nearbyPlaces.isNotEmpty()) {
            nearbyPlaces.joinToString("\n") { "- ${it.name} (${it.category}, ~${it.distanceMeters} m)" }
        } else {
            "(tidak ada data kandidat terdekat)"
        }

        val prompt = """
            Anda adalah asisten pengenal gedung & landmark seperti Google Lens + Google Maps Live View.
            Analisislah foto gedung/bangunan/papan nama ini dan cocokkan dengan konteks lokasi GPS berikut:
            - Koordinat GPS: ${if (latitude != null && longitude != null) "$latitude, $longitude" else "tidak tersedia"}
            - Alamat sekitar (OpenStreetMap): ${osmAddress ?: "tidak tersedia"}
            - Kandidat gedung terdekat:
            $candidatesText

            Balas HANYA dalam format JSON valid (tanpa markdown) dengan struktur:
            {
              "nama_gedung": "nama gedung/landmark paling akurat (dari papan nama, bentuk ikonik, atau kandidat terdekat yang cocok)",
              "jenis_gedung": "kategori singkat (mis. Gedung Perkantoran, Mall, Hotel, Kampus, Rumah Sakit, Tempat Ibadah, Monumen)",
              "alamat": "alamat lengkap gedung jika diketahui / dari OpenStreetMap",
              "deskripsi": "penjelasan ringkas 2-3 kalimat tentang gedung ini dalam Bahasa Indonesia",
              "catatan": "info tambahan menarik / sejarah / kegunaan singkat, atau string kosong"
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
                setRequestProperty("x-goog-api-key", apiKey)
            }

            try {
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body.toString()) }
                if (conn.responseCode !in 200..299) {
                    return Result.failure(IllegalStateException("HTTP ${conn.responseCode}"))
                }
                val raw = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
                val parts = JSONObject(raw).optJSONArray("candidates")
                    ?.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")
                    ?: return Result.failure(IllegalStateException("Respons kosong"))
                val text = (0 until parts.length())
                    .mapNotNull { parts.optJSONObject(it)?.optString("text")?.takeIf(String::isNotBlank) }
                    .joinToString("\n")
                Result.success(
                    parseBuildingAiJson(
                        rawText = text,
                        latitude = latitude,
                        longitude = longitude,
                        fallbackAddress = osmAddress,
                        nearbyPlaces = nearbyPlaces,
                        modelName = cleanModel
                    )
                )
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun parseBuildingAiJson(
        rawText: String,
        latitude: Double?,
        longitude: Double?,
        fallbackAddress: String?,
        nearbyPlaces: List<NearbyPlace>,
        modelName: String
    ): BuildingAnalysisResult {
        val cleaned = rawText
            .trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val json = JSONObject(cleaned)
        return BuildingAnalysisResult(
            buildingName = json.optString("nama_gedung").ifBlank { "Gedung Teridentifikasi" },
            buildingType = json.optString("jenis_gedung").takeIf { it.isNotBlank() },
            address = json.optString("alamat").ifBlank { fallbackAddress.orEmpty() }.takeIf { it.isNotBlank() },
            latitude = latitude,
            longitude = longitude,
            description = json.optString("deskripsi").takeIf { it.isNotBlank() },
            notes = json.optString("catatan").takeIf { it.isNotBlank() },
            sourceLabel = if (latitude != null) "Vision AI + OpenStreetMap" else "Vision AI ($modelName)",
            nearbyPlaces = nearbyPlaces,
            poweredByAi = true
        )
    }

    fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Int {
        val r = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return (r * c).roundToInt()
    }

    private fun httpGet(url: URL): String? {
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("User-Agent", "whouare-android/1.0")
        }
        return try {
            if (conn.responseCode in 200..299) {
                BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
            } else {
                null
            }
        } finally {
            conn.disconnect()
        }
    }
}
