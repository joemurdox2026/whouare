package com.whouare.app.ml

/**
 * Parser offline murni Kotlin untuk:
 * 1. Menerjemahkan label umum ML Kit Image Labeling ke Bahasa Indonesia.
 * 2. Mengenali petunjuk merek/model kendaraan (mis. BYD Atto 1, Honda PCX) dari teks OCR.
 * 3. Mengenali Remote Kontrol TV / AC / STB dari teks tombol (agar tidak salah jadi "Ponsel").
 * 4. Mengekstrak perkiraan Judul, Penulis, dan Penerbit buku (atau Buku Tulis) dari teks OCR.
 */
object ObjectTextParser {

    private val labelTranslations = mapOf(
        "car" to "Mobil",
        "vehicle" to "Kendaraan",
        "land vehicle" to "Kendaraan Darat",
        "sedan" to "Mobil Sedan",
        "suv" to "Mobil SUV",
        "electric vehicle" to "Kendaraan Listrik",
        "motorcycle" to "Sepeda Motor",
        "scooter" to "Skuter / Motor Matic",
        "moped" to "Sepeda Motor",
        "bicycle" to "Sepeda",
        "truck" to "Truk",
        "bus" to "Bus",
        "book" to "Buku",
        "publication" to "Buku / Publikasi",
        "novel" to "Novel",
        "magazine" to "Majalah",
        "notebook" to "Buku Tulis",
        "paper" to "Kertas / Dokumen",
        "document" to "Dokumen",
        "poster" to "Poster",
        "laptop" to "Laptop",
        "computer" to "Komputer",
        "mobile phone" to "Ponsel",
        "smartphone" to "Smartphone",
        "phone" to "Telepon",
        "remote control" to "Remote Kontrol",
        "remote" to "Remote Kontrol",
        "gadget" to "Perangkat Elektronik",
        "electronics" to "Elektronik",
        "watch" to "Jam Tangan",
        "clock" to "Jam",
        "bottle" to "Botol",
        "cup" to "Cangkir / Gelas",
        "mug" to "Mug",
        "chair" to "Kursi",
        "table" to "Meja",
        "desk" to "Meja Kerja",
        "bag" to "Tas",
        "backpack" to "Ransel",
        "shoe" to "Sepatu",
        "plant" to "Tanaman",
        "flower" to "Bunga",
        "cat" to "Kucing",
        "dog" to "Anjing",
        "food" to "Makanan",
        "drink" to "Minuman",
        "pen" to "Pulpen / Pena",
        "pencil" to "Pensil",
        "glasses" to "Kacamata",
        "wheel" to "Roda",
        "tire" to "Ban"
    )

    private val vehiclePatterns = listOf(
        Regex("""\bBYD\s+ATTO\s*1\b""", RegexOption.IGNORE_CASE) to "BYD Atto 1",
        Regex("""\bBYD\s+ATTO\s*3\b""", RegexOption.IGNORE_CASE) to "BYD Atto 3",
        Regex("""\bBYD\s+DOLPHIN\b""", RegexOption.IGNORE_CASE) to "BYD Dolphin",
        Regex("""\bBYD\s+SEAL\b""", RegexOption.IGNORE_CASE) to "BYD Seal",
        Regex("""\bBYD\s+M6\b""", RegexOption.IGNORE_CASE) to "BYD M6",
        Regex("""\bHONDA\s+PCX(\s*\d+)?\b""", RegexOption.IGNORE_CASE) to "Honda PCX",
        Regex("""\bHONDA\s+VARIO(\s*\d+)?\b""", RegexOption.IGNORE_CASE) to "Honda Vario",
        Regex("""\bHONDA\s+BEAT\b""", RegexOption.IGNORE_CASE) to "Honda BeAT",
        Regex("""\bHONDA\s+SCOOPY\b""", RegexOption.IGNORE_CASE) to "Honda Scoopy",
        Regex("""\bHONDA\s+ADV(\s*\d+)?\b""", RegexOption.IGNORE_CASE) to "Honda ADV",
        Regex("""\bYAMAHA\s+NMAX\b""", RegexOption.IGNORE_CASE) to "Yamaha NMAX",
        Regex("""\bYAMAHA\s+AEROX\b""", RegexOption.IGNORE_CASE) to "Yamaha Aerox",
        Regex("""\bYAMAHA\s+MIO\b""", RegexOption.IGNORE_CASE) to "Yamaha Mio",
        Regex("""\bYAMAHA\s+FACCIO\b|\bYAMAHA\s+FAZZIO\b""", RegexOption.IGNORE_CASE) to "Yamaha Fazzio",
        Regex("""\bTOYOTA\s+[A-Z0-9]+\b""", RegexOption.IGNORE_CASE) to null,
        Regex("""\bWULING\s+[A-Z0-9]+\b""", RegexOption.IGNORE_CASE) to null,
        Regex("""\bHYUNDAI\s+[A-Z0-9]+\b""", RegexOption.IGNORE_CASE) to null,
        Regex("""\bSUZUKI\s+[A-Z0-9]+\b""", RegexOption.IGNORE_CASE) to null,
        Regex("""\bKAWASAKI\s+[A-Z0-9]+\b""", RegexOption.IGNORE_CASE) to null,
        Regex("""\bVESPA\s+[A-Z0-9]+\b""", RegexOption.IGNORE_CASE) to null
    )

