package com.whouare.app.ml

import java.net.URI

/**
 * Parser & pendeteksi keamanan offline untuk kode QRIS (EMVCo TLV) dan QR umum.
 *
 * Dirancang untuk mencegah penipuan, phishing, dan malware HP:
 * - Tidak pernah membuka tautan otomatis.
 * - Memvalidasi struktur TLV EMVCo, checksum CRC-16/CCITT-FALSE, NMID (format ID + digit),
 *   mata uang IDR (360), kode negara (ID), serta deteksi URL tersembunyi/kata penipuan.
 * - Mendeteksi skema berbahaya (javascript:, intent://, file:, tel:, sms:, dll.),
 *   unduhan file berbahaya (.apk/.xapk/.zip/.exe), IP langsung, punycode (xn--),
 *   spoofing "@", domain pemendek URL, dan penyamaran merek bank/e-wallet/pemerintah Indonesia.
 */
object QrisParser {

    private val shortenerDomains = setOf(
        "bit.ly", "tinyurl.com", "t.co", "s.id", "cutt.ly", "rb.gy", "is.gd",
        "shorturl.at", "goo.gl", "lynk.id", "rebrand.ly", "tiny.cc", "ow.ly", "buff.ly"
    )

    private val suspiciousUrlKeywords = listOf(
        "login", "verify", "verifikasi", "undian", "hadiah", "saldo", "gratis",
        "claim", "klaim", "update-bank", "blokir", "diblokir", "suspend",
        "pin", "otp", "password", "katasandi", "kaget", "bonus", "slot", "gacor", "judi"
    )

    private val dangerousExtensions = listOf(
        ".apk", ".xapk", ".apkm", ".dex", ".jar", ".exe", ".bat", ".sh", ".scr", ".msi", ".dmg"
    )

    private val suspiciousTlds = setOf(
        "xyz", "top", "click", "loan", "zip", "mov", "icu", "vip", "sbs", "cfd",
        "tk", "ml", "ga", "cf", "gq", "monster", "buzz", "rest", "work", "support"
    )

    private val suspiciousMerchantKeywords = listOf(
        "dana kaget", "admin", "cs bank", "customer service", "undian", "hadiah",
        "verifikasi", "saldo gratis", "pinjol", "slot", "gacor", "judi", "togel",
        "bantuan resmi", "tilang", "bpjs gratis", "pajak online"
    )

    // Pasangan kata kunci merek sensitif -> domain resmi yang sah
    private val protectedBrands = mapOf(
        "bca" to listOf("bca.co.id", "klikbca.com", "mybca.bca.co.id"),
        "bri" to listOf("bri.co.id", "brimo.bri.co.id"),
        "bni" to listOf("bni.co.id"),
        "mandiri" to listOf("bankmandiri.co.id", "livin.bankmandiri.co.id"),
        "bsi" to listOf("bankbsi.co.id"),
        "dana" to listOf("dana.id"),
        "ovo" to listOf("ovo.id"),
        "gopay" to listOf("gopay.co.id", "gojek.com"),
        "shopeepay" to listOf("shopee.co.id", "shopeepay.co.id"),
        "linkaja" to listOf("linkaja.id"),
        "qris" to listOf("qris.id", "bi.go.id", "aspi-indonesia.or.id"),
        "pajak" to listOf("pajak.go.id"),
        "bpjs" to listOf("bpjs-kesehatan.go.id", "bpjsketenagakerjaan.go.id"),
        "pln" to listOf("pln.co.id")
    )

    private val nmidRegex = Regex("""^ID\d{10,16}$""", RegexOption.IGNORE_CASE)
    private val ipHostRegex = Regex("""^\d{1,3}(\.\d{1,3}){3}$""")
    private val embeddedUrlRegex = Regex("""(https?://|www\.|bit\.ly|s\.id|\.apk)""", RegexOption.IGNORE_CASE)

    fun isShortenerUrl(urlOrPayload: String): Boolean {
        val host = extractHost(urlOrPayload) ?: return false
        return shortenerDomains.any { host == it || host.endsWith(".$it") }
    }

