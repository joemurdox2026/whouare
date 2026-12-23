package com.whouare.app.ml

import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Topik terkait yang bisa dipilih langsung di dalam aplikasi tanpa membuka browser.
 */
data class SearchTopicItem(
    val title: String,
    val snippet: String,
    val lang: String
)

/**
 * Hasil pencarian informasi detail objek non-manusia dari internet (ditampilkan di dalam app).
 */
data class ObjectSearchResponse(
    val query: String,
    val title: String? = null,
    val description: String? = null,
    val summary: String? = null,
    val sourceName: String? = null,
    val relatedTopics: List<SearchTopicItem> = emptyList(),
    val errorMessage: String? = null
)

/**
 * Mencari informasi detail objek (BUKAN manusia) menggunakan Wikipedia REST API publik
 * (tanpa API key). Hanya mengirim teks nama objek — tidak pernah mengirim foto
 * maupun data wajah. Semua hasil ditampilkan di dalam aplikasi tanpa membuka browser.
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

        val candidates = buildSearchCandidates(cleanQuery)

        for (candidate in candidates) {
            // 1. Coba Wikipedia Bahasa Indonesia lebih dulu
            fetchWikipediaDetails("id", candidate)?.let { return it }

            // 2. Fallback ke Wikipedia Bahasa Inggris
            fetchWikipediaDetails("en", candidate)?.let { return it }
        }

        return ObjectSearchResponse(
            query = cleanQuery,
            title = cleanQuery,
            summary = "Informasi detail otomatis belum ditemukan di Wikipedia untuk \"$cleanQuery\". Coba arahkan kamera lebih jelas ke nama/merek/judul benda lalu pindai ulang.",
            sourceName = "Wikipedia"
        )
    }

    private fun buildSearchCandidates(query: String): List<String> {
        val cleaned = query.replace(Regex("""\s+"""), " ").trim()
        val words = cleaned.split(" ").filter { it.isNotBlank() }
        return buildList {
            add(cleaned)
            if (words.size > 3) add(words.take(3).joinToString(" "))
            if (words.size > 2) add(words.take(2).joinToString(" "))
            if (words.size > 1 && words.first().length >= 3) add(words.first())
        }.distinct()
    }

    /**
     * Mengambil ringkasan spesifik untuk salah satu topik terkait saat pengguna mengetuknya di dalam app.
     */
    fun fetchTopicDetail(topic: SearchTopicItem): ObjectSearchResponse {
        return fetchSummaryByTitle(topic.lang, topic.title, topic.title)
            ?: ObjectSearchResponse(
                query = topic.title,
                title = topic.title,
                summary = topic.snippet.ifBlank { "Detail tambahan tidak tersedia." },
                sourceName = if (topic.lang == "id") "Wikipedia Indonesia" else "Wikipedia English"
            )
    }

    private fun fetchWikipediaDetails(lang: String, query: String): ObjectSearchResponse? {
        return runCatching {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val searchUrl = URL(
                "https://$lang.wikipedia.org/w/api.php?action=query&list=search&srsearch=$encoded&srlimit=4&format=json"
            )
            val searchJson = httpGet(searchUrl) ?: return null
            val results = JSONObject(searchJson)
                .optJSONObject("query")
                ?.optJSONArray("search")
            if (results == null || results.length() == 0) return null

            val firstTitle = results.getJSONObject(0).optString("title").takeIf { it.isNotBlank() }
                ?: return null

            val related = mutableListOf<SearchTopicItem>()
            for (i in 1 until results.length()) {
                val item = results.getJSONObject(i)
                val t = item.optString("title").takeIf { it.isNotBlank() } ?: continue
                val snip = stripHtml(item.optString("snippet"))
                related.add(SearchTopicItem(title = t, snippet = snip, lang = lang))
            }

            val main = fetchSummaryByTitle(lang, firstTitle, query)
            main?.copy(relatedTopics = related) ?: ObjectSearchResponse(
                query = query,
                title = firstTitle,
                summary = stripHtml(results.getJSONObject(0).optString("snippet")),
                sourceName = if (lang == "id") "Wikipedia Indonesia" else "Wikipedia English",
                relatedTopics = related
            )
        }.getOrNull()
    }

    private fun fetchSummaryByTitle(lang: String, title: String, originalQuery: String): ObjectSearchResponse? {
        return runCatching {
            val titleEncoded = URLEncoder.encode(title.replace(' ', '_'), "UTF-8")
            val summaryUrl = URL("https://$lang.wikipedia.org/api/rest_v1/page/summary/$titleEncoded")
            val summaryJson = httpGet(summaryUrl) ?: return null
            val obj = JSONObject(summaryJson)
            val extract = obj.optString("extract").takeIf { it.isNotBlank() } ?: return null
            val description = obj.optString("description").takeIf { it.isNotBlank() }

            ObjectSearchResponse(
                query = originalQuery,
                title = obj.optString("title").ifBlank { title },
                description = description,
                summary = extract,
                sourceName = if (lang == "id") "Wikipedia Indonesia" else "Wikipedia English"
            )
        }.getOrNull()
    }

    private fun stripHtml(raw: String): String {
        return raw
            .replace(Regex("<[^>]*>"), "")
            .replace("&quot;", "\"")
            .replace("&amp;", "&")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .trim()
    }

    private fun httpGet(url: URL): String? {
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("User-Agent", "whoareu-android/1.0 (https://github.com/joemurdox2026/whouare)")
            setRequestProperty("Accept", "application/json")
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
