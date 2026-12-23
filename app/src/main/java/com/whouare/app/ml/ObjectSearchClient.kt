package com.whouare.app.ml

import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Hasil pencarian informasi detail objek non-manusia dari internet.
 */
data class ObjectSearchResponse(
    val query: String,
    val title: String? = null,
    val summary: String? = null,
    val sourceName: String? = null,
    val pageUrl: String? = null,
    val errorMessage: String? = null
)

/**
 * Mencari ringkasan informasi objek (BUKAN manusia) menggunakan Wikipedia REST API
 * publik (tanpa API key). Hanya mengirim teks nama objek — tidak pernah mengirim foto
 * maupun data wajah.
 */
object ObjectSearchClient {

    fun searchObject(query: String): ObjectSearchResponse {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) {
            return ObjectSearchResponse(
                query = query,
                errorMessage = "Nama objek kosong."
            )
        }

        // 1. Coba Wikipedia Bahasa Indonesia lebih dulu
        fetchWikipediaSummary("id", cleanQuery)?.let { return it }

        // 2. Fallback ke Wikipedia Bahasa Inggris
        fetchWikipediaSummary("en", cleanQuery)?.let { return it }

        return ObjectSearchResponse(
            query = cleanQuery,
            summary = "Ringkasan otomatis tidak ditemukan untuk \"$cleanQuery\". Tekan tombol \"Buka di Browser\" untuk melihat hasil pencarian lengkap.",
            sourceName = "Wikipedia"
        )
    }

    private fun fetchWikipediaSummary(lang: String, query: String): ObjectSearchResponse? {
        return runCatching {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val searchUrl = URL("https://$lang.wikipedia.org/w/api.php?action=query&list=search&srsearch=$encoded&srlimit=1&format=json")
            val searchJson = httpGet(searchUrl) ?: return null
            val results = JSONObject(searchJson)
                .optJSONObject("query")
                ?.optJSONArray("search")
            if (results == null || results.length() == 0) return null

            val title = results.getJSONObject(0).optString("title").takeIf { it.isNotBlank() }
                ?: return null

            val titleEncoded = URLEncoder.encode(title.replace(' ', '_'), "UTF-8")
            val summaryUrl = URL("https://$lang.wikipedia.org/api/rest_v1/page/summary/$titleEncoded")
            val summaryJson = httpGet(summaryUrl) ?: return null
            val obj = JSONObject(summaryJson)

            val extract = obj.optString("extract").takeIf { it.isNotBlank() } ?: return null
            val pageUrl = obj.optJSONObject("content_urls")
                ?.optJSONObject("desktop")
                ?.optString("page")
                ?.takeIf { it.isNotBlank() }

            ObjectSearchResponse(
                query = query,
                title = obj.optString("title").ifBlank { title },
                summary = extract,
                sourceName = if (lang == "id") "Wikipedia Indonesia" else "Wikipedia English",
                pageUrl = pageUrl
            )
        }.getOrNull()
    }

    private fun httpGet(url: URL): String? {
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 7000
            readTimeout = 7000
            setRequestProperty("User-Agent", "whouare-android/1.0")
        }
        return try {
            if (conn.responseCode in 200..299) {
                BufferedReader(InputStreamReader(conn.inputStream)).use { it.readText() }
            } else {
                null
            }
        } finally {
            conn.disconnect()
        }
    }
}