    fun parse(rawPayload: String): QrisInfo {
        val trimmed = rawPayload.trim()
        if (trimmed.isEmpty()) {
            return QrisInfo(
                rawPayload = trimmed,
                isQris = false,
                safetyLevel = QrisSafetyLevel.CAUTION,
                riskScore = 50,
                safetyReasons = listOf("Isi QR kosong atau tidak terbaca."),
                recommendations = listOf("Ulangi pemindaian di tempat yang cukup terang.")
            )
        }

        val looksLikeEmv = trimmed.startsWith("0002") && trimmed.contains("6304")
        if (!looksLikeEmv) {
            return analyzeNonQrisPayload(trimmed)
        }

        val topTags = parseTlv(trimmed)
        if (topTags.isEmpty()) {
            return QrisInfo(
                rawPayload = trimmed,
                isQris = false,
                safetyLevel = QrisSafetyLevel.DANGEROUS,
                riskScore = 90,
                safetyReasons = listOf("Format EMVCo tidak valid atau telah dirusak."),
                recommendations = listOf("Jangan melakukan pembayaran menggunakan kode ini.")
            )
        }

        val formatIndicator = topTags["00"]
        val initiation = topTags["01"]
        val qrType = when (initiation) {
            "11" -> "Statis"
            "12" -> "Dinamis"
            else -> null
        }

        val mcc = topTags["52"]
        val currencyCode = topTags["53"]
        val currencyLabel = when (currencyCode) {
            "360" -> "IDR (Rupiah)"
            "840" -> "USD"
            "702" -> "SGD"
            null -> null
            else -> "Kode $currencyCode"
        }

        val amount = topTags["54"]
        val countryCode = topTags["58"]
        val merchantName = topTags["59"]
        val merchantCity = topTags["60"]
        val postalCode = topTags["61"]
        val crcValue = topTags["63"]?.uppercase()
        val crcValid = verifyCrc16(trimmed, crcValue)

        var nmid: String? = null
        var merchantId: String? = null
        var providerHint: String? = null

        for (tagNum in 26..51) {
            val tagKey = tagNum.toString().padStart(2, '0')
            val rawMerchantField = topTags[tagKey] ?: continue
            val subTags = parseTlv(rawMerchantField)
            val guid = subTags["00"]
            val sub01 = subTags["01"]
            val sub02 = subTags["02"]

            if (tagKey == "51") {
                if (sub02 != null) nmid = sub02
                if (guid != null && providerHint == null) {
                    providerHint = formatProviderHint(guid)
                }
            } else {
                if (providerHint == null && guid != null) {
                    providerHint = formatProviderHint(guid)
                }
                if (merchantId == null && sub01 != null) {
                    merchantId = sub01
                }
                if (nmid == null && sub02 != null && sub02.startsWith("ID", ignoreCase = true)) {
                    nmid = sub02
                }
            }
        }

        val additionalRaw = topTags["62"]
        val additionalTags = additionalRaw?.let { parseTlv(it) }.orEmpty()
        val billNumber = additionalTags["01"]
        val terminalId = additionalTags["07"]

        val reasons = mutableListOf<String>()
        val recommendations = mutableListOf<String>()
        var riskScore = 0

        if (formatIndicator != "01") {
            riskScore += 20
            reasons.add("Indikator format EMVCo bukan 01 ($formatIndicator).")
        }

        if (crcValid == false) {
            riskScore += 75
            reasons.add("Checksum CRC-16 TIDAK COCOK — QRIS kemungkinan palsu, rusak, atau telah dimodifikasi.")
        } else if (crcValid == true) {
            reasons.add("Checksum CRC-16 valid (struktur data tidak rusak).")
        } else {
            riskScore += 35
            reasons.add("Checksum CRC-16 tidak ditemukan.")
        }

        if (countryCode != null && !countryCode.equals("ID", ignoreCase = true)) {
            riskScore += 25
            reasons.add("Kode negara bukan Indonesia ($countryCode).")
        }
        if (currencyCode != null && currencyCode != "360") {
            riskScore += 25
            reasons.add("Mata uang bukan Rupiah ($currencyLabel).")
        }

        if (merchantName.isNullOrBlank()) {
            riskScore += 30
            reasons.add("Nama merchant tidak tercantum.")
        } else {
            val lowerMerchant = merchantName.lowercase()
            val matchedScamWord = suspiciousMerchantKeywords.firstOrNull { lowerMerchant.contains(it) }
            if (matchedScamWord != null) {
                riskScore += 45
                reasons.add("Nama merchant mengandung kata berisiko penipuan (\"$matchedScamWord\").")
            }
        }

        // Cek URL / tautan tersembunyi di dalam field teks QRIS
        val combinedTextFields = listOfNotNull(merchantName, merchantCity, additionalRaw).joinToString(" ")
        if (embeddedUrlRegex.containsMatchIn(combinedTextFields)) {
            riskScore += 55
            reasons.add("Terdeteksi URL / tautan mencurigakan terselip di dalam data teks QRIS!")
        }

        if (nmid.isNullOrBlank()) {
            riskScore += 25
            reasons.add("NMID (ID...) tidak ditemukan di dalam payload.")
        } else if (!nmidRegex.matches(nmid.trim())) {
            riskScore += 25
            reasons.add("Format NMID tidak lazim: $nmid (normalnya diawali ID diikuti 10–16 digit).")
        } else {
            reasons.add("NMID terdeteksi sesuai format: $nmid.")
        }

        if (qrType == "Dinamis" && amount != null) {
            val numAmount = amount.toDoubleOrNull()
            if (numAmount != null && numAmount >= 500_000.0) {
                riskScore += 15
                reasons.add("QRIS Dinamis dengan nominal cukup besar (Rp $amount) — periksa ulang sebelum membayar.")
            } else {
                reasons.add("QRIS Dinamis dengan nominal otomatis: Rp $amount.")
            }
        }

        val finalScore = riskScore.coerceIn(0, 100)
        val safetyLevel = when {
            finalScore >= 60 -> QrisSafetyLevel.DANGEROUS
            finalScore >= 25 -> QrisSafetyLevel.CAUTION
            else -> QrisSafetyLevel.SAFE
        }

        when (safetyLevel) {
            QrisSafetyLevel.DANGEROUS -> {
                recommendations.add("HENTIKAN transaksi dan jangan scan di aplikasi bank/e-wallet.")
                recommendations.add("Laporkan ke kasir/pemilik toko bila stiker QRIS tampak tertimpa atau mencurigakan.")
            }
            QrisSafetyLevel.CAUTION -> {
                recommendations.add("Konfirmasi langsung nama merchant ke kasir/penerima sebelum mentransfer.")
                recommendations.add("Pastikan stiker QRIS tidak berupa tempelan ganda.")
            }
            else -> {
                recommendations.add("Pastikan nama merchant di layar aplikasi pembayaran sama dengan toko tempat Anda membayar.")
                recommendations.add("Untuk transaksi besar, konfirmasi nama & nominal ke kasir.")
            }
        }

        return QrisInfo(
            rawPayload = trimmed,
            isQris = true,
            safetyLevel = safetyLevel,
            riskScore = finalScore,
            safetyReasons = reasons,
            recommendations = recommendations,
            merchantName = merchantName,
            merchantCity = merchantCity,
            nmid = nmid,
            merchantId = merchantId,
            qrType = qrType,
            currency = currencyLabel,
            amount = amount,
            countryCode = countryCode,
            mcc = mcc,
            postalCode = postalCode,
            crcValid = crcValid,
            crcValue = crcValue,
            billNumber = billNumber,
            terminalId = terminalId,
            providerHint = providerHint
        )
    }

