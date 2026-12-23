package com.whouare.app.ml

import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

/**
 * Client gratis (tanpa API key) untuk mencari detail produk dari barcode
 * (EAN-13 / EAN-8 / UPC-A / ISBN) seperti cara kerja Google Lens:
 * 1. Open Food Facts API v2 (produk makanan/minuman, termasuk produk Indonesia seperti AQUA/Le Minerale).
 * 2. Open Library API (khusus barcode ISBN buku: 978... / 979...).
 */
object BarcodeProductClient {

    fun lookup(barcode: String, formatLabel: String = "Barcode"): BarcodeProductInfo {
        val clean = barcode.trim()
        if (clean.isEmpty()) {
            return BarcodeProductInfo(
                barcode = barcode,
                formatLabel = formatLabel,
                notFoundMessage = "Kode barcode kosong."
            )
        }

        // 1. Jika ISBN buku (13 digit diawali 978 atau 979), cari di Open Library
        if (clean.length == 13 && (clean.startsWith("978") || clean.startsWith("979"))) {
            fetchOpenLibrary(clean, formatLabel)?.let { return it }
        }

        // 2. Cari di Open Food Facts Indonesia, lalu Global
        fetchOpenFoodFacts("id", clean, formatLabel)?.let { return it }
        fetchOpenFoodFacts("world", clean, formatLabel)?.let { return it }

        return BarcodeProductInfo(
            barcode = clean,
            formatLabel = formatLabel,
            notFoundMessage = "Produk dengan barcode $clean belum terdaftar di database Open Food Facts / Open Library. Anda bisa arahkan kotak siku ke label/nama produk dan aktifkan Vision AI di pengaturan (ikon ⚙️)."
        )
    }

    private fun fetchOpenFoodFacts(region: String, barcode: String, formatLabel: String): BarcodeProductInfo? {
        return runCatching {
            val url = URL("https://$region.openfoodfacts.org/api/v2/product/$barcode.json")
            val body = httpGet(url) ?: return null
            val root = JSONObject(body)
            if (root.optInt("status", 0) != 1) return null

            val product = root.optJSONObject("product") ?: return null
            val name = product.optString("product_name_id")
                .ifBlank { product.optString("product_name") }
                .takeIf { it.isNotBlank() } ?: return null

            val brand = product.optString("brands").takeIf { it.isNotBlank() }
            val quantity = product.optString("quantity").takeIf { it.isNotBlank() }
            val category = product.optString("categories")
                .split(",")
                .map { it.trim() }
                .firstOrNull { it.isNotBlank() }
            val manufacturer = product.optString("manufacturing_places")
                .ifBlank { product.optString("origins") }
                .ifBlank { product.optString("countries") }
                .takeIf { it.isNotBlank() }
            val ingredients = product.optString("ingredients_text_id")
                .ifBlank { product.optString("ingredients_text") }
                .takeIf { it.isNotBlank() }
            val nutriScore = product.optString("nutriscore_grade")
                .takeIf { it.isNotBlank() && it.length <= 2 }
                ?.uppercase()
            val allergens = product.optString("allergens")
                .replace("en:", "")
                .replace("id:", "")
                .takeIf { it.isNotBlank() }

            BarcodeProductInfo(
                barcode = barcode,
                formatLabel = formatLabel,
                productName = name,
                brand = brand,
                quantity = quantity,
                category = category,
                manufacturer = manufacturer,
                ingredients = ingredients,
                nutriScore = nutriScore,
                allergens = allergens,
                source = "Open Food Facts ($region)"
            )
        }.getOrNull()
    }

    private fun fetchOpenLibrary(isbn: String, formatLabel: String): BarcodeProductInfo? {
        return runCatching {
            val url = URL("https://openlibrary.org/api/books?bibkeys=ISBN:$isbn&format=json&jscmd=data")
            val body = httpGet(url) ?: return null
            val bookObj = JSONObject(body).optJSONObject("ISBN:$isbn") ?: return null
            val title = bookObj.optString("title").takeIf { it.isNotBlank() } ?: return null

            val authorsArray = bookObj.optJSONArray("authors")
            val authors = if (authorsArray != null && authorsArray.length() > 0) {
                (0 until authorsArray.length())
                    .mapNotNull { authorsArray.optJSONObject(it)?.optString("name")?.takeIf(String::isNotBlank) }
                    .joinToString(", ")
                    .takeIf { it.isNotBlank() }
            } else null

            val publishersArray = bookObj.optJSONArray("publishers")
            val publisher = if (publishersArray != null && publishersArray.length() > 0) {
                publishersArray.optJSONObject(0)?.optString("name")?.takeIf { it.isNotBlank() }
            } else null

            val publishDate = bookObj.optString("publish_date").takeIf { it.isNotBlank() }
            val pages = bookObj.optInt("number_of_pages", 0).takeIf { it > 0 }

            BarcodeProductInfo(
                barcode = isbn,
                formatLabel = "ISBN Buku",
                productName = title,
                brand = authors?.let { "Penulis: $it" },
                manufacturer = publisher?.let { pub ->
                    if (publishDate != null) "$pub ($publishDate)" else pub
                },
                quantity = pages?.let { "$it halaman" },
                category = "Buku",
                source = "Open Library"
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
