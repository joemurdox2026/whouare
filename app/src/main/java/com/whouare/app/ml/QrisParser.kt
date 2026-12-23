package com.whouare.app.ml

/**
 * Parser offline untuk kode QRIS (standar EMVCo Merchant-Presented QR) dan QR umum.
 *
 * Pemeriksaan keamanan yang dilakukan secara offline:
 * 1. Validasi struktur TLV (Tag-Length-Value) & header format EMVCo ("00" = "01").
 * 2. Verifikasi checksum CRC-16/CCITT-FALSE (tag "63") untuk mendeteksi QRIS yang rusak/dimodifikasi.
 * 3. Pemeriksaan NMID ("ID..."), kode negara ("ID"), mata uang ("360" / IDR), dan nama merchant.
 * 4. Deteksi tautan mencurigakan (phishing, pemendek URL, file .apk, HTTP tanpa enkripsi) pada QR non-QRIS.
 *
 * Catatan: tidak menggunakan blacklist server bank langsung, jadi pengguna tetap disarankan
 * mencocokkan nama merchant & nominal di aplikasi pembayaran sebelum membayar.
 */
object QrisParser {

    private val shortenerDomains = listOf(
        "bit.ly", "tinyurl.com", "t.co", "s.id", "cutt.ly", "rb.gy", "is.gd", "shorturl.at", "goo.gl"
    )

    private val suspiciousUrlKeywords = listOf(
        ".apk", "login", "verify", "verifikasi", "undian", "hadiah", "saldo", "gratis",
        "claim", "klaim", "update-bank", "pin", "otp"
    )

    fun parse(rawPayload: String): QrisInfo {
        val trimmed = rawPayload.trim()
        if (trimmed.isEmpty()) {
            return QrisInfo(
                rawPayload = trimmed,
                isQris = false,
                safetyLevel = QrisSafetyLevel.CAUTION,
                safetyReasons = listOf("Isi QR kosong atau tidak terbaca.")
            )
        }

        // Deteksi cepat QRIS/EMVCo (umumnya diawali "000201")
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
                safetyReasons = listOf("Format EMVCo tidak valid atau rusak.")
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

        // Parsing sub-tag Merchant Account Information (tag 26..51)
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

        // Parsing Additional Data Field (tag 62)
        val additionalTags = topTags["62"]?.let { parseTlv(it) }.orEmpty()
        val billNumber = additionalTags["01"]
        val terminalId = additionalTags["07"]

        // Klasifikasi keamanan
        val reasons = mutableListOf<String>()
        var dangerous = false
        var caution = false

        if (formatIndicator != "01") {
            caution = true
            reasons.add("Indikator format EMVCo bukan 01.")
        }
        if (crcValid == false) {
            dangerous = true
            reasons.add("Checksum CRC-16 tidak cocok — QRIS kemungkinan rusak atau telah dimodifikasi.")
        } else if (crcValid == true) {
            reasons.add("Checksum CRC-16 valid (struktur tidak rusak/berubah).")
        }

        if (countryCode != null && !countryCode.equals("ID", ignoreCase = true)) {
            caution = true
            reasons.add("Kode negara bukan Indonesia ($countryCode).")
        }
        if (currencyCode != null && currencyCode != "360") {
            caution = true
            reasons.add("Mata uang bukan Rupiah ($currencyLabel).")
        }
        if (merchantName.isNullOrBlank()) {
            caution = true
            reasons.add("Nama merchant tidak tercantum.")
        }
        if (nmid.isNullOrBlank()) {
            caution = true
            reasons.add("NMID (ID...) tidak ditemukan di dalam payload.")
        } else {
            reasons.add("NMID tercantum: $nmid.")
        }
        if (qrType == "Dinamis" && amount != null) {
            reasons.add("QRIS Dinamis dengan nominal otomatis — pastikan nominal sesuai tagihan.")
        }

        val safetyLevel = when {
            dangerous -> QrisSafetyLevel.DANGEROUS
            caution -> QrisSafetyLevel.CAUTION
            else -> QrisSafetyLevel.SAFE
        }

        return QrisInfo(
            rawPayload = trimmed,
            isQris = true,
            safetyLevel = safetyLevel,
            safetyReasons = reasons,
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
        val isUrl = lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("www.")
        val reasons = mutableListOf<String>()

        if (!isUrl) {
            reasons.add("Kode ini bukan QRIS pembayaran (tidak berformat EMVCo).")
            return QrisInfo(
                rawPayload = payload,
                isQris = false,
                safetyLevel = QrisSafetyLevel.INFO,
                safetyReasons = reasons
            )
        }

        var dangerous = false
        var caution = false

        if (lower.startsWith("http://")) {
            caution = true
            reasons.add("Tautan menggunakan HTTP tanpa enkripsi (bukan HTTPS).")
        }
        if (shortenerDomains.any { lower.contains(it) }) {
            caution = true
            reasons.add("Menggunakan pemendek tautan (short URL) yang menyembunyikan alamat asli.")
        }
        if (lower.contains(".apk")) {
            dangerous = true
            reasons.add("Tautan mengarah ke file .apk — berisiko malware jika diunduh sembarangan!")
        }
        val matchedKeyword = suspiciousUrlKeywords.firstOrNull { it != ".apk" && lower.contains(it) }
        if (matchedKeyword != null) {
            dangerous = true
            reasons.add("Tautan mengandung kata kunci mencurigakan (\"$matchedKeyword\") — waspada phishing!")
        }
        if (reasons.isEmpty()) {
            reasons.add("Ini adalah tautan web biasa (bukan QRIS pembayaran). Periksa domain sebelum membuka.")
        }

        val level = when {
            dangerous -> QrisSafetyLevel.DANGEROUS
            caution -> QrisSafetyLevel.CAUTION
            else -> QrisSafetyLevel.INFO
        }

        return QrisInfo(
            rawPayload = payload,
            isQris = false,
            safetyLevel = level,
            safetyReasons = reasons
        )
    }

    /**
     * Memecah string EMVCo TLV (Tag 2 digit + Length 2 digit + Value).
     */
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

    /**
     * Menghitung dan memverifikasi CRC-16/CCITT-FALSE (poly 0x1021, init 0xFFFF).
     */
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