    private val knownBrands = listOf(
        "BYD", "HONDA", "YAMAHA", "TOYOTA", "SUZUKI", "KAWASAKI",
        "WULING", "HYUNDAI", "MITSUBISHI", "DAIHATSU", "NISSAN", "MAZDA", "TESLA", "VESPA"
    )

    private val tvRemoteKeywords = setOf(
        "MUTE", "VOL", "VOLUME", "CH", "CHANNEL", "HDMI", "SOURCE", "INPUT",
        "NETFLIX", "YOUTUBE", "PRIME", "DISNEY", "GUIDE", "SUBTITLE", "EXIT",
        "SLEEP", "INFO", "ASPECT", "AUDIO", "MENU", "AV", "STB", "REMOTE", "SMART", "TV",
        "POWER", "OK", "BACK", "HOME", "SETUP", "PLAY", "PAUSE", "STOP", "PREV", "NEXT"
    )

    private val acRemoteKeywords = setOf(
        "TEMP", "COOL", "HEAT", "DRY", "FAN", "SWING", "TURBO", "ECO",
        "TIMER", "QUIET", "MODE", "AIRFLOW", "SLEEP", "AUTO", "RESET", "CLOCK",
        "DAIKIN", "GREE", "MIDEA", "SHARP", "PANASONIC", "POLYTRON"
    )

    private val notebookKeywords = listOf(
        "buku tulis", "notebook", "exercise book", "siDU", "sidu", "kiky", "vision",
        "catatan", "note book", "spiral"
    )

    private val authorPrefixes = listOf("penulis", "author", "karya", "oleh", "written by", "by ")
    private val publisherKeywords = listOf(
        "penerbit", "publisher", "published by", "gramedia", "erlangga", "mizan",
        "elex media", "kompas", "bentang", "gagasmedia", "andi offset", "cv.", "pt."
    )

    private val ambiguousPhoneLabels = setOf("mobile phone", "smartphone", "phone")

    fun translateLabel(rawLabel: String): String {
        val key = rawLabel.trim().lowercase()
        return labelTranslations[key] ?: rawLabel.trim()
    }

    fun buildObjectResult(
        rawLabels: List<Pair<String, Float>>,
        recognizedLines: List<String>
    ): ObjectAnalysisResult {
        val cleanedLines = recognizedLines
            .map { it.trim() }
            .filter { it.length >= 2 }
            .distinct()

        val translatedLabels = rawLabels
            .sortedByDescending { it.second }
            .map { (raw, conf) ->
                ObjectLabel(
                    labelId = translateLabel(raw),
                    originalLabel = raw,
                    confidence = conf.coerceIn(0f, 1f)
                )
            }
            .distinctBy { it.labelId.lowercase() }
            .take(5)

        val fullText = cleanedLines.joinToString(" ")
        val matchedVehicle = findVehicleBrandModel(fullText)
        val remoteHint = detectRemoteControl(fullText)
        val bookInfo = extractBookInfo(translatedLabels, cleanedLines, fullText)

        val primaryLabel = translatedLabels.firstOrNull()
        val isAmbiguousPhoneGuess = primaryLabel != null &&
            ambiguousPhoneLabels.contains(primaryLabel.originalLabel.lowercase()) &&
            primaryLabel.confidence < 0.80f

        val primaryName = when {
            remoteHint != null -> remoteHint
            bookInfo?.isNotebookHint == true -> "Buku Tulis"
            matchedVehicle != null && primaryLabel != null ->
                "${primaryLabel.labelId} ($matchedVehicle)"
            matchedVehicle != null -> matchedVehicle
            bookInfo != null && (bookInfo.title != null || bookInfo.author != null || bookInfo.publisher != null) ->
                "Buku"
            // Hindari salah menyebut remote / perangkat kecil sebagai "Ponsel" saat keyakinan rendah
            isAmbiguousPhoneGuess -> "Perangkat Elektronik (Kemungkinan Ponsel/Remote)"
            primaryLabel != null -> primaryLabel.labelId
            cleanedLines.isNotEmpty() -> "Teks / Objek"
            else -> "Tidak Dikenali"
        }

        return ObjectAnalysisResult(
            primaryName = primaryName,
            primaryConfidence = if (remoteHint != null) null else primaryLabel?.confidence,
            labels = translatedLabels,
            matchedBrandModel = matchedVehicle,
            bookInfo = bookInfo,
            detectedTextLines = cleanedLines.take(6)
        )
    }