    private fun analyzeNonQrisPayload(payload: String): QrisInfo {
        val lower = payload.lowercase()
        val reasons = mutableListOf<String>()
        val recommendations = mutableListOf<String>()
        var riskScore = 0

        // 1. Deteksi skema berbahaya (non-HTTP) yang dapat memicu aksi berbahaya di HP
        when {
            lower.startsWith("javascript:") || lower.startsWith("data:") || lower.startsWith("file:") -> {
                return QrisInfo(
                    rawPayload = payload,
                    isQris = false,
                    safetyLevel = QrisSafetyLevel.DANGEROUS,
                    riskScore = 95,
                    safetyReasons = listOf("Skema URI berbahaya terdeteksi — berisiko eksekusi skrip atau akses file lokal."),
                    recommendations = listOf("JANGAN membuka atau menyalin kode ini ke browser.")
                )
            }
            lower.startsWith("intent://") || lower.startsWith("content://") -> {
                return QrisInfo(
                    rawPayload = payload,
                    isQris = false,
                    safetyLevel = QrisSafetyLevel.DANGEROUS,
                    riskScore = 90,
                    safetyReasons = listOf("Kode mencoba memicu aplikasi / perintah Android secara langsung (intent://)."),
                    recommendations = listOf("Jangan jalankan tautan ini — berisiko membuka aplikasi berbahaya atau phishing.")
                )
            }
            lower.startsWith("sms:") || lower.startsWith("smsto:") -> {
                return QrisInfo(
                    rawPayload = payload,
                    isQris = false,
                    safetyLevel = QrisSafetyLevel.CAUTION,
                    riskScore = 55,
                    safetyReasons = listOf("Kode ini mengarahkan untuk mengirim SMS otomatis (bukan QRIS pembayaran)."),
                    recommendations = listOf("Periksa nomor tujuan — jangan kirim SMS yang berisi OTP/data pribadi.")
                )
            }
            lower.startsWith("tel:") -> {
                return QrisInfo(
                    rawPayload = payload,
                    isQris = false,
                    safetyLevel = QrisSafetyLevel.CAUTION,
                    riskScore = 45,
                    safetyReasons = listOf("Kode ini memicu panggilan telepon (bukan QRIS pembayaran)."),
                    recommendations = listOf("Pastikan nomor telepon resmi sebelum menelepon.")
                )
            }
            lower.startsWith("wifi:") -> {
                return QrisInfo(
                    rawPayload = payload,
                    isQris = false,
                    safetyLevel = QrisSafetyLevel.CAUTION,
                    riskScore = 40,
                    safetyReasons = listOf("Kode ini berisi konfigurasi jaringan Wi-Fi (bukan QRIS pembayaran)."),
                    recommendations = listOf("Hanya hubungkan ke Wi-Fi terpercaya untuk menghindari sadap data.")
                )
            }
            lower.startsWith("bitcoin:") || lower.startsWith("ethereum:") || lower.startsWith("upi://") -> {
                return QrisInfo(
                    rawPayload = payload,
                    isQris = false,
                    safetyLevel = QrisSafetyLevel.CAUTION,
                    riskScore = 60,
                    safetyReasons = listOf("Kode mengarah ke pembayaran non-QRIS (kripto / luar negeri)."),
                    recommendations = listOf("Waspada penipuan pembayaran — transaksi kripto tidak dapat dibatalkan.")
                )
            }
        }

        val isUrl = lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("www.")
        if (!isUrl) {
            reasons.add("Kode ini bukan QRIS pembayaran (berisi teks biasa / kode lain).")
            recommendations.add("Jangan masukkan kode ini ke aplikasi bank jika tidak jelas asalnya.")
            return QrisInfo(
                rawPayload = payload,
                isQris = false,
                safetyLevel = QrisSafetyLevel.INFO,
                riskScore = 15,
                safetyReasons = reasons,
                recommendations = recommendations
            )
        }

        // 2. Analisis mendalam URL anti-phishing & anti-malware
        val host = extractHost(payload)
        val tld = host?.substringAfterLast('.', "")?.lowercase().orEmpty()

        if (lower.startsWith("http://")) {
            riskScore += 30
            reasons.add("Tautan memakai HTTP tanpa enkripsi (bukan HTTPS).")
        }
        if (payload.contains("@")) {
            riskScore += 60
            reasons.add("Tautan memakai simbol \"@\" untuk menyamarkan alamat website asli (trik phishing).")
        }
        if (host != null && ipHostRegex.matches(host)) {
            riskScore += 65
            reasons.add("Tautan langsung mengarah ke alamat IP ($host), bukan nama domain resmi.")
        }
        if (host != null && host.contains("xn--")) {
            riskScore += 60
            reasons.add("Tautan memakai karakter punycode (xn--) — sering dipakai untuk memalsukan domain!")
        }
        if (host != null && shortenerDomains.any { host == it || host.endsWith(".$it") }) {
            riskScore += 35
            reasons.add("Menggunakan pemendek tautan (short URL) yang menyembunyikan tujuan asli.")
        }
        val dangerousExt = dangerousExtensions.firstOrNull { lower.contains(it) }
        if (dangerousExt != null) {
            riskScore += 85
            reasons.add("BAHAYA: Tautan mengarah ke unduhan file $dangerousExt — berisiko malware pencuri data HP!")
        }
        val matchedKeyword = suspiciousUrlKeywords.firstOrNull { lower.contains(it) }
        if (matchedKeyword != null) {
            riskScore += 50
            reasons.add("Mengandung kata kunci rawan penipuan (\"$matchedKeyword\").")
        }
        if (tld in suspiciousTlds && (matchedKeyword != null || riskScore > 0)) {
            riskScore += 25
            reasons.add("Menggunakan domain berisiko tinggi (.$tld).")
        }

        // Cek penyamaran merek bank / e-wallet / instansi Indonesia
        if (host != null) {
            for ((brand, officialDomains) in protectedBrands) {
                val mentionsBrand = lower.contains(brand)
                val isOfficial = officialDomains.any { official ->
                    host == official || host.endsWith(".$official")
                }
                if (mentionsBrand && !isOfficial && (matchedKeyword != null || tld in suspiciousTlds || lower.contains("bank"))) {
                    riskScore += 60
                    reasons.add("Indikasi PENYAMARAN merek \"$brand\" pada domain tidak resmi ($host)!")
                    break
                }
            }
        }

        if (reasons.isEmpty()) {
            reasons.add("Tautan web biasa (bukan QRIS pembayaran). Periksa domain ($host) sebelum membuka.")
        }

        val finalScore = riskScore.coerceIn(0, 100)
        val level = when {
            finalScore >= 60 -> QrisSafetyLevel.DANGEROUS
            finalScore >= 25 -> QrisSafetyLevel.CAUTION
            else -> QrisSafetyLevel.INFO
        }

        when (level) {
            QrisSafetyLevel.DANGEROUS -> {
                recommendations.add("JANGAN buka tautan ini dan JANGAN mengunduh file apa pun.")
                recommendations.add("Jangan pernah memasukkan PIN, OTP, atau password di halaman dari QR tak dikenal.")
            }
            QrisSafetyLevel.CAUTION -> {
                recommendations.add("Periksa alamat domain tujuan sebenarnya sebelum membuka.")
                recommendations.add("Waspada jika halaman meminta login, izin install aplikasi, atau data pribadi.")
            }
            else -> {
                recommendations.add("Pastikan Anda mengenal sumber QR sebelum membuka tautan.")
            }
        }

        return QrisInfo(
            rawPayload = payload,
            isQris = false,
            safetyLevel = level,
            riskScore = finalScore,
            safetyReasons = reasons,
            recommendations = recommendations,
            detectedUrlHost = host
        )
    }

