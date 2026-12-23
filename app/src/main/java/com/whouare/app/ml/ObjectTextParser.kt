package com.whouare.app.ml

/**
 * Parser offline murni Kotlin untuk:
 * 1. Menerjemahkan dan memprioritaskan label ML Kit Image Labeling ke Bahasa Indonesia
 *    (mencegah label terlalu umum seperti "Tableware" mengalahkan "Botol" / "Air Mineral Botol").
 * 2. Membersihkan teks OCR dari noise/karakter acak.
 * 3. Mengenali produk kemasan (terutama Air Mineral Botol: merek, volume, produsen, kandungan, BPOM).
 * 4. Mengenali petunjuk merek/model kendaraan (mis. BYD Atto 1, Honda PCX) dari teks OCR.
 * 5. Mengenali Remote Kontrol TV / AC / STB dari teks tombol (agar tidak salah jadi "Ponsel").
 * 6. Mengekstrak perkiraan Judul, Penulis, dan Penerbit buku (atau Buku Tulis) dari teks OCR.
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
        "water bottle" to "Botol Air",
        "plastic bottle" to "Botol Plastik",
        "glass bottle" to "Botol Kaca",
        "bottle" to "Botol",
        "bottled water" to "Air Mineral Botol",
        "mineral water" to "Air Mineral",
        "drinking water" to "Air Minum",
        "water" to "Air",
        "beverage" to "Minuman",
        "drink" to "Minuman",
        "soft drink" to "Minuman Kemasan",
        "liquid" to "Cairan",
        "fluid" to "Cairan",
        "can" to "Kaleng Minuman",
        "tin" to "Kaleng",
        "tableware" to "Wadah Minum / Peralatan",
        "drinkware" to "Wadah Minum",
        "serveware" to "Wadah Saji",
        "dishware" to "Peralatan Makan",
        "container" to "Wadah / Kemasan",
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
        "pen" to "Pulpen / Pena",
        "pencil" to "Pensil",
        "glasses" to "Kacamata",
        "wheel" to "Roda",
        "tire" to "Ban"
    )

    // Label terlalu umum yang tidak boleh mengalahkan label objek spesifik (mis. "Bottle", "Car", "Book")
    private val genericLowPriorityLabels = setOf(
        "tableware", "drinkware", "serveware", "dishware", "barware",
        "liquid", "fluid", "solution", "container", "plastic", "glass",
        "cylinder", "product", "material", "rectangle", "font", "package",
        "packaging", "label", "property", "asset", "object", "commodity",
        "circle", "line", "pattern", "symmetry", "wood", "metal", "cap", "lid"
    )

    private val waterBottleLabelKeywords = setOf(
        "water bottle", "plastic bottle", "glass bottle", "bottle",
        "bottled water", "mineral water", "drinking water"
    )

    private val waterContextLabels = setOf(
        "water", "liquid", "fluid", "drink", "beverage", "soft drink",
        "drinkware", "tableware", "container", "cap"
    )

    // Merek air mineral populer di Indonesia + kata kunci label
    private val mineralWaterBrands = listOf(
        "LE MINERALE" to "Le Minerale",
        "LEMINERALE" to "Le Minerale",
        "AQUA" to "AQUA",
        "PRISTINE" to "Pristine",
        "CRYSTALLINE" to "Crystalline",
        "CRYSTALIN" to "Crystalline",
        "NESTLE PURE LIFE" to "Nestlé Pure Life",
        "PURE LIFE" to "Nestlé Pure Life",
        "CLEO" to "Cleo",
        "ADES" to "Ades",
        "CLUB" to "Club",
        "AMIDIS" to "Amidis",
        "EVIAN" to "Evian",
        "FIJI" to "Fiji",
        "EQUIL" to "Equil",
        "PRIMA" to "Prima",
        "OASIS" to "Oasis",
        "RON88" to "Ron88",
        "RON 88" to "Ron88",
        "SANQUA" to "Sanqua",
        "VIT" to "VIT",
        "ALFA" to "Alfamart Air Mineral",
        "INDOMARET" to "Indomaret Air Mineral"
    )

    private val mineralWaterTextKeywords = listOf(
        "air mineral", "mineral water", "air minum", "amdk",
        "dalam kemasan", "pegungan", "pegunungan", "purified water",
        "spring water", "ph 8", "ph8", "oksigen"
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
        Regex("""\bYAMAHA\s+FAZZIO\b""", RegexOption.IGNORE_CASE) to "Yamaha Fazzio",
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
        "buku tulis", "notebook", "exercise book", "sidu", "kiky", "vision",
        "catatan", "note book", "spiral"
    )

    private val authorPrefixes = listOf("penulis", "author", "karya", "oleh", "written by", "by ")
    private val publisherKeywords = listOf(
        "penerbit", "publisher", "published by", "gramedia", "erlangga", "mizan",
        "elex media", "kompas", "bentang", "gagasmedia", "andi offset"
    )

    private val ambiguousPhoneLabels = setOf("mobile phone", "smartphone", "phone")

    private val volumeRegex = Regex("""\b(\d{2,4}\s?(?:ml|l|liter|ltr|gr|g|kg))\b""", RegexOption.IGNORE_CASE)
    private val bpomRegex = Regex("""\bBPOM\s*(?:RI)?\s*(?:MD|ML|NA|TR)?\s*[0-9]{6,15}\b""", RegexOption.IGNORE_CASE)
    private val producerPrefixes = listOf(
        "diproduksi oleh", "produksi oleh", "diproduksi", "manufactured by", "produced by", "pabrikan"
    )
    private val ingredientPrefixes = listOf(
        "komposisi", "kandungan", "ingredients", "mengandung", "bahan"
    )

    fun translateLabel(rawLabel: String): String {
        val key = rawLabel.trim().lowercase()
        return labelTranslations[key] ?: rawLabel.trim()
    }

    /**
     * Membersihkan baris teks OCR agar bebas dari karakter acak/noise 1-2 huruf.
     */
    fun cleanOcrLines(rawLines: List<String>): List<String> {
        return rawLines
            .map { it.replace(Regex("\\s+"), " ").trim() }
            .filter { line ->
                val alnumCount = line.count { it.isLetterOrDigit() }
                val hasLetter = line.any { it.isLetter() }
                line.length >= 3 && alnumCount >= 2 && hasLetter
            }
            .distinctBy { it.lowercase() }
    }

    fun buildObjectResult(
        rawLabels: List<Pair<String, Float>>,
        recognizedLines: List<String>
    ): ObjectAnalysisResult {
        val cleanedLines = cleanOcrLines(recognizedLines)
        val fullText = cleanedLines.joinToString(" ")

        // Urutkan label: prioritaskan label spesifik di atas label terlalu umum seperti "Tableware"
        val prioritizedLabels = rawLabels
            .sortedWith(
                compareBy<Pair<String, Float>> { (raw, _) ->
                    if (raw.trim().lowercase() in genericLowPriorityLabels) 1 else 0
                }.thenByDescending { it.second }
            )
            .map { (raw, conf) ->
                ObjectLabel(
                    labelId = translateLabel(raw),
                    originalLabel = raw,
                    confidence = conf.coerceIn(0f, 1f)
                )
            }
            .distinctBy { it.labelId.lowercase() }
            .take(5)

        val matchedVehicle = findVehicleBrandModel(fullText)
        val remoteHint = detectRemoteControl(fullText)
        val productInfo = extractProductInfo(prioritizedLabels, cleanedLines, fullText)
        val bookInfo = if (productInfo?.productType == "Air Mineral Botol") {
            null
        } else {
            extractBookInfo(prioritizedLabels, cleanedLines, fullText)
        }

        val primaryLabel = prioritizedLabels.firstOrNull()
        val isAmbiguousPhoneGuess = primaryLabel != null &&
            ambiguousPhoneLabels.contains(primaryLabel.originalLabel.lowercase()) &&
            primaryLabel.confidence < 0.80f

        val primaryName = when {
            remoteHint != null -> remoteHint
            productInfo?.productType == "Air Mineral Botol" -> {
                if (!productInfo.brand.isNullOrBlank()) {
                    "Air Mineral Botol (${productInfo.brand})"
                } else {
                    "Air Mineral Botol"
                }
            }
            bookInfo?.isNotebookHint == true -> "Buku Tulis"
            matchedVehicle != null && primaryLabel != null ->
                "${primaryLabel.labelId} ($matchedVehicle)"
            matchedVehicle != null -> matchedVehicle
            bookInfo != null && (bookInfo.title != null || bookInfo.author != null || bookInfo.publisher != null) ->
                "Buku"
            isAmbiguousPhoneGuess -> "Perangkat Elektronik (Kemungkinan Ponsel/Remote)"
            primaryLabel != null -> primaryLabel.labelId
            cleanedLines.isNotEmpty() -> "Teks / Objek"
            else -> "Tidak Dikenali"
        }

        // Lengkapi query pencarian cerdas berbasis kesimpulan aplikasi
        val finalProductInfo = productInfo?.copy(
            suggestedSearchQuery = buildSuggestedQuery(
                productInfo = productInfo,
                bookInfo = bookInfo,
                matchedVehicle = matchedVehicle,
                primaryName = primaryName
            )
        )

        return ObjectAnalysisResult(
            primaryName = primaryName,
            primaryConfidence = if (remoteHint != null || productInfo?.productType == "Air Mineral Botol") {
                null
            } else {
                primaryLabel?.confidence
            },
            labels = prioritizedLabels,
            matchedBrandModel = matchedVehicle ?: productInfo?.brand,
            bookInfo = bookInfo,
            productInfo = finalProductInfo,
            detectedTextLines = cleanedLines.take(8)
        )
    }

    /**
     * Mengenali produk kemasan (terutama Air Mineral Botol) dari kombinasi label ML Kit + OCR.
     */
    fun extractProductInfo(
        labels: List<ObjectLabel>,
        lines: List<String>,
        fullText: String
    ): ProductInfo? {
        val lowerText = fullText.lowercase()
        val labelNames = labels.map { it.originalLabel.trim().lowercase() }.toSet()

        val matchedWaterBrand = mineralWaterBrands.firstOrNull { (key, _) ->
            Regex("""\b${Regex.escape(key)}\b""", RegexOption.IGNORE_CASE).containsMatchIn(fullText)
        }?.second

        val hasBottleLabel = labelNames.any { it in waterBottleLabelKeywords }
        val hasWaterContext = labelNames.any { it in waterContextLabels }
        val hasWaterText = mineralWaterTextKeywords.any { lowerText.contains(it) }

        val isMineralWaterBottle = matchedWaterBrand != null ||
            hasWaterText ||
            (hasBottleLabel && hasWaterContext) ||
            (labelNames.contains("water bottle")) ||
            (labelNames.contains("bottled water"))

        val volume = volumeRegex.find(fullText)?.value?.replace(Regex("\\s+"), " ")
        val bpomCode = bpomRegex.find(fullText)?.value?.replace(Regex("\\s+"), " ")

        var producer: String? = null
        var ingredients: String? = null
        for (line in lines) {
            val lower = line.lowercase()
            if (producer == null && (producerPrefixes.any { lower.contains(it) } ||
                    lower.startsWith("pt ") || lower.startsWith("pt."))) {
                producer = cleanMetadataValue(line, producerPrefixes)
            }
            if (ingredients == null && ingredientPrefixes.any { lower.contains(it) }) {
                ingredients = cleanMetadataValue(line, ingredientPrefixes)
            }
        }

        if (!isMineralWaterBottle && matchedWaterBrand == null && volume == null &&
            producer == null && ingredients == null && bpomCode == null
        ) {
            return null
        }

        val productType = when {
            isMineralWaterBottle -> "Air Mineral Botol"
            hasBottleLabel -> "Produk Botol / Minuman"
            else -> null
        }

        return ProductInfo(
            productType = productType,
            brand = matchedWaterBrand,
            volume = volume,
            producer = producer,
            ingredients = ingredients,
            bpomCode = bpomCode
        )
    }

    private fun buildSuggestedQuery(
        productInfo: ProductInfo?,
        bookInfo: BookInfo?,
        matchedVehicle: String?,
        primaryName: String
    ): String {
        return when {
            !productInfo?.brand.isNullOrBlank() && productInfo?.productType == "Air Mineral Botol" ->
                "${productInfo.brand} air mineral"
            productInfo?.productType == "Air Mineral Botol" ->
                "Air mineral botol"
            !bookInfo?.title.isNullOrBlank() ->
                listOfNotNull(bookInfo?.title, bookInfo?.author).joinToString(" ")
            !matchedVehicle.isNullOrBlank() ->
                matchedVehicle
            else -> primaryName
        }.trim()
    }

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
            val modelMatch = Regex(
                """\b(ATTO\s*1|ATTO\s*3|PCX|VARIO|NMAX|AEROX|SCOOPY|BEAT|DOLPHIN|SEAL)\b""",
                RegexOption.IGNORE_CASE
            ).find(fullText)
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