    /**
     * Mendeteksi petunjuk Remote Kontrol TV / STB / AC dari label tombol yang terbaca OCR.
     * Ini mencegah remote salah diklasifikasikan sebagai "Ponsel" oleh model label umum.
     */
    fun detectRemoteControl(fullText: String): String? {
        if (fullText.isBlank()) return null
        val tokens = fullText.uppercase()
            .split(Regex("[^A-Z0-9°+\\-]+"))
            .filter { it.isNotBlank() }
            .toSet()

        val acHits = tokens.count { it in acRemoteKeywords } +
            if (fullText.contains("°C", ignoreCase = true)) 1 else 0
        val tvHits = tokens.count { it in tvRemoteKeywords }

        return when {
            acHits >= 2 -> "Remote Kontrol AC"
            tvHits >= 2 -> "Remote Kontrol TV / STB"
            tokens.contains("REMOTE") -> "Remote Kontrol"
            else -> null
        }
    }

    fun findVehicleBrandModel(fullText: String): String? {
        if (fullText.isBlank()) return null

        for ((regex, canonicalName) in vehiclePatterns) {
            val match = regex.find(fullText)
            if (match != null) {
                return canonicalName ?: match.value
                    .lowercase()
                    .split(Regex("\\s+"))
                    .joinToString(" ") { word ->
                        word.replaceFirstChar { it.uppercase() }
                    }
            }
        }

        val upperTokens = fullText.uppercase().split(Regex("[^A-Z0-9]+")).filter { it.isNotBlank() }
        val foundBrand = knownBrands.firstOrNull { brand -> upperTokens.contains(brand) }
        if (foundBrand != null) {
            val modelMatch = Regex("""\b(ATTO\s*1|ATTO\s*3|PCX|VARIO|NMAX|AEROX|SCOOPY|BEAT|DOLPHIN|SEAL)\b""", RegexOption.IGNORE_CASE)
                .find(fullText)
            return if (modelMatch != null) {
                val brandPretty = if (foundBrand == "BYD") "BYD" else foundBrand.lowercase().replaceFirstChar { it.uppercase() }
                "$brandPretty ${modelMatch.value.uppercase()}"
            } else {
                if (foundBrand == "BYD") "BYD" else foundBrand.lowercase().replaceFirstChar { it.uppercase() }
            }
        }

        return null
    }

    fun extractBookInfo(
        labels: List<ObjectLabel>,
        lines: List<String>,
        fullText: String
    ): BookInfo? {
        val lowerText = fullText.lowercase()
        val isNotebook = notebookKeywords.any { lowerText.contains(it) } ||
            labels.any { it.originalLabel.equals("notebook", ignoreCase = true) }

        val looksLikeBook = isNotebook ||
            labels.any {
                val l = it.originalLabel.lowercase()
                l == "book" || l == "publication" || l == "novel" || l == "magazine"
            } ||
            lines.any { line ->
                val lower = line.lowercase()
                authorPrefixes.any { lower.contains(it) } ||
                    publisherKeywords.any { lower.contains(it) }
            }

        if (!looksLikeBook || lines.isEmpty()) {
            return if (isNotebook) BookInfo(isNotebookHint = true) else null
        }

        var author: String? = null
        var publisher: String? = null
        val candidateTitleLines = mutableListOf<String>()

        for (line in lines) {
            val lower = line.lowercase().trim()
            when {
                author == null && authorPrefixes.any { prefix ->
                    lower.startsWith(prefix) || lower.contains("$prefix:")
                } -> {
                    author = cleanMetadataValue(line, authorPrefixes)
                }
                publisher == null && publisherKeywords.any { lower.contains(it) } -> {
                    publisher = cleanMetadataValue(line, listOf("penerbit", "publisher", "published by"))
                }
                else -> {
                    if (line.length >= 3 && line.any { it.isLetter() }) {
                        candidateTitleLines.add(line)
                    }
                }
            }
        }

        val title = candidateTitleLines
            .take(2)
            .joinToString(" ")
            .takeIf { it.isNotBlank() }

        return BookInfo(
            title = title,
            author = author,
            publisher = publisher,
            isNotebookHint = isNotebook
        )
    }

    private fun cleanMetadataValue(rawLine: String, prefixes: List<String>): String {
        var cleaned = rawLine.trim()
        for (prefix in prefixes) {
            val regex = Regex("^${Regex.escape(prefix.trim())}\\s*[:\\-]?\\s*", RegexOption.IGNORE_CASE)
            cleaned = cleaned.replace(regex, "").trim()
        }
        return cleaned.ifBlank { rawLine.trim() }
    }
}