    fun extractHost(rawUrl: String): String? {
        return runCatching {
            val normalized = if (rawUrl.startsWith("www.", ignoreCase = true)) "https://$rawUrl" else rawUrl
            val uri = URI(normalized)
            uri.host?.lowercase()?.trim()
        }.getOrNull()
    }

    fun parseTlv(data: String): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        var index = 0
        while (index + 4 <= data.length) {
            val tag = data.substring(index, index + 2)
            val lengthStr = data.substring(index + 2, index + 4)
            val length = lengthStr.toIntOrNull() ?: break
            val valueStart = index + 4
            val valueEnd = valueStart + length
            if (valueEnd > data.length) break
            result[tag] = data.substring(valueStart, valueEnd)
            index = valueEnd
        }
        return result
    }

    fun verifyCrc16(fullPayload: String, expectedHex: String?): Boolean? {
        if (expectedHex == null || expectedHex.length != 4) return null
        val crcTagIndex = fullPayload.lastIndexOf("6304")
        if (crcTagIndex < 0 || crcTagIndex + 8 > fullPayload.length) return null
        val dataToCheck = fullPayload.substring(0, crcTagIndex + 4)
        val calculated = computeCrc16(dataToCheck)
        return calculated.equals(expectedHex, ignoreCase = true)
    }

    fun computeCrc16(data: String): String {
        var crc = 0xFFFF
        for (byte in data.toByteArray(Charsets.UTF_8)) {
            crc = crc xor ((byte.toInt() and 0xFF) shl 8)
            for (bit in 0 until 8) {
                crc = if ((crc and 0x8000) != 0) {
                    ((crc shl 1) xor 0x1021) and 0xFFFF
                } else {
                    (crc shl 1) and 0xFFFF
                }
            }
        }
        return crc.toString(16).uppercase().padStart(4, '0')
    }

    private fun formatProviderHint(guid: String): String {
        return guid
            .replace("ID.CO.QRIS.WWW", "QRIS Nasional")
            .replace("COM.", "")
            .replace("ID.CO.", "")
            .replace(".WWW", "")
            .trim()
    }
}
